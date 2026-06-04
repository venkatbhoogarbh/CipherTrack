package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

object RootDetectionUtil {
    private const val TAG = "RootDetectionUtil"

    // Common su binary locations
    private val suPaths = listOf(
        "/system/app/Superuser.apk",
        "/sbin/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/su"
    )

    // Common superuser package names
    private val suPackages = listOf(
        "com.noshufou.android.su",
        "com.thirdparty.superuser",
        "eu.chainfire.supersu",
        "com.koushikdutta.superuser",
        "com.kingroot.kinguser",
        "com.kingo.root",
        "com.quackquack.superuser",
        "com.topjohnwu.magisk"
    )

    /**
     * Returns true when the device appears to be rooted / compromised by one of the heuristics.
     * This is a lightweight set of checks and can produce false positives/negatives.
     */
    fun isDeviceRooted(context: Context): Boolean {
        try {
            if (checkBuildTags()) return true
            if (checkSuBinary()) return true
            if (checkSuUsingWhich()) return true
            if (checkForSuPackages(context)) return true
        } catch (e: Exception) {
            Log.w(TAG, "Root detection failed: ${e.message}")
        }
        return false
    }

    private fun checkBuildTags(): Boolean {
        val tags = Build.TAGS
        return tags != null && tags.contains("test-keys")
    }

    private fun checkSuBinary(): Boolean {
        for (path in suPaths) {
            try {
                val f = File(path)
                if (f.exists()) {
                    return true
                }
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun checkSuUsingWhich(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("/system/xbin/which", "su"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val line = reader.readLine()
            reader.close()
            !line.isNullOrEmpty()
        } catch (e: Exception) {
            // Try fallback: /system/bin/which
            try {
                val process = Runtime.getRuntime().exec(arrayOf("/system/bin/which", "su"))
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                val line = reader.readLine()
                reader.close()
                !line.isNullOrEmpty()
            } catch (ex: Exception) {
                false
            }
        }
    }

    private fun checkForSuPackages(context: Context): Boolean {
        return try {
            val pm = context.packageManager
            val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
            for (pkg in packages) {
                val name = pkg.packageName
                if (suPackages.contains(name)) {
                    return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }
}
