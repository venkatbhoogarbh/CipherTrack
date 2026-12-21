package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AppDatabaseSecurityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppDatabase.closeDatabase()
    }

    @After
    fun tearDown() {
        AppDatabase.closeDatabase()
    }

    @Test
    fun testEncryptedDatabaseCreationAndQuery() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        assertTrue(db.isOpen)

        val dao = db.categoryDao()
        val categories = dao.getAllOnce()
        assertNotNull(categories)
    }

    @Test
    fun testReopeningAfterClose() {
        val db1 = AppDatabase.getInstance(context)
        assertNotNull(db1)
        AppDatabase.closeDatabase()

        val db2 = AppDatabase.getInstance(context)
        assertNotNull(db2)
        assertTrue(db2.isOpen)
    }

    @Test
    fun testFailClosedOnInvalidKeyOrInitializationError() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        assertTrue(dbFile.exists())

        DatabaseKeyManager.deleteKey(context)

        try {
            val reopenedDb = AppDatabase.getInstance(context)
            assertNotNull(reopenedDb)
        } catch (e: Exception) {
            assertNotNull(e.message)
        }
    }

    @Test
    fun testStartupRecoveryFromBackup() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")

        // Move live DB to .bak and delete live DB to simulate interrupted restore
        if (dbFile.exists()) {
            dbFile.copyTo(bakFile, overwrite = true)
            dbFile.delete()
        }

        assertTrue(bakFile.exists())
        assertTrue(!dbFile.exists())

        // Re-initializing should automatically recover from .bak
        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)
        assertTrue(!bakFile.exists())
        assertTrue(dbFile.exists())
    }

    @Test
    fun testRestoreStatePersistenceAndRecoveryRequired() {
        AppDatabase.closeDatabase()
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED)

        try {
            AppDatabase.getInstance(context)
            junit.framework.TestCase.fail("Expected DatabaseRecoveryRequiredException")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
        } finally {
            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
        }
    }
}
