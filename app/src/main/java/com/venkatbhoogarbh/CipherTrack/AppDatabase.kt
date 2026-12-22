package com.venkatbhoogarbh.CipherTrack

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import android.util.Log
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
                // Match the expected schema from the crash log exactly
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                try {
                    initializeDatabase(context)
                } catch (e: Exception) {
                    val message = e.message ?: ""
                    val dbFile = context.getDatabasePath("CipherTrack_db")

                    if (dbFile.exists() && (message.contains("file is not a database") || message.contains("file is encrypted or is not a database") || message.contains("sqlcipher") || message.contains("decryption"))) {
                        Log.e(TAG, "Encrypted database open failure detected. Preserving data and requiring user-facing recovery...", e)
                        // NEVER delete database file or keys automatically!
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
            val bakFile = File(dbFile.absolutePath + ".bak")
            val restoreState = DatabaseBackupUtil.getRestoreState(context)

            if (restoreState == DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED) {
                throw DatabaseRecoveryRequiredException("Application is in recovery-required state due to an incomplete database operation.")
            }

            // Handle missing or partial live database when .bak or restore artifacts exist
            if (!dbFile.exists() || dbFile.length() == 0L) {
                if (dbFile.exists() && dbFile.length() == 0L) {
                    Log.w(TAG, "Live database file is empty (0 bytes). Removing empty file for recovery...")
                    dbFile.delete()
                }
                if (bakFile.exists()) {
                    Log.w(TAG, "Live database missing but .bak backup found! Restoring from .bak...")
                    try {
                        bakFile.copyTo(dbFile, overwrite = true)
                        bakFile.delete()
                        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to restore from .bak during startup recovery", e)
                        throw DatabaseRecoveryRequiredException("Database missing and .bak recovery failed: ${e.message}", e)
                    }
                } else if (restoreState != DatabaseBackupUtil.RestoreState.NONE && restoreState != DatabaseBackupUtil.RestoreState.COMPLETE) {
                    throw DatabaseRecoveryRequiredException("Interrupted database operation detected (state: $restoreState). Recovery required.")
                }
            }

            // If environment is compromised, avoid initializing a persistent DB to prevent crashes.
            // Build an in-memory DB as a safe fallback (non-persistent, ephemeral).
            if (SecurityManager.isEnvironmentCompromised) {
                Log.w(TAG, "Environment compromised — initializing in-memory fallback database")
                val memDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
                return memDb
            }

            // Initialize the hardware-backed encryption key
            DatabaseKeyManager.initializeKey(context)

            val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
            if (passphrase == null) {
                throw IllegalStateException("Failed to retrieve database encryption key from AndroidKeyStore")
            }

            try {
                // Create Room database builder
                val builder = Room.databaseBuilder(context, AppDatabase::class.java, "CipherTrack_db")
                    .allowMainThreadQueries()
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)

                // Mandatory SQLCipher SupportFactory configuration (Fail-Closed)
                val supportFactoryClass = Class.forName("net.sqlcipher.database.SupportFactory")
                val constructor = supportFactoryClass.getConstructor(ByteArray::class.java)
                val factory = constructor.newInstance(passphrase)
                
                val openHelperFactoryMethod = builder.javaClass.getDeclaredMethod(
                    "openHelperFactory",
                    androidx.sqlite.db.SupportSQLiteOpenHelper.Factory::class.java
                )
                openHelperFactoryMethod.invoke(builder, factory)

                val db = builder.build()
                
                // Trigger actual database open to catch encryption errors early
                db.openHelper.writableDatabase
                
                INSTANCE = db
                return db
            } catch (e: Exception) {
                Log.e(TAG, "Critical database initialization failure: ${e.message}", e)
                throw if (e is IllegalStateException) e else IllegalStateException("Failed to initialize encrypted database: ${e.message}", e)
            } finally {
                // Securely zero out key buffer in memory
                passphrase.fill(0)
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