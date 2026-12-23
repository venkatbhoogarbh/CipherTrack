package com.venkatbhoogarbh.CipherTrack

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class DatabaseCoordinatorTest {

    @Test
    fun test1_immediateAdmission() = runBlocking {
        val coordinator = DatabaseCoordinator()
        assertEquals(CoordinatorState.NORMAL, coordinator.getCurrentState())
        assertEquals(0, coordinator.getActiveOperations())

        val token = coordinator.acquirePermit()
        assertEquals(1, coordinator.getActiveOperations())
        coordinator.releasePermit(token)
        assertEquals(0, coordinator.getActiveOperations())
    }

    @Test
    fun test2_multipleConcurrentAdmissions() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val jobs = List(10) {
            launch(Dispatchers.Default) {
                val token = coordinator.acquirePermit()
                yield()
                coordinator.releasePermit(token)
            }
        }
        jobs.joinAll()
        assertEquals(0, coordinator.getActiveOperations())
        assertEquals(CoordinatorState.NORMAL, coordinator.getCurrentState())
    }

    @Test
    fun test3_admissionWhileDrainingAndBarrierSignalling() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val token = coordinator.acquirePermit()

        val maintenanceStarted = CompletableDeferred<Unit>()
        val maintenanceJob = launch(Dispatchers.Default) {
            coordinator.initiateMaintenance { tracker ->
                tracker.markMutationStarted()
                maintenanceStarted.complete(Unit)
            }
        }

        while (coordinator.getCurrentState() != CoordinatorState.DRAINING) {
            yield()
        }
        assertEquals(CoordinatorState.DRAINING, coordinator.getCurrentState())

        val lateAcquire = async(Dispatchers.Default) {
            val lateToken = coordinator.acquirePermit()
            coordinator.releasePermit(lateToken)
        }

        coordinator.releasePermit(token)

        maintenanceJob.join()
        maintenanceStarted.await()
        lateAcquire.await()
        assertEquals(CoordinatorState.NORMAL, coordinator.getCurrentState())
    }

    @Test
    fun test4_admissionAfterMaintenanceCompletes() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val maintenanceExecuted = CompletableDeferred<Unit>()
        coordinator.initiateMaintenance { tracker ->
            tracker.markMutationStarted()
            assertEquals(CoordinatorState.MAINTENANCE, coordinator.getCurrentState())
            maintenanceExecuted.complete(Unit)
        }
        maintenanceExecuted.await()

        val token = coordinator.acquirePermit()
        assertEquals(1, coordinator.getActiveOperations())
        coordinator.releasePermit(token)
    }

    @Test
    fun test5_cancellationWhileWaitingForAdmission() = runBlocking {
        val coordinator = DatabaseCoordinator()
        coordinator.initiateMaintenance { tracker ->
            tracker.markMutationStarted()
            coroutineScope {
                val job = launch(Dispatchers.Default) {
                    try {
                        coordinator.acquirePermit()
                        fail("Should have been cancelled")
                    } catch (_: CancellationException) {
                        // expected
                    }
                }
                yield()
                job.cancelAndJoin()
            }
        }
        assertEquals(CoordinatorState.NORMAL, coordinator.getCurrentState())
    }

    @Test
    fun test6_cancellationWhileWaitingForDrainRestoresNormal() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val token = coordinator.acquirePermit()

        val maintenanceJob = launch(Dispatchers.Default) {
            try {
                coordinator.initiateMaintenance { tracker ->
                    tracker.markMutationStarted()
                    fail("Should not execute maintenance")
                }
            } catch (_: CancellationException) {
                // expected
            }
        }

        while (coordinator.getCurrentState() != CoordinatorState.DRAINING) {
            yield()
        }
        maintenanceJob.cancelAndJoin()

        assertEquals(CoordinatorState.NORMAL, coordinator.getCurrentState())
        coordinator.releasePermit(token)
        assertEquals(0, coordinator.getActiveOperations())
    }

    @Test
    fun test7_foreignTokenReleaseRejected() = runBlocking {
        val coord1 = DatabaseCoordinator()
        val coord2 = DatabaseCoordinator()
        val token1 = coord1.acquirePermit()

        try {
            coord2.releasePermit(token1)
            fail("Expected IllegalStateException for releasing token against foreign coordinator")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("different DatabaseCoordinator instance") == true)
        } finally {
            coord1.releasePermit(token1)
        }
    }

    @Test
    fun test8_multipleMaintenanceAttemptsRejected() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val blockReached = CompletableDeferred<Unit>()
        val maintenanceJob = launch(Dispatchers.Default) {
            coordinator.initiateMaintenance { tracker ->
                tracker.markMutationStarted()
                blockReached.complete(Unit)
                CompletableDeferred<Unit>().await()
            }
        }

        blockReached.await()
        assertEquals(CoordinatorState.MAINTENANCE, coordinator.getCurrentState())

        try {
            coordinator.initiateMaintenance { tracker ->
                tracker.markMutationStarted()
            }
            fail("Expected IllegalStateException for concurrent maintenance")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("Maintenance already in progress") == true)
        } finally {
            maintenanceJob.cancelAndJoin()
        }
    }

    @Test
    fun test9_staleGenerationSignalIgnored() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val token = coordinator.acquirePermit()

        val job1 = launch(Dispatchers.Default) {
            try {
                coordinator.initiateMaintenance { tracker ->
                    tracker.markMutationStarted()
                }
            } catch (_: CancellationException) {}
        }
        while (coordinator.getCurrentState() != CoordinatorState.DRAINING) {
            yield()
        }
        job1.cancelAndJoin()

        assertEquals(CoordinatorState.NORMAL, coordinator.getCurrentState())
        coordinator.releasePermit(token)
        assertEquals(0, coordinator.getActiveOperations())
    }

    @Test
    fun test10_doublePermitRelease() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val token = coordinator.acquirePermit()
        coordinator.releasePermit(token)

        try {
            coordinator.releasePermit(token)
            fail("Expected IllegalStateException for double release")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("already released") == true)
        }
    }

    @Test
    fun test11_counterUnderflowPrevention() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val token = coordinator.acquirePermit()
        coordinator.releasePermit(token)

        try {
            coordinator.releasePermit(token)
            fail("Expected IllegalStateException for re-releasing")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("already released") == true)
        }
    }

    @Test
    fun test12_nestedAcquisitionRejectionViaWithPermit() = runBlocking {
        val coordinator = DatabaseCoordinator()
        coordinator.withPermit {
            try {
                coordinator.withPermit {
                    fail("Should have rejected nested permit acquisition")
                }
            } catch (e: IllegalStateException) {
                assertTrue(e.message?.contains("Nested permit acquisition is prohibited") == true)
            }
        }
        assertEquals(0, coordinator.getActiveOperations())
    }

    @Test
    fun test13_concurrentChildCoroutinesIndependentPermits() = runBlocking {
        val coordinator = DatabaseCoordinator()
        coordinator.withPermit {
            val deferredChild = CoroutineScope(Dispatchers.Default).async {
                val childToken = coordinator.acquirePermit()
                coordinator.releasePermit(childToken)
                true
            }
            assertTrue(deferredChild.await())
        }
        assertEquals(0, coordinator.getActiveOperations())
    }

    @Test
    fun test14_cancellationAfterMutationMarksRecoveryRequired() = runBlocking {
        val coordinator = DatabaseCoordinator()
        val maintenanceJob = launch(Dispatchers.Default) {
            coordinator.initiateMaintenance { tracker ->
                tracker.markMutationStarted()
                throw CancellationException("Post-mutation cancellation")
            }
        }

        try {
            maintenanceJob.join()
        } catch (_: Exception) {}

        assertEquals(CoordinatorState.RECOVERY_REQUIRED, coordinator.getCurrentState())
    }
}
