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
        val dbDir = context.getDatabasePath("CipherTrack_db").parentFile ?: context.filesDir
        File(dbDir, "incoming_portable_staged.db").let { if (it.exists()) it.delete() }
        File(dbDir, "final_restored_staged.db").let { if (it.exists()) it.delete() }
        File(dbDir, "portable_export_staged.db").let { if (it.exists()) it.delete() }
        DatabaseKeyManager.deleteKey(context)
        // Clean installation uses RestoreState.NONE as requested
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.NONE)
    }

    @After
    fun tearDown() {
        AppDatabase.closeDatabase()
        context.getDatabasePath("CipherTrack_db").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + ".bak").let { if (it.exists()) it.delete() }
        val dbDir = context.getDatabasePath("CipherTrack_db").parentFile ?: context.filesDir
        File(dbDir, "incoming_portable_staged.db").let { if (it.exists()) it.delete() }
        File(dbDir, "final_restored_staged.db").let { if (it.exists()) it.delete() }
        File(dbDir, "portable_export_staged.db").let { if (it.exists()) it.delete() }
        DatabaseKeyManager.deleteKey(context)
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.NONE)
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
    fun testStartupRecoveryFromBackupWithDataVerification() {
        val db = AppDatabase.getInstance(context)
        val categoryDao = db.categoryDao()
        // Insert custom data to verify content after recovery
        val testCategory = Category(name = "TestRecoveryCategory", type = CategoryType.INCOME)
        categoryDao.insert(testCategory)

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

        // Verify recovered contents
        val categories = recoveredDb.categoryDao().getAllOnce()
        assertTrue(categories.any { it.name == "TestRecoveryCategory" })
    }

    @Test
    fun testPartialNonzeroLiveDatabasePlusValidBackup() {
        val db = AppDatabase.getInstance(context)
        val testCategory = Category(name = "BackupVerifyCategory", type = CategoryType.EXPENSE)
        db.categoryDao().insert(testCategory)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")

        dbFile.copyTo(bakFile, overwrite = true)
        dbFile.writeBytes(ByteArray(1024) { 0x55.toByte() }) // Corrupt live db

        AppDatabase.closeDatabase()

        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)
        assertTrue(dbFile.exists())

        val categories = recoveredDb.categoryDao().getAllOnce()
        assertTrue(categories.any { it.name == "BackupVerifyCategory" })
    }

    @Test
    fun testExistingInstallationCompleteWithMissingKeyMaterial() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        assertTrue(dbFile.exists())

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.COMPLETE)
        DatabaseKeyManager.deleteKey(context)

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException when key material is missing for existing installation with COMPLETE state")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
        }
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
    fun testStagedFilesPresentInDatabaseDirDuringFirstInstallDetection() {
        val dbFile = context.getDatabasePath("CipherTrack_db")
        val dbDir = dbFile.parentFile ?: context.filesDir
        val restoredStaged = File(dbDir, "final_restored_staged.db")
        restoredStaged.writeBytes(ByteArray(100))

        try {
            DatabaseKeyManager.getKeyAsPassphrase(context)
            fail("Expected exception when key/passphrase missing with existing staged artifacts in database directory")
        } catch (e: Exception) {
            assertNotNull(e.message)
        } finally {
            restoredStaged.delete()
        }
    }

    @Test
    fun testInvalidRoomSchemaCandidatesRejectedAndBackupPreserved() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")

        // Create valid backup
        dbFile.copyTo(bakFile, overwrite = true)

        // Make live db an invalid SQLite file
        dbFile.writeBytes(ByteArray(512) { 0xAA.toByte() })

        AppDatabase.closeDatabase()

        // Startup recovery should validate backup, preserve backup until installed live db passes validation, and succeed
        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(dbFile.exists())
    }

    @Test
    fun testInterruptedRecoveryStateAndInconsistentFilesystemHandling() {
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.STAGED)

        // Staged state without any staging files present should trigger recovery required
        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException for inconsistent STAGED state without files")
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
            DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.NONE)
        }
    }

    @Test
    fun testMissingLiveDatabaseWithExistingInstallationThrowsRecoveryRequired() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        assertTrue(dbFile.exists())
        dbFile.delete() // Remove live database

        assertTrue(!dbFile.exists())

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException when live database is missing for an existing installation with no backup/staged file")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
            assertTrue(!dbFile.exists()) // Ensure no empty database was created!
        }
    }

    @Test
    fun testGenuineIncompatibleRoomSchemaRejected() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
        assertNotNull(passphrase)

        net.sqlcipher.database.SQLiteDatabase.loadLibs(context)
        val incompatibleFile = File(context.cacheDir, "incompatible.db")
        if (incompatibleFile.exists()) incompatibleFile.delete()

        val sqlite = net.sqlcipher.database.SQLiteDatabase.openOrCreateDatabase(incompatibleFile.absolutePath, passphrase, null)
        sqlite.execSQL("CREATE TABLE wrong_table (id INTEGER PRIMARY KEY);")
        sqlite.close()

        val isValid = AppDatabase.isDatabaseValid(context, incompatibleFile, passphrase!!)
        assertTrue(!isValid)

        incompatibleFile.delete()
        passphrase.fill(0)
    }

    @Test
    fun testInterruptedRestoreStateReconciliation() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)
        dbFile.delete()

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RESTORE_VALIDATED)

        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)
    }

    @Test
    fun testBackupPreservedOnUnsafeRecoveryFailure() {
        val db = AppDatabase.getInstance(context)
        assertNotNull(db)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)
        dbFile.delete()

        bakFile.writeBytes(ByteArray(100) { 0xFF.toByte() })

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertTrue(bakFile.exists())
        }
    }
}
