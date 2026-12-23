package com.venkatbhoogarbh.CipherTrack

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

enum class CoordinatorState {
    NORMAL,
    DRAINING,
    MAINTENANCE,
    RECOVERY_REQUIRED
}

class DatabasePermitContext(val held: Boolean = true) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<DatabasePermitContext>
}

class PermitToken internal constructor(internal val coordinator: DatabaseCoordinator) {
    internal val released = AtomicBoolean(false)
}

data class MaintenanceSetup(val targetGen: Long, val deferred: CompletableDeferred<Unit>?)

class MutationTracker {
    private val mutationStarted = AtomicBoolean(false)
    fun markMutationStarted() {
        mutationStarted.set(true)
    }
    fun hasMutationStarted(): Boolean = mutationStarted.get()
}

class DatabaseCoordinator {
    private val mutex = Mutex()
    private var state = CoordinatorState.NORMAL
    private var activeOperations = 0
    private var generation = 0L
    private var drainGeneration = -1L
    private var drainDeferred: CompletableDeferred<Unit>? = null
    private val admissionQueue = ArrayDeque<CompletableDeferred<Unit>>()

    suspend fun getCurrentState(): CoordinatorState = mutex.withLock { state }
    suspend fun getActiveOperations(): Int = mutex.withLock { activeOperations }

    suspend fun acquirePermit(): PermitToken {
        if (coroutineContext[DatabasePermitContext]?.held == true) {
            throw IllegalStateException("Nested permit acquisition is prohibited.")
        }

        while (true) {
            val deferred = mutex.withLock {
                when (state) {
                    CoordinatorState.NORMAL -> {
                        activeOperations++
                        return PermitToken(this)
                    }
                    CoordinatorState.DRAINING, CoordinatorState.MAINTENANCE -> {
                        val def = CompletableDeferred<Unit>()
                        admissionQueue.addLast(def)
                        def
                    }
                    CoordinatorState.RECOVERY_REQUIRED -> {
                        throw DatabaseRecoveryRequiredException("Database requires recovery.")
                    }
                }
            }

            try {
                deferred.await()
            } catch (e: CancellationException) {
                mutex.withLock {
                    admissionQueue.remove(deferred)
                }
                throw e
            }
        }
    }

    suspend fun releasePermit(token: PermitToken) {
        if (token.coordinator !== this) {
            throw IllegalStateException("PermitToken belongs to a different DatabaseCoordinator instance.")
        }

        val (shouldSignal, genToSignal, targetDeferred) = mutex.withLock {
            if (!token.released.compareAndSet(false, true)) {
                throw IllegalStateException("Permit already released or invalid token.")
            }
            if (activeOperations <= 0) {
                activeOperations = 0
                throw IllegalStateException("Permit release underflow: activeOperations is <= 0")
            }
            activeOperations--
            val signal = (activeOperations == 0 && state == CoordinatorState.DRAINING)
            Triple(signal, drainGeneration, drainDeferred)
        }

        if (shouldSignal) {
            signalDrainCompletion(genToSignal, targetDeferred)
        }
    }

    private suspend fun signalDrainCompletion(targetGen: Long, deferred: CompletableDeferred<Unit>?) {
        mutex.withLock {
            if (drainGeneration == targetGen && state == CoordinatorState.DRAINING) {
                state = CoordinatorState.MAINTENANCE
                drainDeferred = null
                deferred?.complete(Unit)
            }
        }
    }

    suspend fun <T> withPermit(block: suspend () -> T): T {
        if (coroutineContext[DatabasePermitContext]?.held == true) {
            throw IllegalStateException("Nested permit acquisition is prohibited.")
        }
        val token = acquirePermit()
        try {
            return withContext(DatabasePermitContext(true)) {
                block()
            }
        } finally {
            releasePermit(token)
        }
    }

    suspend fun initiateMaintenance(block: suspend (mutationTracker: MutationTracker) -> Unit) {
        val setup = mutex.withLock {
            if (state != CoordinatorState.NORMAL) {
                throw IllegalStateException("Maintenance already in progress or invalid state: $state")
            }
            state = CoordinatorState.DRAINING
            generation++
            drainGeneration = generation
            if (activeOperations == 0) {
                state = CoordinatorState.MAINTENANCE
                MaintenanceSetup(drainGeneration, null)
            } else {
                val def = CompletableDeferred<Unit>()
                drainDeferred = def
                MaintenanceSetup(drainGeneration, def)
            }
        }

        if (setup.deferred != null) {
            try {
                setup.deferred.await()
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    mutex.withLock {
                        if (drainGeneration == setup.targetGen && state == CoordinatorState.DRAINING) {
                            drainDeferred = null
                            state = CoordinatorState.NORMAL
                            val waiters = admissionQueue.toList()
                            admissionQueue.clear()
                            waiters.forEach { it.complete(Unit) }
                        }
                    }
                }
                throw e
            }
        }

        val tracker = MutationTracker()
        try {
            block(tracker)
        } catch (e: Exception) {
            withContext(NonCancellable) {
                mutex.withLock {
                    if (drainGeneration == setup.targetGen) {
                        if (e is CancellationException && !tracker.hasMutationStarted()) {
                            state = CoordinatorState.NORMAL
                        } else {
                            state = CoordinatorState.RECOVERY_REQUIRED
                        }
                    }
                }
            }
            throw e
        } finally {
            withContext(NonCancellable) {
                completeMaintenance(setup.targetGen)
            }
        }
    }

    private suspend fun completeMaintenance(targetGen: Long) {
        mutex.withLock {
            if (drainGeneration == targetGen) {
                if (state != CoordinatorState.RECOVERY_REQUIRED) {
                    state = CoordinatorState.NORMAL
                }
                drainDeferred = null
                val waiters = admissionQueue.toList()
                admissionQueue.clear()
                waiters.forEach { it.complete(Unit) }
            }
        }
    }
}
