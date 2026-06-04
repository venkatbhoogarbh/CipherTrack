package com.venkatbhoogarbh.CipherTrack

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.util.Log

class CipherTrackApplication : Application() {

    private var activityCount = 0
    private var lastBackgroundTime: Long = 0
    private val AUTO_LOCK_TIMEOUT = 30000L // 30 seconds

    override fun onCreate() {
        super.onCreate()

        // Initialize SecureStorage early to avoid UI lag
        SecureStorage.init(this)

        // Run lightweight root / compromise checks early and set global state.
        Thread {
            try {
                val compromised = RootDetectionUtil.isDeviceRooted(this)
                SecurityManager.isEnvironmentCompromised = compromised
                if (compromised) {
                    Log.w("CipherTrackApplication", "Device appears compromised; database initialization will be blocked.")
                }
            } catch (e: Exception) {
                Log.w("CipherTrackApplication", "Failed to run environment checks: ${e.message}")
                SecurityManager.isEnvironmentCompromised = false
            }
        }.start()

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                activity.window.setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE
                )
            }

            override fun onActivityStarted(activity: Activity) {
                if (activityCount == 0 && lastBackgroundTime > 0) {
                    val timeInBackground = System.currentTimeMillis() - lastBackgroundTime
                    if (timeInBackground >= AUTO_LOCK_TIMEOUT && SecureStorage.isOnboardingComplete()) {
                        // Only auto-lock if we're not already heading to/at the lock screen
                        if (activity !is AppLockActivity) {
                            val intent = Intent(this@CipherTrackApplication, AppLockActivity::class.java)
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            startActivity(intent)
                        }
                    }
                }
                activityCount++
            }

            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}

            override fun onActivityStopped(activity: Activity) {
                activityCount--
                if (activityCount == 0) {
                    lastBackgroundTime = System.currentTimeMillis()
                }
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
