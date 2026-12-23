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
 * staged restoration, SQLite integrity checks, Room schema validation (with SQLCipher support), atomic rename,
 * strict WAL consistency checkpoint validation, and shared database synchronization.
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
     * Checkpoints WAL to ensure all committed transactions are fully incorporated into the main database file.
     * Inspects busy, log, and checkpointed columns from PRAGMA wal_checkpoint(TRUNCATE).
     * Throws typed IOException on busy or incomplete checkpoint.
     */
    internal fun checkpointDatabase(context: Context, dbFile: File, passphrase: ByteArray) {
        if (!dbFile.exists()) return
        SQLiteDatabase.loadLibs(context)
        val db = try {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath, passphrase, null, SQLiteDatabase.OPEN_READWRITE, null, null
            )
        } catch (e: Exception) {
            throw IOException("Failed to open database for WAL checkpoint: ${e.message}", e)
        }

        try {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE);", null).use { cursor ->
                if (cursor.moveToFirst()) {
                    val busy = cursor.getInt(0)
                    val log = cursor.getInt(1)
                    val checkpointed = cursor.getInt(2)
                    Log.i(TAG, "WAL checkpoint result: busy=$busy, log=$log, checkpointed=$checkpointed")
                    if (busy != 0) {
                        throw IOException("WAL checkpoint failed: database is busy (busy=$busy, log=$log, checkpointed=$checkpointed)")
                    }
                    if (log > 0 && checkpointed < log) {
                        throw IOException("WAL checkpoint incomplete: log=$log, checkpointed=$checkpointed")
                    }
                } else {
                    val walFile = File(dbFile.absolutePath + "-wal")
                    if (walFile.exists() && walFile.length() > 0L) {
                        throw IOException("WAL checkpoint returned no result while non-empty WAL file exists.")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "WAL checkpoint validation failed for ${dbFile.name}: ${e.message}", e)
            throw if (e is IOException) e else IOException("WAL checkpoint error: ${e.message}", e)
        } finally {
            try {
                db.close()
            } catch (_: Exception) {}
        }
    }

    /**
     * Exports the live database to a portable backup file with strict WAL consistency checkpointing
     * and shared synchronization to prevent racing with active Room operations.
     */
    suspend fun exportDatabase(
        context: Context,
        password: String,
        destinationUri: Uri
    ) = withContext(Dispatchers.IO) {
        synchronized(AppDatabase.DATABASE_LOCK) {
            AppDatabase.closeDatabase()
            val dbFile = context.getDatabasePath("CipherTrack_db")
            if (!dbFile.exists()) throw IOException("No database found to export.")

            val hardwareKey = DatabaseKeyManager.getKeyAsPassphrase(context)
                ?: throw IOException("Current device hardware key unavailable.")

            try {
                // Ensure WAL consistency by checkpointing before export. Throws on failure, aborting export.
                checkpointDatabase(context, dbFile, hardwareKey)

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

                val outputStream = context.contentResolver.openOutputStream(destinationUri)
                    ?: destinationUri.path?.let { FileOutputStream(File(it)) }
                    ?: throw IOException("Failed to open destination URI for writing.")
                outputStream.use { out ->
                    out.write(salt)
                    tempBackupFile.inputStream().use { it.copyTo(out) }
                    out.flush()
                }

                tempBackupFile.delete()
            } finally {
                hardwareKey.fill(0)
            }
        }
    }

    /**
     * Imports a portable backup file with crash-safe durable state machine, staging,
     * integrity check, SQLCipher-backed Room schema validation, atomic rename, WAL consistency,
     * and shared synchronization.
     */
    suspend fun importDatabase(
        context: Context,
        password: String,
        sourceUri: Uri
    ) = withContext(Dispatchers.IO) {
        synchronized(AppDatabase.DATABASE_LOCK) {
            AppDatabase.closeDatabase()
            val dbFile = context.getDatabasePath("CipherTrack_db")
            val dbDir = dbFile.parentFile ?: context.filesDir
            dbDir.mkdirs()

            val initialState = getRestoreState(context)
            if (initialState != RestoreState.NONE && initialState != RestoreState.COMPLETE && initialState != RestoreState.RECOVERY_REQUIRED) {
                throw IOException("Cannot start new import: Previous restore operation is incomplete (state: $initialState). Recovery required.")
            }
            if (initialState == RestoreState.RECOVERY_REQUIRED) {
                throw IOException("Cannot start new import: System is in RECOVERY_REQUIRED state.")
            }

            val hardwareKey = DatabaseKeyManager.getKeyAsPassphrase(context)
                ?: throw IOException("This device's hardware key unavailable.")

            val tempIncomingFile = File(dbDir, "incoming_portable_staged.db")
            val tempRestoredFile = File(dbDir, "final_restored_staged.db")

            try {
                // Checkpoint live database WAL before backup creation / move. Throws on failure, aborting before any sidecar deletion or rename.
                if (dbFile.exists()) {
                    checkpointDatabase(context, dbFile, hardwareKey)
                }

                val inputStream = context.contentResolver.openInputStream(sourceUri)
                    ?: sourceUri.path?.let { File(it).takeIf { f -> f.exists() }?.inputStream() }
                    ?: throw IOException("Cannot open backup file.")

                val salt = ByteArray(SALT_LEN)
                if (inputStream.read(salt) != SALT_LEN) {
                    inputStream.close()
                    throw IOException("Invalid backup file: salt missing.")
                }

                val userKey = deriveKey(password, salt)

                if (tempIncomingFile.exists()) tempIncomingFile.delete()
                FileOutputStream(tempIncomingFile).use { inputStream.copyTo(it) }
                inputStream.close()

                if (tempRestoredFile.exists()) tempRestoredFile.delete()
                AppDatabase.clearSidecars(tempRestoredFile)
                try {
                    tempRestoredFile.createNewFile()
                } catch (_: Exception) {}

                SQLiteDatabase.loadLibs(context)

                val db = try {
                    SQLiteDatabase.openDatabase(
                        tempIncomingFile.absolutePath, userKey, null, SQLiteDatabase.OPEN_READWRITE, null, null
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to decrypt backup: ${e.message}")
                    tempIncomingFile.delete()
                    tempRestoredFile.delete()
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

                if (!tempRestoredFile.exists() || tempRestoredFile.length() == 0L) {
                    tempRestoredFile.delete()
                    throw IOException("Restored database file is missing or empty.")
                }

                // Validate integrity of tempRestoredFile using hardware key
                val validationDb = try {
                    SQLiteDatabase.openDatabase(
                        tempRestoredFile.absolutePath, hardwareKey, null, SQLiteDatabase.OPEN_READONLY, null, null
                    )
                } catch (e: Exception) {
                    tempRestoredFile.delete()
                    throw IOException("Restored database failed to open for integrity verification: ${e.message}", e)
                }

                try {
                    validationDb.rawQuery("PRAGMA integrity_check;", null).use { cursor ->
                        if (cursor.moveToFirst()) {
                            val result = cursor.getString(0)
                            if (result != "ok") {
                                tempRestoredFile.delete()
                                throw IOException("Restored database integrity check failed: $result")
                            }
                        } else {
                            tempRestoredFile.delete()
                            throw IOException("Restored database integrity check returned empty result.")
                        }
                    }
                } finally {
                    validationDb.close()
                }

                // Room Schema Compatibility Validation with SQLCipher SupportFactory
                val tempRoomBuilder = AppDatabase.buildConfiguredRoomDatabase(context, tempRestoredFile.absolutePath, hardwareKey)
                val tempRoomDb = tempRoomBuilder.build()
                try {
                    tempRoomDb.openHelper.readableDatabase
                } catch (e: Exception) {
                    tempRestoredFile.delete()
                    throw IOException("Restored database failed Room schema compatibility check: ${e.message}", e)
                } finally {
                    tempRoomDb.close()
                }

                setRestoreState(context, RestoreState.RESTORE_VALIDATED)

                // Atomic replacement with strict rollback protection (NO non-atomic copy fallbacks)
                AppDatabase.closeDatabase()

                val backupLiveFile = File(dbFile.absolutePath + ".bak")
                if (dbFile.exists()) {
                    if (!dbFile.renameTo(backupLiveFile)) {
                        setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                        throw IOException("Atomic rename of live database to backup (.bak) failed. Preserving existing database.")
                    }
                }
                setRestoreState(context, RestoreState.BACKUP_CREATED)

                try {
                    if (dbFile.exists()) {
                        if (!dbFile.delete()) {
                            throw IOException("Failed to delete old live database file.")
                        }
                    }
                    AppDatabase.clearSidecars(dbFile)
                    setRestoreState(context, RestoreState.LIVE_DATABASE_MOVED)

                    AppDatabase.clearSidecars(tempRestoredFile)

                    // Atomic rename on the exact same filesystem directory
                    if (!tempRestoredFile.renameTo(dbFile)) {
                        throw IOException("Atomic rename failed; staging and destination must reside on the same filesystem.")
                    }

                    setRestoreState(context, RestoreState.RESTORED_DATABASE_INSTALLED)

                    // Strict post-install validation of installed live database
                    if (!AppDatabase.isDatabaseValid(context, dbFile, hardwareKey)) {
                        throw IOException("Installed live database failed post-installation validation check.")
                    }

                    if (backupLiveFile.exists()) {
                        if (!backupLiveFile.delete()) {
                            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                            throw IOException("Failed to delete backup live file after successful installation.")
                        }
                    }
                    if (tempRestoredFile.exists()) {
                        if (!tempRestoredFile.delete()) {
                            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                            throw IOException("Failed to delete temporary restored file after successful installation.")
                        }
                    }
                    if (tempIncomingFile.exists()) {
                        if (!tempIncomingFile.delete()) {
                            setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                            throw IOException("Failed to delete incoming staged file after successful installation.")
                        }
                    }
                    setRestoreState(context, RestoreState.COMPLETE)
                } catch (e: Exception) {
                    Log.e(TAG, "Restoration installation failed, rolling back...", e)
                    if (backupLiveFile.exists()) {
                        try {
                            if (dbFile.exists()) {
                                if (!dbFile.delete()) {
                                    Log.e(TAG, "Failed to delete failed live database during rollback.")
                                }
                            }
                            AppDatabase.clearSidecars(dbFile)
                            // Rollback using atomic rename ONLY (NO copy fallback)
                            if (!backupLiveFile.renameTo(dbFile)) {
                                Log.e(TAG, "Critical: Rollback atomic rename failed! Preserving backupLiveFile and entering RECOVERY_REQUIRED.")
                            } else {
                                Log.i(TAG, "Successfully rolled back to original database via atomic rename.")
                                // Validate rolled-back database before retiring backup
                                val rollbackValid = try {
                                    AppDatabase.isDatabaseValid(context, dbFile, hardwareKey)
                                } catch (valEx: Exception) {
                                    Log.e(TAG, "Rollback validation error: ${valEx.message}")
                                    false
                                }
                                if (rollbackValid) {
                                    backupLiveFile.delete()
                                    Log.i(TAG, "Rolled-back database validated successfully; retired backup.")
                                } else {
                                    Log.e(TAG, "Critical: Rolled-back database failed validation! Preserving backupLiveFile (.bak) and entering RECOVERY_REQUIRED.")
                                    setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                                }
                            }
                        } catch (rollbackEx: Exception) {
                            Log.e(TAG, "Fatal: Rollback failed!", rollbackEx)
                        }
                    } else {
                        setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                    }
                    setRestoreState(context, RestoreState.RECOVERY_REQUIRED)
                    throw IOException("Restoration failed and was rolled back safely: ${e.message}", e)
                }
            } catch (e: Exception) {
                tempIncomingFile.delete()
                tempRestoredFile.delete()
                val currentState = getRestoreState(context)
                if (currentState == RestoreState.STAGED || currentState == RestoreState.NONE) {
                    setRestoreState(context, initialState)
                }
                throw e
            } finally {
                hardwareKey.fill(0)
            }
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
