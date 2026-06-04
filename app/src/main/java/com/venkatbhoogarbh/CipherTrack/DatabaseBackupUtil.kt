package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.net.Uri
import android.util.Log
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
 * Utility for performing portable database backups.
 * * Portability Strategy:
 * 1. Export: Unlocks Device DB (Hardware Key) -> Rekey to Portable DB (User Password Key).
 * 2. Import: Unlocks Portable DB (User Password Key) -> Rekey to NEW Device DB (Hardware Key).
 * * This ensures backups can be restored on any device or after a full "Clear Data" wipe.
 */
object DatabaseBackupUtil {
    private const val TAG = "DatabaseBackupUtil"
    private const val SALT_LEN = 16
    private const val KEY_LENGTH_BITS = 256
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

    // Updated to high iterations for strong security baseline
    private const val PBKDF2_ITERATIONS = 210_000

    /**
     * Exports the live database to a portable backup file.
     * Transitions from Device-Specific Hardware Key to User-Password Key.
     */
    suspend fun exportDatabase(
        context: Context,
        password: String,
        destinationUri: Uri
    ) = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("CipherTrack_db")
        if (!dbFile.exists()) throw IOException("No database found to export.")

        // 1. Retrieve the current device's hardware-backed key
        val hardwareKey = DatabaseKeyManager.getKeyAsPassphrase(context)
            ?: throw IOException("Current device hardware key unavailable.")

        // 2. Derive a portable key from the user's password and a fresh salt
        val salt = ByteArray(SALT_LEN).apply { SecureRandom().nextBytes(this) }
        val userKey = deriveKey(password, salt)

        // 3. Prepare an empty temp file for the portable export
        val tempBackupFile = File(context.cacheDir, "portable_export.db")

        try {
            if (tempBackupFile.exists()) tempBackupFile.delete()
            tempBackupFile.parentFile?.mkdirs()
            tempBackupFile.createNewFile()
        } catch (e: Exception) {
            throw IOException("File system error: Could not create temp export file.")
        }

        SQLiteDatabase.loadLibs(context)

        // 4. Open the live database using the hardware key (byte[] API)
        val db = try {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath, hardwareKey, null, SQLiteDatabase.OPEN_READWRITE, null, null
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unlock live database for export: ${e.message}", e)
            throw IOException("Failed to unlock database. It might be corrupted.")
        }

        try {
            // 5. Attach the temp file using the User Key formatted as a raw Hex BLOB (No inner double quotes)
            val userKeyHex = bytesToHex(userKey)
            db.execSQL("ATTACH DATABASE '${tempBackupFile.absolutePath}' AS backup KEY x'$userKeyHex'")

            // 6. Export all tables to the new portable database
            db.rawQuery("SELECT sqlcipher_export('backup')", null).use { it.moveToFirst() }
            db.execSQL("DETACH DATABASE backup")
            
        } finally {
            db.close()
        }

        // 7. Write the [SALT(16)] + [ENCRYPTED_DB_BYTES] to the user's selected destination
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            out.write(salt)
            tempBackupFile.inputStream().use { it.copyTo(out) }
            out.flush()
        } ?: throw IOException("Failed to open destination URI for writing.")

        tempBackupFile.delete()
    }

    /**
     * Imports a portable backup file and restores it as the live database.
     * Transitions from User-Password Key to THIS Device's Hardware Key.
     */
    suspend fun importDatabase(
        context: Context,
        password: String,
        sourceUri: Uri
    ) = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Cannot open backup file.")

        // 1. Read the salt from the start of the portable backup
        val salt = ByteArray(SALT_LEN)
        if (inputStream.read(salt) != SALT_LEN) {
            inputStream.close()
            throw IOException("Invalid backup file: salt missing.")
        }

        // 2. Derive the portable key using the user's password
        val userKey = deriveKey(password, salt)

        // 3. Retrieve THIS device's hardware-backed key
        val hardwareKey = DatabaseKeyManager.getKeyAsPassphrase(context)
            ?: throw IOException("This device's hardware key unavailable.")

        // 4. Save the encrypted payload (minus salt) to a temp file for SQLCipher processing
        val tempIncomingFile = File(context.cacheDir, "incoming_portable.db")
        FileOutputStream(tempIncomingFile).use { inputStream.copyTo(it) }
        inputStream.close()

        val tempRestoredFile = File(context.cacheDir, "final_restored.db")

        try {
            if (tempRestoredFile.exists()) tempRestoredFile.delete()
            tempRestoredFile.parentFile?.mkdirs()
            tempRestoredFile.createNewFile()
        } catch (e: Exception) {
            throw IOException("File system error: Could not create target restoration file.")
        }

        SQLiteDatabase.loadLibs(context)

        // 5. Open the portable backup using the User Key (byte[] API)
        val db = try {
            SQLiteDatabase.openDatabase(
                tempIncomingFile.absolutePath, userKey, null, SQLiteDatabase.OPEN_READWRITE, null, null
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt backup: ${e.message}")
            throw IOException("Wrong password or corrupted backup file.")
        }

        try {
            // 6. Attach the new file using the Hardware Key formatted as a raw Hex BLOB (No inner double quotes)
            val hardwareKeyHex = bytesToHex(hardwareKey)
            db.execSQL("ATTACH DATABASE '${tempRestoredFile.absolutePath}' AS restored KEY x'$hardwareKeyHex'")

            // 7. Export the data to the newly re-keyed database
            db.rawQuery("SELECT sqlcipher_export('restored')", null).use { it.moveToFirst() }
            db.execSQL("DETACH DATABASE restored")
            
        } finally {
            db.close()
        }

        // 8. Final replacement of the live database
        
        AppDatabase.closeDatabase() // Close active connection to clear cache/WAL states safely

        val liveDbFile = context.getDatabasePath("CipherTrack_db")

        // CRITICAL: Recreate /databases/ directory (essential if wiped from Settings)
        liveDbFile.parentFile?.mkdirs()

        // Clean up old main file along with its matching sidecar WAL/journal frames
        if (liveDbFile.exists()) liveDbFile.delete()
        File(liveDbFile.absolutePath + "-journal").delete()
        File(liveDbFile.absolutePath + "-wal").delete()
        File(liveDbFile.absolutePath + "-shm").delete()

        // Atomic move of clean re-keyed file to production track
        if (!tempRestoredFile.renameTo(liveDbFile)) {
            tempRestoredFile.copyTo(liveDbFile, overwrite = true)
            tempRestoredFile.delete()
        }

        tempIncomingFile.delete()
        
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