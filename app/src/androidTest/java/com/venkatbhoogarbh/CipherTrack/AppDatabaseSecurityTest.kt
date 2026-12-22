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
        File(context.getDatabasePath("CipherTrack_db").absolutePath + "-journal").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + "-wal").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + "-shm").let { if (it.exists()) it.delete() }
        DatabaseKeyManager.deleteKey(context)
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
        File(context.getDatabasePath("CipherTrack_db").absolutePath + "-journal").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + "-wal").let { if (it.exists()) it.delete() }
        File(context.getDatabasePath("CipherTrack_db").absolutePath + "-shm").let { if (it.exists()) it.delete() }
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
        dbFile.writeBytes(ByteArray(1024) { 0x55.toByte() })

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

        dbFile.copyTo(bakFile, overwrite = true)
        dbFile.writeBytes(ByteArray(512) { 0xAA.toByte() })

        AppDatabase.closeDatabase()

        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(dbFile.exists())
    }

    @Test
    fun testInterruptedRecoveryStateAndInconsistentFilesystemHandling() {
        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.STAGED)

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
        dbFile.delete()

        assertTrue(!dbFile.exists())

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException when live database is missing for an existing installation with no backup/staged file")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
            assertTrue(!dbFile.exists())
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
    fun testRestoredValidatedInterruptionPreservesAndInstallsStagedReplacement() {
        val db1 = AppDatabase.getInstance(context)
        val dao1 = db1.transactionDao()
        dao1.insert(Transaction(date = "2023-01-01", title = "OldLiveRecord", description = "Old", amount = 100.0, type = "INCOME"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        assertTrue(dbFile.exists())

        val dbDir = dbFile.parentFile ?: context.filesDir
        val restoredStaged = File(dbDir, "final_restored_staged.db")
        val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
        assertNotNull(passphrase)

        val stagedRoomDb = AppDatabase.buildConfiguredRoomDatabase(context, restoredStaged.absolutePath, passphrase!!).build()
        stagedRoomDb.transactionDao().insert(Transaction(date = "2023-01-02", title = "StagedReplacementRecord", description = "Staged", amount = 200.0, type = "INCOME"))
        stagedRoomDb.close()

        assertTrue(restoredStaged.exists())

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RESTORE_VALIDATED)

        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)

        val transactions = recoveredDb.transactionDao().getAllOnce()
        assertTrue(transactions.any { it.title == "StagedReplacementRecord" })
        assertTrue(transactions.none { it.title == "OldLiveRecord" })

        passphrase.fill(0)
    }

    @Test
    fun testInterruptionAfterBackupCreatedAndLiveMovedAndRestoredInstalled() {
        val db1 = AppDatabase.getInstance(context)
        val dao1 = db1.transactionDao()
        dao1.insert(Transaction(date = "2023-01-01", title = "BackupCreatedRecord", description = "BC", amount = 10.0, type = "INCOME"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)

        val dbDir = dbFile.parentFile ?: context.filesDir
        val restoredStaged = File(dbDir, "final_restored_staged.db")
        val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
        assertNotNull(passphrase)

        val stagedRoomDb = AppDatabase.buildConfiguredRoomDatabase(context, restoredStaged.absolutePath, passphrase!!).build()
        stagedRoomDb.transactionDao().insert(Transaction(date = "2023-01-02", title = "StagedInBackupCreated", description = "SIB", amount = 20.0, type = "INCOME"))
        stagedRoomDb.close()

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.BACKUP_CREATED)

        val recoveredDb = AppDatabase.getInstance(context)
        assertNotNull(recoveredDb)
        assertTrue(recoveredDb.isOpen)
        val txs = recoveredDb.transactionDao().getAllOnce()
        assertTrue(txs.any { it.title == "StagedInBackupCreated" })

        passphrase.fill(0)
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

    // --- New Regression Tests for F-02 Requirements ---

    @Test
    fun testCommittedTransactionsInWalBeforeBackupAndBackupPreservation() {
        val db = AppDatabase.getInstance(context)
        val transactionDao = db.transactionDao()
        transactionDao.insert(Transaction(date = "2023-05-01", title = "WalTransaction1", description = "WAL", amount = 150.0, type = "INCOME"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
        assertNotNull(passphrase)

        // Checkpoint WAL to incorporate committed transactions into main db file
        DatabaseBackupUtil.checkpointDatabase(dbFile, passphrase!!)

        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)
        assertTrue(bakFile.exists())

        // Verify backup contains the WAL transaction via isDatabaseValid
        assertTrue(AppDatabase.isDatabaseValid(context, bakFile, passphrase))

        val testRoom = AppDatabase.buildConfiguredRoomDatabase(context, bakFile.absolutePath, passphrase).build()
        val txs = testRoom.transactionDao().getAllOnce()
        testRoom.close()
        assertTrue(txs.any { it.title == "WalTransaction1" })

        passphrase!!.fill(0)
    }

    @Test
    fun testInterruptionDuringSidecarHandling() {
        val db = AppDatabase.getInstance(context)
        db.transactionDao().insert(Transaction(date = "2023-05-02", title = "SidecarTest", description = "SC", amount = 50.0, type = "EXPENSE"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val walFile = File(dbFile.absolutePath + "-wal")
        walFile.writeBytes(ByteArray(64) { 0xEE.toByte() })

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.STAGED)
        val dbDir = dbFile.parentFile ?: context.filesDir
        File(dbDir, "incoming_portable_staged.db").writeBytes(ByteArray(50))

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException for inconsistent STAGED state")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertNotNull(e.message)
        }
    }

    @Test
    fun testInvalidInstalledReplacementPreservesBackup() {
        val db = AppDatabase.getInstance(context)
        db.transactionDao().insert(Transaction(date = "2023-05-03", title = "ValidLive", description = "VL", amount = 75.0, type = "INCOME"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)

        // Corrupt live db file
        dbFile.writeBytes(ByteArray(100) { 0xDD.toByte() })
        val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
        assertNotNull(passphrase)

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RESTORED_DATABASE_INSTALLED)

        val recovered = AppDatabase.getInstance(context)
        assertNotNull(recovered)
        // Should have rolled back from bakFile since live db was invalid
        assertTrue(!bakFile.exists())
        val txs = recovered.transactionDao().getAllOnce()
        assertTrue(txs.any { it.title == "ValidLive" })

        passphrase?.fill(0)
    }

    @Test
    fun testFailedRollbackPreservesBackupAndSetsRecoveryRequired() {
        val db = AppDatabase.getInstance(context)
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)

        // Make both live db and backup invalid/corrupted
        dbFile.delete()
        bakFile.writeBytes(ByteArray(100) { 0xCC.toByte() })

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.BACKUP_CREATED)

        try {
            AppDatabase.getInstance(context)
            fail("Expected DatabaseRecoveryRequiredException when rollback fails validation")
        } catch (e: DatabaseRecoveryRequiredException) {
            assertTrue(bakFile.exists())
        }
    }

    @Test
    fun testSuccessfulRollbackWithContentVerification() {
        val db = AppDatabase.getInstance(context)
        db.transactionDao().insert(Transaction(date = "2023-05-04", title = "RollbackContent", description = "RC", amount = 300.0, type = "INCOME"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)

        // Simulate corrupted new installation
        dbFile.writeBytes(ByteArray(128) { 0x77.toByte() })

        val passphrase = DatabaseKeyManager.getKeyAsPassphrase(context)
        assertNotNull(passphrase)

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.BACKUP_CREATED)

        val recovered = AppDatabase.getInstance(context)
        assertNotNull(recovered)
        val txs = recovered.transactionDao().getAllOnce()
        assertTrue(txs.any { it.title == "RollbackContent" })

        passphrase?.fill(0)
    }

    @Test
    fun testRecoveryFromEachRestoreState() {
        val states = listOf(
            DatabaseBackupUtil.RestoreState.RESTORE_VALIDATED,
            DatabaseBackupUtil.RestoreState.BACKUP_CREATED,
            DatabaseBackupUtil.RestoreState.LIVE_DATABASE_MOVED,
            DatabaseBackupUtil.RestoreState.RESTORED_DATABASE_INSTALLED
        )

        for (state in states) {
            setUp()
            val initDb = AppDatabase.getInstance(context)
            initDb.transactionDao().insert(Transaction(date = "2023-05-05", title = "StateTest_$state", description = "ST", amount = 10.0, type = "INCOME"))
            AppDatabase.closeDatabase()

            val dbFile = context.getDatabasePath("CipherTrack_db")
            val bakFile = File(dbFile.absolutePath + ".bak")
            dbFile.copyTo(bakFile, overwrite = true)

           DatabaseBackupUtil.setRestoreState(context, state)

            val recovered = AppDatabase.getInstance(context)
            assertNotNull(recovered)
            assertTrue(recovered.isOpen)
            recovered.close()
        }
    }
}
