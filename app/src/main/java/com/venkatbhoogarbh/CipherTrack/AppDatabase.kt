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

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 1. Create categories table
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                // 2. Create the new transactions table with the correct schema
                database.execSQL(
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

                // 3. Copy data from the old table to the new one
                database.execSQL(
                    """
                    INSERT INTO transactions_new (id, date, title, description, amount, type, parentId)
                    SELECT id, date, title, description, amount, type, parentId FROM transactions
                    """.trimIndent()
                )

                // 4. Remove the old table
                database.execSQL("DROP TABLE transactions")

                // 5. Rename the new table to the original name
                database.execSQL("ALTER TABLE transactions_new RENAME TO transactions")

                // 6. Recreate indices
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_parentId ON transactions (parentId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_categoryId ON transactions (categoryId)")

                // 7. Insert default categories
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Salary', 'INCOME')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Investment', 'INCOME')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Freelance', 'INCOME')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Gift', 'INCOME')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Bonus', 'INCOME')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Others', 'INCOME')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Food/Drinks', 'EXPENSE')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Transport', 'EXPENSE')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Shopping', 'EXPENSE')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Bills/Utilities', 'EXPENSE')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Entertainment', 'EXPENSE')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Health', 'EXPENSE')")
                database.execSQL("INSERT INTO categories (name, type) VALUES ('Others', 'EXPENSE')")
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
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
        ): RoomDatabase.Builder<AppDatabase> {
            val builder = Room.databaseBuilder(context, AppDatabase::class.java, dbPath)
                .allowMainThreadQueries()
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
            val factory = SupportFactory(passphrase)
            builder.openHelperFactory(factory)
            return builder
        }

        internal fun isDatabaseValid(context: Context, file: File, passphrase: ByteArray): Boolean {
            if (!file.exists() || file.length() == 0L) return false
            SQLiteDatabase.loadLibs(context)
            return try {
                val sqliteDb = SQLiteDatabase.openDatabase(
                    file.absolutePath, passphrase, null, SQLiteDatabase.OPEN_READONLY, null, null
                )
                sqliteDb.rawQuery("PRAGMA integrity_check;", null).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val res = cursor.getString(0)
                        res == "ok"
                    } else {
                        false
                    }
                }.also {
                    sqliteDb.close()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Database validation failed for ${file.name}: ${e.message}")
                false
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                try {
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

            // Retrieve passphrase early to validate existing files securely
            val passphrase = try {
                DatabaseKeyManager.getKeyAsPassphrase(context)
            } catch (e: Exception) {
                if (dbFile.exists() || bakFile.exists() || restoredStaged.exists() || incomingStaged.exists()) {
                    throw DatabaseRecoveryRequiredException("Failed to retrieve encryption key for existing database/artifacts: ${e.message}", e)
                }
                null
            }

            // Check if multiple ambiguous candidate files exist without clear valid status
            val existingCandidates = listOf(dbFile, bakFile, restoredStaged, incomingStaged).filter { it.exists() && it.length() > 0L }
            if (existingCandidates.size > 2 && passphrase != null) {
                // If multiple backups/staged files exist alongside live db, verify validity
                val validCount = existingCandidates.count { isDatabaseValid(context, it, passphrase) }
                if (validCount > 1) {
                    throw DatabaseRecoveryRequiredException("Multiple valid candidate database files exist and recovery cannot establish uniqueness.")
                }
            }

            // Inspect live database validity (without relying solely on file size)
            val isLiveValid = if (dbFile.exists() && passphrase != null) {
                isDatabaseValid(context, dbFile, passphrase)
            } else {
                !dbFile.exists()
            }

            if (!isLiveValid) {
                Log.w(TAG, "Live database is invalid, corrupted, or partial.")
                // If backup exists, validate it using SQLCipher and intended key before restoring it
                if (bakFile.exists()) {
                    if (passphrase != null && isDatabaseValid(context, bakFile, passphrase)) {
                        Log.w(TAG, "Valid backup found (.bak). Restoring live database from valid backup...")
                        if (dbFile.exists()) {
                            dbFile.delete()
                        }
                        if (!bakFile.renameTo(dbFile)) {
                            throw DatabaseRecoveryRequiredException("Failed to atomically rename valid .bak backup to live database.")
                        }
                        bakFile.delete()
                        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                    } else {
                        Log.e(TAG, "Backup (.bak) is missing, empty, or invalid. Preserving files and requiring recovery.")
                        throw DatabaseRecoveryRequiredException("Live database is invalid and backup (.bak) could not be validated.")
                    }
                } else if (restoredStaged.exists() && passphrase != null && isDatabaseValid(context, restoredStaged, passphrase)) {
                    Log.w(TAG, "Restored staged file is valid. Installing as live database...")
                    if (dbFile.exists()) dbFile.delete()
                    if (!restoredStaged.renameTo(dbFile)) {
                        throw DatabaseRecoveryRequiredException("Failed to atomically rename staged restored database to live database.")
                    }
                    restoredStaged.delete()
                    DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                } else {
                    Log.e(TAG, "Live database invalid and no valid backup/staged file found. Preserving all files.")
                    throw DatabaseRecoveryRequiredException("Live database is invalid or partial, and no valid backup exists.")
                }
            } else if (!dbFile.exists()) {
                // Live database is missing
                if (bakFile.exists()) {
                    if (passphrase != null && isDatabaseValid(context, bakFile, passphrase)) {
                        Log.w(TAG, "Live database missing but valid .bak backup found. Restoring...")
                        if (!bakFile.renameTo(dbFile)) {
                            throw DatabaseRecoveryRequiredException("Failed to atomically rename .bak backup to live database.")
                        }
                        bakFile.delete()
                        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                    } else {
                        throw DatabaseRecoveryRequiredException("Live database missing and .bak backup failed validation.")
                    }
                } else if (restoredStaged.exists() && passphrase != null && isDatabaseValid(context, restoredStaged, passphrase)) {
                    if (!restoredStaged.renameTo(dbFile)) {
                        throw DatabaseRecoveryRequiredException("Failed to atomically rename staged restored database to live database.")
                    }
                    restoredStaged.delete()
                    DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                } else if (restoreState != DatabaseBackupUtil.RestoreState.NONE && restoreState != DatabaseBackupUtil.RestoreState.COMPLETE) {
                    throw DatabaseRecoveryRequiredException("Interrupted database operation detected (state: $restoreState). Recovery required.")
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

            try {
                val builder = buildConfiguredRoomDatabase(context, "CipherTrack_db", activePassphrase)
                val db = builder.build()
                
                // Trigger actual database open to catch encryption errors early
                db.openHelper.writableDatabase
                
                INSTANCE = db
                return db
            } catch (e: Exception) {
                Log.e(TAG, "Critical database initialization failure: ${e.message}", e)
                throw if (e is IllegalStateException) e else IllegalStateException("Failed to initialize encrypted database: ${e.message}", e)
            } finally {
                activePassphrase.fill(0)
            }
        }

        fun closeDatabase() {
            INSTANCE?.let {
                if (it.isOpen) {
                    it.close()
                }
                INSTANCE = null
            }
        }
    }
}
