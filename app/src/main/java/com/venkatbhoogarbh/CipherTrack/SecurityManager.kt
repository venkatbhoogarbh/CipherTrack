package com.venkatbhoogarbh.CipherTrack

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Simple runtime security state holder.
 * Other components can check SecurityManager.isEnvironmentCompromised to decide behavior.
 */
object SecurityManager {
    private val checkLatch = CountDownLatch(1)
    
    @Volatile
    var isEnvironmentCompromised: Boolean = false
        set(value) {
            field = value
            checkLatch.countDown()
        }

    /**
     * Blocks until the environment check is complete or timeout occurs.
     * @return true if check completed, false if timeout
     */
    fun waitForCheck(timeoutMs: Long = 1000): Boolean {
        return try {
            checkLatch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            false
        }
    }
}
