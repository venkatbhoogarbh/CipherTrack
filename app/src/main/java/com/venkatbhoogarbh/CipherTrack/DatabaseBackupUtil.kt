package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.sqlcipher.database.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Utility for performing portable database backups with crash-safe durable state machine,
 * staged restoration, SQLite integrity checks, Room schema validation (with SQLCipher support), and atomic rename.
 */
object DatabaseBackupUtil {
    private const val TAG = "DatabaseBackupUtil"
    private const val SALT_LEN = 16
    private const val KEY_LENGTH_BITS = 256
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 210_000

    enum class RestoreState {
        NONE,
        STAGED,
        BACKUP_CREATED,
        LIVE_DATABASE_MOVED,
        RESTORED_DATABASE_INSTALLED,
        RESTORE_VALIDATED,
        COMPLETE,
        RECOVERY_REQUIRED
    }

    private const val PREF_RESTORE_STATE = "restore_state"

    fun getRestoreState(context: Context): RestoreState {
        val prefs = context.getSharedPreferences("cipher_track_restore_state", Context.MODE_PRIVATE)
        val name = prefs.getString(PREF_RESTORE_STATE, RestoreState.NONE.name) ?: RestoreState.NONE.name
        return try {
            RestoreState.valueOf(name)
        } catch (_: Exception) {
            // Corrupted or unreadable state must result in explicit recovery-required behavior
            RestoreState.RECOVERY_REQUIRED
        }
    }

    fun setRestoreState(context: Context, state: RestoreState) {
        val prefs = context.getSharedPreferences("cipher_track_restore_state", Context.MODE_PRIVATE)
        val success = prefs.edit().putString(PREF_RESTORE_STATE, state.name).commit()
        if (!success) {
            throw IOException("Failed to durably persist restore state: ${state.name}")
        }
    }

    /**
     * Exports the live database to a portable backup file.
     */
    suspend fun exportDatabase(
        context: Context,
        password: String,
        destinationUri: Uri
    ) = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("CipherTrack_db")
        if (!dbFile.exists()) throw IOException("No database found to export.")

        val hardwareKey = DatabaseKeyManager.getKeyAsPassphrase(context)
            ?: throw IOException("Current device hardware key unavailable.")

        val salt = ByteArray(SALT_LEN).apply { SecureRandom().nextBytes(this) }
        val userKey = deriveKey(password, salt)

        val dbDir = dbFile.parentFile ?: context.filesDir
        val tempBackupFile = File(dbDir, "portable_export_staged.db")

        try {
            if (tempBackupFile.exists()) tempBackupFile.delete()
            tempBackupFile.parentFile?.mkdirs()
            tempBackupFile.createNewFile()
        } catch (e: Exception) {
            throw IOException("File system error: Could not create temp export file.")
        }

        SQLiteDatabase.loadLibs(context)

        val db = try {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath, hardwareKey, null, SQLiteDatabase.OPEN_READWRITE, null, null
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unlock live database for export: ${e.message}", e)
            throw IOException("Failed to unlock database. It might be corrupted.")
        }

