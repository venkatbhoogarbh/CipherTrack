package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.concurrent.CountDownLatch

/**
 * Singleton class to handle encrypted storage for sensitive data like PIN and Security Questions.
 * Initialized once to avoid main-thread lag when accessing security settings.
 */
object SecureStorage {
    private const val PREFS_NAME = "cipher_track_secure_prefs"
    private const val KEY_PIN = "user_pin"
    private const val KEY_RECOVERY_KEY = "recovery_key"
    private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    private const val KEY_USE_RANDOM_KEYBOARD = "use_random_keyboard"
    private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
    private const val KEY_LOCKOUT_ELAPSED_TARGET = "lockout_elapsed_target"
    private const val KEY_LOCKOUT_SYSTEM_TARGET = "lockout_system_target"

    private var sharedPrefs: SharedPreferences? = null
    private val initLatch = CountDownLatch(1)

    fun init(context: Context) {
        if (sharedPrefs != null) return

        // Initialize on a background thread to prevent main thread blocking
        Thread {
            try {
                val appContext = context.applicationContext
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                sharedPrefs = EncryptedSharedPreferences.create(
                    appContext,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                android.util.Log.e("SecureStorage", "Failed to initialize EncryptedSharedPreferences", e)
            } finally {
                initLatch.countDown()
            }
        }.start()
    }

    private fun getPrefs(): SharedPreferences {
        initLatch.await() // Blocks until initialization is complete
        return sharedPrefs ?: throw IllegalStateException("SecureStorage not initialized correctly.")
    }

    fun savePin(pin: String) {
        getPrefs().edit().putString(KEY_PIN, pin).apply()
    }

    fun getPin(): String? {
        return getPrefs().getString(KEY_PIN, null)
    }

    fun saveRecoveryKey(key: String) {
        getPrefs().edit().apply {
            putString(KEY_RECOVERY_KEY, key)
            putBoolean(KEY_ONBOARDING_COMPLETE, true)
            apply()
        }
    }
    fun getRecoveryKey(): String? {
        return getPrefs().getString(KEY_RECOVERY_KEY, null)
    }

    private fun hashAnswer(answer: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(answer.trim().lowercase().toByteArray())
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    fun isOnboardingComplete(): Boolean {
        return getPrefs().getBoolean(KEY_ONBOARDING_COMPLETE, false)
    }
    
    fun setUseRandomKeyboard(use: Boolean) {
        getPrefs().edit().putBoolean(KEY_USE_RANDOM_KEYBOARD, use).apply()
    }
    
    fun getUseRandomKeyboard(): Boolean {
        return getPrefs().getBoolean(KEY_USE_RANDOM_KEYBOARD, true)
    }

    fun getFailedAttempts(): Int = getPrefs().getInt(KEY_FAILED_ATTEMPTS, 0)

    fun incrementFailedAttempts(): Int {
        val attempts = getFailedAttempts() + 1
        getPrefs().edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply()
        return attempts
    }

    fun resetFailedAttempts() {
        getPrefs().edit()
            .remove(KEY_FAILED_ATTEMPTS)
            .remove(KEY_LOCKOUT_ELAPSED_TARGET)
            .remove(KEY_LOCKOUT_SYSTEM_TARGET)
            .apply()
    }

    fun setLockout(durationMs: Long) {
        val elapsedTarget = android.os.SystemClock.elapsedRealtime() + durationMs
        val systemTarget = System.currentTimeMillis() + durationMs
        getPrefs().edit()
            .putLong(KEY_LOCKOUT_ELAPSED_TARGET, elapsedTarget)
            .putLong(KEY_LOCKOUT_SYSTEM_TARGET, systemTarget)
            .apply()
    }

    fun getRemainingLockoutMs(): Long {
        val currentElapsed = android.os.SystemClock.elapsedRealtime()
        val currentSystem = System.currentTimeMillis()
        val targetElapsed = getPrefs().getLong(KEY_LOCKOUT_ELAPSED_TARGET, 0L)
        val targetSystem = getPrefs().getLong(KEY_LOCKOUT_SYSTEM_TARGET, 0L)

        if (targetElapsed == 0L) return 0L

        // Detect reboot: if current elapsed is less than target - (some buffer)
        // or simply if current elapsed is less than target but we know target was from a previous boot.
        // A safer way: if currentElapsed < lastRecordedElapsed (but we don't store every tick)
        // Let's assume if currentElapsed is less than the target duration, it's a reboot.
        // Actually, if currentElapsed < targetElapsed, it might just be the timer running.
        // But if currentElapsed < targetElapsed AND targetElapsed > duration, it's likely a reboot? No.
        
        // Let's use the logic: if currentElapsed is less than the target stored, 
        // AND the gap is huge (indicating a reset to 0), we use System time.
        if (currentElapsed < targetElapsed && targetElapsed > 30 * 60 * 1000 && currentElapsed < 10 * 60 * 1000) {
             // Likely a reboot. Fallback to system time.
             val remaining = targetSystem - currentSystem
             return if (remaining > 0) remaining else 0L
        }

        val remaining = targetElapsed - currentElapsed
        return if (remaining > 0) remaining else 0L
    }
}
