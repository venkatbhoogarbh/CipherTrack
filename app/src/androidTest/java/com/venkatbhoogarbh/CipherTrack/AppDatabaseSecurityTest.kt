package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertTrue
import junit.framework.TestCase.fail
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
        context.getDatabasePath("CipherTrack_db").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + ".bak").let { if (it.exists()) it.delete() }
        File(context.filesDir, "incoming_portable_staged.db").let { if (it.exists()) it.delete() }
        File(context.filesDir, "final_restored_staged.db").let { if (it.exists()) it.delete() }
        DatabaseKeyManager.deleteKey(context)
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
    }

    @After
    fun tearDown() {
        AppDatabase.closeDatabase()
        context.getDatabasePath("CipherTrack_db").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + ".bak").let { if (it.exists()) it.delete() }
        File(context.filesDir, "incoming_portable_staged.db").let { if (it.exists()) it.delete() }
        File(context.filesDir, "final_restored_staged.db").let { if (it.exists()) it.delete() }
        DatabaseKeyManager.deleteKey(context)
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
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
            AppDatabase.getInstance(context)
            fail("Expected exception when opening database with missing required encryption key.")
        } catch (e: Exception) {
            assertTrue(e is DatabaseRecoveryRequiredException || e is IllegalStateException)
        }
    }

    @Test
    fun testStartupRecoveryFromBackup() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")

        if (dbFile.exists()) {
            dbFile.copyTo(bakFile, overwrite = true)
            dbFile.delete()
        }

        assertTrue(bakFile.exists())
        assertTrue(!dbFile.exists())

        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)
        assertTrue(!bakFile.exists())
        assertTrue(dbFile.exists())
    }

    @Test
    fun testPartialNonzeroLiveDatabasePlusValidBackup() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")

        // Create valid backup
        dbFile.copyTo(bakFile, overwrite = true)

        // Corrupt live database with random nonzero bytes (not a valid SQLite DB)
        dbFile.writeBytes(ByteArray(1024) { 0x55.toByte() })

        AppDatabase.closeDatabase()

        // Startup should detect invalid live db, validate backup, and restore successfully
        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)
        assertTrue(dbFile.exists())
    }

    @Test
    fun testCorruptedRestoreStatePreference() {
        val prefs = context.getSharedPreferences("cipher_track_restore_state", Context.MODE_PRIVATE)
        prefs.edit().putString("restore_state", "INVALID_STATE_VALUE").commit()

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException for corrupted restore state")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
        }
    }

    @Test
    fun testStagedFilesPresentDuringFirstInstallDetection() {
        val restoredStaged = File(context.filesDir, "final_restored_staged.db")
        restoredStaged.writeBytes(ByteArray(100))

        // Even though live db is missing, staged files mean it's NOT a first install
        try {
            DatabaseKeyManager.getKeyAsPassphrase(context)
            fail("Expected exception when key/passphrase missing with existing staged artifacts")
        } catch (e: Exception) {
            assertNotNull(e.message)
        } finally {
            restoredStaged.delete()
        }
    }

    @Test
    fun testMissingKeystoreKeyWithExistingDatabase() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        assertTrue(dbFile.exists())

        // Delete keystore key but keep live db
        DatabaseKeyManager.deleteKey(context)

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException when Keystore key is missing for existing database")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
        }
    }

    @Test
    fun testRestoreStatePersistenceAndRecoveryRequired() {
        AppDatabase.closeDatabase()
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED)

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
        } finally {
            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
        }
    }
}