        try {
            val userKeyHex = bytesToHex(userKey)
            db.execSQL("ATTACH DATABASE '${tempBackupFile.absolutePath}' AS backup KEY x'$userKeyHex'")
            db.rawQuery("SELECT sqlcipher_export('backup')", null).use { it.moveToFirst() }
            db.execSQL("DETACH DATABASE backup")
        } finally {
            db.close()
        }

        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            out.write(salt)
            tempBackupFile.inputStream().use { it.copyTo(out) }
            out.flush()
        } ?: throw IOException("Failed to open destination URI for writing.")

        tempBackupFile.delete()
    }

    /**
     * Imports a portable backup file with crash-safe durable state machine, staging,
     * integrity check, SQLCipher-backed Room schema validation, and atomic rename.
     */
    suspend fun importDatabase(
        context: Context,
        password: String,
        sourceUri: Uri
    ) = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("CipherTrack_db")
        val dbDir = dbFile.parentFile ?: context.filesDir
        dbDir.mkdirs()

        val currentState = getRestoreState(context)
        if (currentState != RestoreState.NONE && currentState != RestoreState.COMPLETE && currentState != RestoreState.RECOVERY_REQUIRED) {
            throw IOException("Cannot start new import: Previous restore operation is incomplete (state: $currentState). Recovery required.")
        }
        if (currentState == RestoreState.RECOVERY_REQUIRED) {
            throw IOException("Cannot start new import: System is in RECOVERY_REQUIRED state.")
        }

        val inputStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Cannot open backup file.")

        val salt = ByteArray(SALT_LEN)
        if (inputStream.read(salt) != SALT_LEN) {
            inputStream.close()
            throw IOException("Invalid backup file: salt missing.")
        }

        val userKey = deriveKey(password, salt)
        val hardwareKey = DatabaseKeyManager.getKeyAsPassphrase(context)
            ?: throw IOException("This device's hardware key unavailable.")

        val tempIncomingFile = File(dbDir, "incoming_portable_staged.db")
        FileOutputStream(tempIncomingFile).use { inputStream.copyTo(it) }
        inputStream.close()

        val tempRestoredFile = File(dbDir, "final_restored_staged.db")
        if (tempRestoredFile.exists()) tempRestoredFile.delete()

        setRestoreState(context, RestoreState.STAGED)

        SQLiteDatabase.loadLibs(context)

        val db = try {
            SQLiteDatabase.openDatabase(
                tempIncomingFile.absolutePath, userKey, null, SQLiteDatabase.OPEN_READWRITE, null, null
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt backup: ${e.message}")
            tempIncomingFile.delete()
            throw IOException("Wrong password or corrupted backup file.")
        }

        try {
            val hardwareKeyHex = bytesToHex(hardwareKey)
            db.execSQL("ATTACH DATABASE '${tempRestoredFile.absolutePath}' AS restored KEY x'$hardwareKeyHex'")
            db.rawQuery("SELECT sqlcipher_export('restored')", null).use { it.moveToFirst() }
            db.execSQL("DETACH DATABASE restored")
        } finally {
            db.close()
            tempIncomingFile.delete()
        }

        // Validate integrity of tempRestoredFile using hardware key
        val validationDb = try {
            SQLiteDatabase.openDatabase(
                tempRestoredFile.absolutePath, hardwareKey, null, SQLiteDatabase.OPEN_READONLY, null, null
            )
        } catch (e: Exception) {
            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
            throw IOException("Restored database failed to open for integrity verification: ${e.message}", e)
        }

        try {
            validationDb.rawQuery("PRAGMA integrity_check;", null).use { cursor ->
                if (cursor.moveToFirst()) {
                    val result = cursor.getString(0)
                    if (result != "ok") {
                        setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                        throw IOException("Restored database integrity check failed: $result")
                    }
                } else {
                    setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                    throw IOException("Restored database integrity check returned empty result.")
                }
            }
        } finally {
            validationDb.close()
        }

        // Room Schema Compatibility Validation with SQLCipher SupportFactory
        val tempRoomBuilder = Room.databaseBuilder(context, AppDatabase::class.java, tempRestoredFile.absolutePath)
            .allowMainThreadQueries()
            .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)

        try {
            val supportFactoryClass = Class.forName("net.sqlcipher.database.SupportFactory")
            val constructor = supportFactoryClass.getConstructor(ByteArray::class.java)
            val factory = constructor.newInstance(hardwareKey)
            val openHelperFactoryMethod = tempRoomBuilder.javaClass.getDeclaredMethod(
                "openHelperFactory",
                androidx.sqlite.db.SupportSQLiteOpenHelper.Factory::class.java
            )
            openHelperFactoryMethod.invoke(tempRoomBuilder, factory)
        } catch (e: Exception) {
            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
            throw IOException("Failed to configure SQLCipher for temporary Room validation: ${e.message}", e)
        }

        val tempRoomDb = tempRoomBuilder.build()
        try {
            tempRoomDb.openHelper.writableDatabase
        } catch (e: Exception) {
            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
            throw IOException("Restored database failed Room schema compatibility check: ${e.message}", e)
        } finally {
            tempRoomDb.close()
        }

        setRestoreState(context, RestoreState.RESTORE_VALIDATED)

        // Atomic replacement with rollback protection
        AppDatabase.closeDatabase()

        val backupLiveFile = File(dbFile.absolutePath + ".bak")
        if (dbFile.exists()) {
            if (!dbFile.renameTo(backupLiveFile)) {
                dbFile.copyTo(backupLiveFile, overwrite = true)
            }
        }
        setRestoreState(context, RestoreState.BACKUP_CREATED)

        try {
            if (dbFile.exists()) dbFile.delete()
            File(dbFile.absolutePath + "-journal").delete()
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
            setRestoreState(context, RestoreState.LIVE_DATABASE_MOVED)

            // Atomic rename on the exact same filesystem directory
            if (!tempRestoredFile.renameTo(dbFile)) {
                throw IOException("Atomic rename failed; staging and destination must reside on the same filesystem.")
            }

            setRestoreState(context, RestoreState.RESTORED_DATABASE_INSTALLED)

            if (backupLiveFile.exists()) backupLiveFile.delete()
            if (tempRestoredFile.exists()) tempRestoredFile.delete()
            setRestoreState(context, RestoreState.COMPLETE)
        } catch (e: Exception) {
            Log.e(TAG, "Restoration installation failed, rolling back...", e)
            if (backupLiveFile.exists()) {
                try {
                    if (dbFile.exists()) dbFile.delete()
                    if (!backupLiveFile.renameTo(dbFile)) {
                        backupLiveFile.copyTo(dbFile, overwrite = true)
                    }
                    backupLiveFile.delete()
                    Log.i(TAG, "Successfully rolled back to original database.")
                } catch (rollbackEx: Exception) {
                    Log.e(TAG, "Fatal: Rollback failed!", rollbackEx)
                }
            }
            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
            throw IOException("Restoration failed and was rolled back safely: ${e.message}", e)
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val skf = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        return skf.generateSecret(spec).encoded
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hexArray = "0123456789ABCDEF".toCharArray()
        val hexChars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = hexArray[v ushr 4]
            hexChars[i * 2 + 1] = hexArray[v and 0x0F]
        }
        return String(hexChars)
    }
}
