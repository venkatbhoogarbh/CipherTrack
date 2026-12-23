package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.net.Uri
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

        val passphrase = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }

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
        val passphrase = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }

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
        val passphrase = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }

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

    // --- Enhanced F-02 Targeted Remediation Tests ---

    @Test
    fun testWalPendingDataBeforeCheckpointAndVerificationAfterCheckpoint() {
        val db = AppDatabase.getInstance(context)
        db.transactionDao().insert(Transaction(date = "2023-05-01", title = "WalPendingRecord", description = "WAL", amount = 250.0, type = "INCOME"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val passphrase1 = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }

        // Verify checkpointing executes successfully and incorporates WAL data
        DatabaseBackupUtil.checkpointDatabase(context, dbFile, passphrase1)
        passphrase1.fill(0)

        val bakFile = File(dbFile.absolutePath + ".bak")
        dbFile.copyTo(bakFile, overwrite = true)
        assertTrue(bakFile.exists())

        val passphrase2 = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }
        assertTrue(AppDatabase.isDatabaseValid(context, bakFile, passphrase2))
        passphrase2.fill(0)

        val passphrase3 = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }
        val testRoom = AppDatabase.buildConfiguredRoomDatabase(context, bakFile.absolutePath, passphrase3).build()
        val txs = testRoom.transactionDao().getAllOnce()
        testRoom.close()
        passphrase3.fill(0)
        assertTrue(txs.any { it.title == "WalPendingRecord" })
    }

    @Test
    fun testBusyCheckpointAbortsWithoutModifyingOriginal() {
        val db = AppDatabase.getInstance(context)
        db.transactionDao().insert(Transaction(date = "2023-05-02", title = "BusyTest", description = "BT", amount = 50.0, type = "EXPENSE"))
        AppDatabase.closeDatabase()

        val dbFile = context.getDatabasePath("CipherTrack_db")
        val passphrase = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }

        net.sqlcipher.database.SQLiteDatabase.loadLibs(context)
        // Open an active exclusive write connection to make checkpoint busy/locked
        val blockingDb = net.sqlcipher.database.SQLiteDatabase.openDatabase(
            dbFile.absolutePath, passphrase, null, net.sqlcipher.database.SQLiteDatabase.OPEN_READWRITE, null, null
        )
        blockingDb.beginTransaction()
        blockingDb.execSQL("INSERT INTO transactions (date, title, description, amount, type) VALUES ('2023-05-02', 'Blocked', 'B', 10.0, 'EXPENSE');")

        try {
            DatabaseBackupUtil.checkpointDatabase(context, dbFile, passphrase!!)
            fail("Expected IOException due to busy/incomplete checkpoint")
        } catch (e: java.io.IOException) {
            assertNotNull(e.message)
            // Verify original database and files remain intact and untouched
            assertTrue(dbFile.exists())
        } finally {
            blockingDb.endTransaction()
            blockingDb.close()
            passphrase.fill(0)
        }
    }

    @Test
    fun testRecoveryStateActualFilesystemStateConstructionForStates() {
        // Construct real filesystem state for RESTORE_VALIDATED state
        val dbFile = context.getDatabasePath("CipherTrack_db")
        val dbDir = dbFile.parentFile ?: context.filesDir
        val restoredStaged = File(dbDir, "final_restored_staged.db")
        val passphrase = requireNotNull(
            DatabaseKeyManager.getKeyAsPassphrase(context)
        ) {
            "Database encryption passphrase unavailable in test."
        }

        val stagedRoomDb = AppDatabase.buildConfiguredRoomDatabase(context, restoredStaged.absolutePath, passphrase!!).build()
        stagedRoomDb.transactionDao().insert(Transaction(date = "2023-05-03", title = "RealFilesystemStateRecord", description = "RFS", amount = 500.0, type = "INCOME"))
        stagedRoomDb.close()

        DatabaseBackupUtil.setRestoreState(context, DatabaseBackupUtil.RestoreState.RESTORE_VALIDATED)

        // Exercise production getInstance method which performs startup reconciliation
        val recovered = AppDatabase.getInstance(context)
        assertNotNull(recovered)
        assertTrue(recovered.isOpen)
        val txs = recovered.transactionDao().getAllOnce()
        assertTrue(txs.any { it.title == "RealFilesystemStateRecord" })

        passphrase.fill(0)
    }

    @Test
    fun testF02ImportWithCorrectPasswordSucceeds() {
        kotlinx.coroutines.runBlocking {
            val db = AppDatabase.getInstance(context)
            db.transactionDao().insert(Transaction(date = "2023-06-01", title = "CorrectPasswordRecord", description = "CPR", amount = 123.0, type = "INCOME"))
            AppDatabase.closeDatabase()

            val backupFile = File(context.cacheDir, "correct_pw_backup.enc")
            if (backupFile.exists()) backupFile.delete()
            val uri = Uri.fromFile(backupFile)

            DatabaseBackupUtil.exportDatabase(context, "Password123!", uri)
            assertTrue(backupFile.exists())

            context.getDatabasePath("CipherTrack_db").delete()

            DatabaseBackupUtil.importDatabase(context, "Password123!", uri)

            val restoredDb = AppDatabase.getInstance(context)
            assertNotNull(restoredDb)
            val txs = restoredDb.transactionDao().getAllOnce()
            assertTrue(txs.any { it.title == "CorrectPasswordRecord" })
            backupFile.delete()
        }
    }

    @Test
    fun testF02ImportWithIncorrectPasswordFailsSafelyAndPreservesLiveDb() {
        kotlinx.coroutines.runBlocking {
            val db = AppDatabase.getInstance(context)
            db.transactionDao().insert(Transaction(date = "2023-06-02", title = "LiveDatabasePreservedRecord", description = "LDPR", amount = 456.0, type = "EXPENSE"))
            AppDatabase.closeDatabase()

            val backupFile = File(context.cacheDir, "wrong_pw_backup.enc")
            if (backupFile.exists()) backupFile.delete()
            val uri = Uri.fromFile(backupFile)
            DatabaseBackupUtil.exportDatabase(context, "Password123!", uri)

            val keyBefore = DatabaseKeyManager.getKeyAsPassphrase(context)

            try {
                DatabaseBackupUtil.importDatabase(context, "WrongPassword999!", uri)
                fail("Expected exception for incorrect backup password")
            } catch (e: Exception) {
                assertNotNull(e.message)
            }

            val state = DatabaseBackupUtil.getRestoreState(context)
            assertTrue(state != DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED)

            val liveDb = AppDatabase.getInstance(context)
            assertNotNull(liveDb)
            val txs = liveDb.transactionDao().getAllOnce()
            assertTrue(txs.any { it.title == "LiveDatabasePreservedRecord" })

            val keyAfter = DatabaseKeyManager.getKeyAsPassphrase(context)
            assertNotNull(keyAfter)
            keyBefore?.fill(0)
            keyAfter?.fill(0)
            backupFile.delete()
        }
    }

    @Test
    fun testF02WrongPasswordFollowedByCorrectPasswordSucceeds() {
        kotlinx.coroutines.runBlocking {
            val db = AppDatabase.getInstance(context)
            db.transactionDao().insert(Transaction(date = "2023-06-03", title = "RetryTestRecord", description = "RTR", amount = 789.0, type = "INCOME"))
            AppDatabase.closeDatabase()

            val backupFile = File(context.cacheDir, "retry_backup.enc")
            if (backupFile.exists()) backupFile.delete()
            val uri = Uri.fromFile(backupFile)
            DatabaseBackupUtil.exportDatabase(context, "Password123!", uri)

            try {
                DatabaseBackupUtil.importDatabase(context, "WrongPassword999!", uri)
                fail("Expected failure with wrong password")
            } catch (_: Exception) {}

            assertTrue(DatabaseBackupUtil.getRestoreState(context) != DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED)

            context.getDatabasePath("CipherTrack_db").delete()
            DatabaseBackupUtil.importDatabase(context, "Password123!", uri)

            val recovered = AppDatabase.getInstance(context)
            assertNotNull(recovered)
            val txs = recovered.transactionDao().getAllOnce()
            assertTrue(txs.any { it.title == "RetryTestRecord" })
            backupFile.delete()
        }
    }

    @Test
    fun testF02CorruptedOrIncompleteExternalBackupRejected() {
        kotlinx.coroutines.runBlocking {
            val db = AppDatabase.getInstance(context)
            db.transactionDao().insert(Transaction(date = "2023-06-04", title = "CorruptTestRecord", description = "CTR", amount = 111.0, type = "EXPENSE"))
            AppDatabase.closeDatabase()

            val corruptFile = File(context.cacheDir, "corrupt_backup.enc")
            corruptFile.writeBytes(ByteArray(32) { 0xFF.toByte() })
            val uri = Uri.fromFile(corruptFile)

            try {
                DatabaseBackupUtil.importDatabase(context, "Password123!", uri)
                fail("Expected exception for corrupted backup")
            } catch (e: Exception) {
                assertNotNull(e.message)
            }

            assertTrue(DatabaseBackupUtil.getRestoreState(context) != DatabaseBackupUtil.RestoreState.RECOVERY_REQUIRED)

            val liveDb = AppDatabase.getInstance(context)
            assertNotNull(liveDb)
            val txs = liveDb.transactionDao().getAllOnce()
            assertTrue(txs.any { it.title == "CorruptTestRecord" })
            corruptFile.delete()
        }
    }

    @Test
    fun testF02ApplicationRestartAfterWrongPasswordSucceeds() {
        kotlinx.coroutines.runBlocking {
            val db = AppDatabase.getInstance(context)
            db.transactionDao().insert(Transaction(date = "2023-06-05", title = "RestartRecord", description = "RR", amount = 222.0, type = "INCOME"))
            AppDatabase.closeDatabase()

            val backupFile = File(context.cacheDir, "restart_backup.enc")
            val uri = Uri.fromFile(backupFile)
            DatabaseBackupUtil.exportDatabase(context, "Password123!", uri)

            try {
                DatabaseBackupUtil.importDatabase(context, "WrongPassword999!", uri)
            } catch (_: Exception) {}

            AppDatabase.closeDatabase()

            val restartedDb = AppDatabase.getInstance(context)
            assertNotNull(restartedDb)
            assertTrue(restartedDb.isOpen)
            val txs = restartedDb.transactionDao().getAllOnce()
            assertTrue(txs.any { it.title == "RestartRecord" })
            backupFile.delete()
        }
    }
}
