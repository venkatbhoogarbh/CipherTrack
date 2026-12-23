package com.venkatbhoogarbh.CipherTrack

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import android.util.Log
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory
import java.io.File
import java.io.IOException

class DatabaseRecoveryRequiredException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

@Database(entities = [Transaction::class, Category::class, BudgetGoal::class], version = 4)
@androidx.room.TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetGoalDao(): BudgetGoalDao

    companion object {
        private const val TAG = "AppDatabase"
        @Volatile private var INSTANCE: AppDatabase? = null
        internal val DATABASE_LOCK = Any()

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE transactions_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        date TEXT NOT NULL,
                        title TEXT NOT NULL,
                        description TEXT NOT NULL,
                        amount REAL NOT NULL,
                        type TEXT NOT NULL,
                        categoryId INTEGER,
                        parentId INTEGER,
                        FOREIGN KEY(parentId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO transactions_new (id, date, title, description, amount, type, parentId)
                    SELECT id, date, title, description, amount, type, parentId FROM transactions
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE transactions")
                db.execSQL("ALTER TABLE transactions_new RENAME TO transactions")

                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_parentId ON transactions (parentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_categoryId ON transactions (categoryId)")

                db.execSQL("INSERT INTO categories (name, type) VALUES ('Salary', 'INCOME')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Investment', 'INCOME')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Freelance', 'INCOME')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Gift', 'INCOME')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Bonus', 'INCOME')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Others', 'INCOME')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Food/Drinks', 'EXPENSE')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Transport', 'EXPENSE')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Shopping', 'EXPENSE')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Bills/Utilities', 'EXPENSE')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Entertainment', 'EXPENSE')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Health', 'EXPENSE')")
                db.execSQL("INSERT INTO categories (name, type) VALUES ('Others', 'EXPENSE')")
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS budget_goals (
                        monthId TEXT NOT NULL,
                        budgetAmount REAL NOT NULL,
                        savingsGoal REAL NOT NULL,
                        PRIMARY KEY(monthId)
                    )
                    """.trimIndent()
                )
            }
        }

        internal fun buildConfiguredRoomDatabase(
            context: Context,
            dbPath: String,
            passphrase: ByteArray
        ): Builder<AppDatabase> {
            val builder = Room.databaseBuilder(context, AppDatabase::class.java, dbPath)
                .allowMainThreadQueries()
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
            val factory = SupportFactory(passphrase.clone())
            builder.openHelperFactory(factory)
            return builder
        }

        /**
         * Validates a database candidate using a controlled temporary copy:
         * 1. SQLCipher decryption with the key.
         * 2. SQLite PRAGMA integrity_check (guaranteed closed in finally).
         * 3. Room schema compatibility and migration verification on the temporary copy,
         * ensuring the original candidate/backup copy is never unexpectedly modified.
         */
        internal fun isDatabaseValid(context: Context, file: File, passphrase: ByteArray): Boolean {
            if (!file.exists() || file.length() == 0L) return false
            SQLiteDatabase.loadLibs(context)

            val tempDir = context.cacheDir
            val tempFile = File(tempDir, "validate_candidate_${System.currentTimeMillis()}_${java.util.UUID.randomUUID()}.db")
            clearSidecars(tempFile)
            var isValid = false
            try {
                file.copyTo(tempFile, overwrite = true)
                listOf("-journal", "-wal", "-shm").forEach { suffix ->
                    val srcSidecar = File(file.absolutePath + suffix)
                    if (srcSidecar.exists()) {
                        srcSidecar.copyTo(File(tempFile.absolutePath + suffix), overwrite = true)
                    }
                }

                // 1. Check SQLCipher decryption & integrity_check
                val sqliteDb = try {
                    SQLiteDatabase.openDatabase(
                        tempFile.absolutePath, passphrase.clone(), null, SQLiteDatabase.OPEN_READONLY, null, null
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "SQLCipher validation failed to open ${file.name}: ${e.message}")
                    return false
                }

                val isSqliteOk = try {
                    sqliteDb.rawQuery("PRAGMA integrity_check;", null).use { cursor ->
                        if (cursor.moveToFirst()) {
                            cursor.getString(0) == "ok"
                        } else {
                            false
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "SQLCipher integrity_check failed for ${file.name}: ${e.message}")
                    false
                } finally {
                    try {
                        sqliteDb.close()
                    } catch (_: Exception) {}
                }

                if (!isSqliteOk) return false

                // 2. Check Room schema compatibility using configured builder on tempFile
                val roomBuilder = buildConfiguredRoomDatabase(context, tempFile.absolutePath, passphrase)
                val roomDb = roomBuilder.build()
                isValid = try {
                    roomDb.openHelper.readableDatabase.use {
                        true
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Room schema validation failed for ${file.name}: ${e.message}")
                    false
                } finally {
                    try {
                        roomDb.close()
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                Log.e(TAG, "Database validation error for ${file.name}: ${e.message}", e)
                isValid = false
            } finally {
                try {
                    if (tempFile.exists()) tempFile.delete()
                    listOf("-journal", "-wal", "-shm").forEach { suffix ->
                        File(tempFile.absolutePath + suffix).takeIf { it.exists() }?.delete()
                    }
                } catch (_: Exception) {}
            }
            return isValid
        }

        internal fun clearSidecars(dbFile: File) {
            val sidecars = listOf(
                File(dbFile.absolutePath + "-journal"),
                File(dbFile.absolutePath + "-wal"),
                File(dbFile.absolutePath + "-shm")
            )
            for (sidecar in sidecars) {
                if (sidecar.exists()) {
                    if (!sidecar.delete()) {
                        throw IOException("Failed to delete sidecar file: ${sidecar.absolutePath}")
                    }
                }
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(DATABASE_LOCK) {
                INSTANCE ?: try {
                    initializeDatabase(context)
                } catch (e: Exception) {
                    val message = e.message ?: ""
                    val dbFile = context.getDatabasePath("CipherTrack_db")

                    if (e is DatabaseRecoveryRequiredException) {
                        Log.e(TAG, "Database recovery required: ${e.message}", e)
                        throw e
                    }

                    if (dbFile.exists() && (message.contains("file is not a database") || message.contains("file is encrypted or is not a database") || message.contains("sqlcipher") || message.contains("decryption"))) {
                        Log.e(TAG, "Encrypted database open failure detected. Preserving data and requiring user-facing recovery...", e)
                        throw DatabaseRecoveryRequiredException(
                            "Existing database could not be decrypted or opened. Please restore from an encrypted backup.",
                            e
                        )
                    } else {
                        Log.e(TAG, "Fatal database initialization error: ${e.message}", e)
                        throw e
                    }
                }
            }
        }

        private fun initializeDatabase(context: Context): AppDatabase {
            // Wait for environment check to complete (max 1 second)
            SecurityManager.waitForCheck(1000)

            val dbFile = context.getDatabasePath("CipherTrack_db")
            val dbDir = dbFile.parentFile ?: context.filesDir
            val bakFile = File(dbFile.absolutePath + ".bak")
            val incomingStaged = File(dbDir, "incoming_portable_staged.db")
            val restoredStaged = File(dbDir, "final_restored_staged.db")

            val restoreState = DatabaseBackupUtil.getRestoreState(context)

            if (restoreState == DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED) {
                throw DatabaseRecoveryRequiredException("Application is in recovery-required state due to an incomplete database operation.")
            }

            val isFirstInstall = DatabaseKeyManager.checkIsFirstInstall(context)

            // Retrieve passphrase early to validate existing files securely
            val passphrase = try {
                DatabaseKeyManager.getKeyAsPassphrase(context)
            } catch (e: Exception) {
                if (!isFirstInstall || dbFile.exists() || bakFile.exists() || restoredStaged.exists() || incomingStaged.exists() || restoreState != DatabaseBackupUtil.RestoreState.NONE) {
                    throw DatabaseRecoveryRequiredException("Failed to retrieve encryption key for existing installation/artifacts: ${e.message}", e)
                }
                null
            }

            try {
                // Validate state machine invariants against filesystem state
                when (restoreState) {
                    DatabaseBackupUtil.RestoreState.STAGED -> {
                        if (!incomingStaged.exists() && !restoredStaged.exists()) {
                            Log.w(TAG, "RestoreState is STAGED but no staging files exist. Requiring recovery.")
                            throw DatabaseRecoveryRequiredException("Inconsistent state: STAGED without staging files.")
                        }
                    }
                    DatabaseBackupUtil.RestoreState.BACKUP_CREATED,
                    DatabaseBackupUtil.RestoreState.LIVE_DATABASE_MOVED,
                    DatabaseBackupUtil.RestoreState.RESTORED_DATABASE_INSTALLED,
                    DatabaseBackupUtil.RestoreState.RESTORE_VALIDATED -> {
                        if (!bakFile.exists() && !dbFile.exists() && !restoredStaged.exists()) {
                            throw DatabaseRecoveryRequiredException("Inconsistent state ($restoreState) with missing backup, live database, and staged files.")
                        }
                    }
                    else -> {}
                }

                // Reconcile incomplete restore states during startup according to operation ordering
                when (restoreState) {
                    DatabaseBackupUtil.RestoreState.RESTORE_VALIDATED -> {
                        if (restoredStaged.exists() && passphrase != null && isDatabaseValid(context, restoredStaged, passphrase)) {
                            Log.i(TAG, "Reconciling RESTORE_VALIDATED state: installing staged replacement...")
                            if (dbFile.exists()) {
                                DatabaseBackupUtil.checkpointDatabase(context, dbFile, passphrase)
                            }
                            clearSidecars(dbFile)
                            if (dbFile.exists()) {
                                if (!dbFile.renameTo(bakFile)) {
                                    throw DatabaseRecoveryRequiredException("Failed to rename live database to backup during RESTORE_VALIDATED reconciliation.")
                                }
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.BACKUP_CREATED)

                            if (dbFile.exists() && !dbFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete old live database during RESTORE_VALIDATED reconciliation.")
                            }
                            clearSidecars(dbFile)
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.LIVE_DATABASE_MOVED)

                            if (!restoredStaged.renameTo(dbFile)) {
                                throw DatabaseRecoveryRequiredException("Failed to rename staged restored file to live database during reconciliation.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RESTORED_DATABASE_INSTALLED)

                            // Strict post-install validation
                            if (passphrase == null || !isDatabaseValid(context, dbFile, passphrase)) {
                                throw DatabaseRecoveryRequiredException("Installed replacement failed validation during reconciliation.")
                            }

                            if (bakFile.exists() && !bakFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete backup file after successful reconciliation cleanup.")
                            }
                            if (restoredStaged.exists() && !restoredStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete restored staged file after successful reconciliation cleanup.")
                            }
                            if (incomingStaged.exists() && !incomingStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete incoming staged file after successful reconciliation cleanup.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                        } else if (dbFile.exists() && passphrase != null && isDatabaseValid(context, dbFile, passphrase)) {
                            Log.w(TAG, "RESTORE_VALIDATED state with missing/invalid staged file but valid old live DB. Reverting to complete with old live DB.")
                            if (bakFile.exists() && !bakFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete backup file.")
                            }
                            if (restoredStaged.exists() && !restoredStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete restored staged file.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                        } else {
                            throw DatabaseRecoveryRequiredException("RESTORE_VALIDATED reconciliation failed: neither staged replacement nor old live DB is valid.")
                        }
                    }
                    DatabaseBackupUtil.RestoreState.BACKUP_CREATED,
                    DatabaseBackupUtil.RestoreState.LIVE_DATABASE_MOVED -> {
                        if (restoredStaged.exists() && passphrase != null && isDatabaseValid(context, restoredStaged, passphrase)) {
                            Log.i(TAG, "Reconciling $restoreState state: installing staged replacement...")
                            clearSidecars(dbFile)
                            if (dbFile.exists() && !dbFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete old live database.")
                            }
                            if (!restoredStaged.renameTo(dbFile)) {
                                throw DatabaseRecoveryRequiredException("Failed to rename staged file to live db.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RESTORED_DATABASE_INSTALLED)

                            if (passphrase == null || !isDatabaseValid(context, dbFile, passphrase)) {
                                throw DatabaseRecoveryRequiredException("Installed replacement failed validation.")
                            }

                            if (bakFile.exists() && !bakFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete backup file.")
                            }
                            if (restoredStaged.exists() && !restoredStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete restored staged file.")
                            }
                            if (incomingStaged.exists() && !incomingStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete incoming staged file.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                        } else if (bakFile.exists() && passphrase != null && isDatabaseValid(context, bakFile, passphrase)) {
                            Log.i(TAG, "Reconciling $restoreState state: rolling back from backup...")
                            clearSidecars(dbFile)
                            if (dbFile.exists() && !dbFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete invalid live db.")
                            }
                            if (!bakFile.renameTo(dbFile)) {
                                throw DatabaseRecoveryRequiredException("Failed to restore from backup.")
                            }
                            if (!isDatabaseValid(context, dbFile, passphrase)) {
                                throw DatabaseRecoveryRequiredException("Rolled-back database failed validation.")
                            }
                            if (bakFile.exists() && !bakFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete backup file after rollback.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                        } else {
                            throw DatabaseRecoveryRequiredException("Inconsistent $restoreState state with no valid candidates.")
                        }
                    }
                    DatabaseBackupUtil.RestoreState.RESTORED_DATABASE_INSTALLED -> {
                        if (dbFile.exists() && passphrase != null && isDatabaseValid(context, dbFile, passphrase)) {
                            Log.i(TAG, "Reconciling RESTORED_DATABASE_INSTALLED: validating installed replacement and retiring backup...")
                            if (bakFile.exists()) {
                                if (!bakFile.delete()) {
                                    throw DatabaseRecoveryRequiredException("Failed to delete backup file after installed replacement validation.")
                                }
                            }
                            if (restoredStaged.exists() && !restoredStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete restored staged file.")
                            }
                            if (incomingStaged.exists() && !incomingStaged.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete incoming staged file.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                        } else if (bakFile.exists() && passphrase != null && isDatabaseValid(context, bakFile, passphrase)) {
                            Log.w(TAG, "RESTORED_DATABASE_INSTALLED has invalid live db; rolling back from backup...")
                            clearSidecars(dbFile)
                            if (dbFile.exists() && !dbFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete invalid live db.")
                            }
                            if (!bakFile.renameTo(dbFile)) {
                                throw DatabaseRecoveryRequiredException("Failed to restore from backup.")
                            }
                            if (!isDatabaseValid(context, dbFile, passphrase)) {
                                throw DatabaseRecoveryRequiredException("Rolled-back database failed validation.")
                            }
                            if (bakFile.exists() && !bakFile.delete()) {
                                throw DatabaseRecoveryRequiredException("Failed to delete backup file.")
                            }
                            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                        } else {
                            throw DatabaseRecoveryRequiredException("RESTORED_DATABASE_INSTALLED reconciliation failed: neither live db nor backup is valid.")
                        }
                    }
                    else -> {}
                }

                // Check if multiple ambiguous candidate files exist
                val existingCandidates = listOf(dbFile, bakFile, restoredStaged, incomingStaged).filter { it.exists() && it.length() > 0L }
                if (existingCandidates.size > 2 && passphrase != null) {
                    val validCount = existingCandidates.count { isDatabaseValid(context, it, passphrase) }
                    if (validCount > 1) {
                        throw DatabaseRecoveryRequiredException("Multiple valid candidate database files exist and recovery cannot establish uniqueness.")
                    }
                }

                // Inspect live database validity or existence
                val isLiveValid = if (dbFile.exists() && passphrase != null) {
                    isDatabaseValid(context, dbFile, passphrase)
                } else {
                    false
                }

                if (!isLiveValid) {
                    if (dbFile.exists()) {
                        Log.w(TAG, "Live database is invalid, corrupted, or partial.")
                    } else {
                        Log.w(TAG, "Live database file is missing.")
                    }

                    // Try restoring from valid backup or staged file
                    if (bakFile.exists() && passphrase != null && isDatabaseValid(context, bakFile, passphrase)) {
                        Log.w(TAG, "Restoring live database from valid backup (.bak)...")
                        clearSidecars(dbFile)
                        if (dbFile.exists()) dbFile.delete()
                        if (!bakFile.renameTo(dbFile)) {
                            throw DatabaseRecoveryRequiredException("Failed to rename valid .bak backup to live database.")
                        }
                        if (!isDatabaseValid(context, dbFile, passphrase)) {
                            throw DatabaseRecoveryRequiredException("Restored database from backup failed post-restore validation.")
                        }
                        if (bakFile.exists() && !bakFile.delete()) {
                            throw DatabaseRecoveryRequiredException("Failed to delete backup file after restore.")
                        }
                        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                    } else if (restoredStaged.exists() && passphrase != null && isDatabaseValid(context, restoredStaged, passphrase)) {
                        Log.w(TAG, "Restoring live database from valid staged file...")
                        clearSidecars(dbFile)
                        if (dbFile.exists()) dbFile.delete()
                        if (!restoredStaged.renameTo(dbFile)) {
                            throw DatabaseRecoveryRequiredException("Failed to rename staged restored database to live database.")
                        }
                        if (!isDatabaseValid(context, dbFile, passphrase)) {
                            throw DatabaseRecoveryRequiredException("Restored database from staged file failed post-restore validation.")
                        }
                        if (restoredStaged.exists() && !restoredStaged.delete()) {
                            throw DatabaseRecoveryRequiredException("Failed to delete restored staged file after restore.")
                        }
                        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                    } else {
                        // Live database is missing or invalid, and no valid backup/staged file exists.
                        if (isFirstInstall) {
                            Log.i(TAG, "Genuine first installation detected with missing database. Proceeding to create new database.")
                        } else {
                            Log.e(TAG, "Existing installation with missing or invalid database and no valid backup found. Preserving state and throwing DatabaseRecoveryRequiredException.")
                            throw DatabaseRecoveryRequiredException("Live database is missing or invalid for an existing installation, and no valid backup exists. Recovery required.")
                        }
                    }
                }

                // If environment is compromised, avoid initializing a persistent DB to prevent crashes.
                if (SecurityManager.isEnvironmentCompromised) {
                    Log.w(TAG, "Environment compromised — initializing in-memory fallback database")
                    val memDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                        .allowMainThreadQueries()
                        .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                        .fallbackToDestructiveMigration()
                        .build().also { INSTANCE = it }
                    return memDb
                }

                // Ensure key is initialized if it's first install
                DatabaseKeyManager.initializeKey(context)

                val activePassphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
                    ?: throw IllegalStateException("Failed to retrieve database encryption key from AndroidKeyStore")

                return try {
                    val builder = buildConfiguredRoomDatabase(context, "CipherTrack_db", activePassphrase)
                    val db = builder.build()

                    // Trigger actual database open to catch encryption errors early
                    db.openHelper.writableDatabase

                    INSTANCE = db
                    db
                } catch (e: Exception) {
                    Log.e(TAG, "Critical database initialization failure: ${e.message}", e)
                    throw if (e is DatabaseRecoveryRequiredException) e else IllegalStateException("Failed to initialize encrypted database: ${e.message}", e)
                } finally {
                    activePassphrase.fill(0)
                }
            } finally {
                passphrase?.fill(0)
            }
        }

        fun closeDatabase() {
            synchronized(DATABASE_LOCK) {
                INSTANCE?.let {
                    if (it.isOpen) {
                        it.close()
                    }
                    INSTANCE = null
                }
            }
        }
    }
}
