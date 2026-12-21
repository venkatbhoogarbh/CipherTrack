package com.venkatbhoogarbh.CipherTrack

import android.app.ActivityManager
import android.content.Context
import android.os.Build

object DeviceCompatibilityUtil {

    /**
     * Checks if the device meets the requirements for the AI model:
     * - Android 13+ (SDK 33)
     * - 5GB+ RAM
     */
    fun isAiSupported(context: Context): Boolean {
        // Rule 1: Android 12 and below -> False
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return false
        }

        // Rule 2: Android 13+ -> Check RAM
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val totalRamBytes = memoryInfo.totalMem
        val totalRamGb = totalRamBytes / (1024.0 * 1024.0 * 1024.0)

        // Threshold: 5GB
        return totalRamGb >= 5.0
    }
}
