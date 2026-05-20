package com.venkatbhoogarbh.CipherTrack

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context

@Database(entities = [Transaction::class, Category::class], version = 3)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(context, AppDatabase::class.java, "CipherTrack_db")
                    .allowMainThreadQueries()
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }
        }
    }
}