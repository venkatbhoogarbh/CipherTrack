package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.SharedPreferences

/**
 * BackupReminderManager - Handles logic for offline data backup reminders.
 */
class BackupReminderManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("BackupReminderPrefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LAST_BACKUP_TIMESTAMP = "last_backup_timestamp"
        private const val KEY_BACKUP_INTERVAL_DAYS = "backup_interval_days"
        private const val KEY_SNOOZE_UNTIL_TIMESTAMP = "snooze_until_timestamp"
        
        private const val DEFAULT_INTERVAL_DAYS = 10
        
        // Runtime flag for "Don't remind again for this session"
        private var isDismissedForSession = false
        
        @Volatile
        private var INSTANCE: BackupReminderManager? = null

        fun getInstance(context: Context): BackupReminderManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BackupReminderManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    init {
        // FIRST RUN PROTECTION: Initialize lastBackupTimestamp if it doesn't exist
        if (!prefs.contains(KEY_LAST_BACKUP_TIMESTAMP)) {
            prefs.edit().putLong(KEY_LAST_BACKUP_TIMESTAMP, System.currentTimeMillis()).apply()
        }
    }

    /**
     * Checks if a backup is overdue based on interval.
     */
    fun isBackupOverdue(): Boolean {
        val lastBackup = prefs.getLong(KEY_LAST_BACKUP_TIMESTAMP, 0L)
        val intervalDays = getBackupIntervalDays()
        val intervalMs = intervalDays.toLong() * 24 * 60 * 60 * 1000
        
        return System.currentTimeMillis() >= (lastBackup + intervalMs)
    }

    /**
     * Checks if the reminder popup should be shown at startup.
     */
    fun shouldShowReminderPopup(): Boolean {
        if (!isBackupOverdue()) return false
        if (isDismissedForSession) return false
        
        val snoozeUntil = prefs.getLong(KEY_SNOOZE_UNTIL_TIMESTAMP, 0L)
        return System.currentTimeMillis() > snoozeUntil
    }

    fun getBackupIntervalDays(): Int {
        return prefs.getInt(KEY_BACKUP_INTERVAL_DAYS, DEFAULT_INTERVAL_DAYS)
    }

    fun setBackupIntervalDays(days: Int) {
        prefs.edit().putInt(KEY_BACKUP_INTERVAL_DAYS, days).apply()
    }

    /**
     * Snoozes the reminder for a specific duration in minutes.
     */
    fun snooze(minutes: Int) {
        val snoozeUntil = System.currentTimeMillis() + (minutes.toLong() * 60 * 1000)
        prefs.edit().putLong(KEY_SNOOZE_UNTIL_TIMESTAMP, snoozeUntil).apply()
    }

    /**
     * Suppresses the reminder for the current session.
     */
    fun dismissForSession() {
        isDismissedForSession = true
    }

    /**
     * Resets the backup cycle after a successful backup.
     */
    fun onBackupSuccess() {
        prefs.edit()
            .putLong(KEY_LAST_BACKUP_TIMESTAMP, System.currentTimeMillis())
            .remove(KEY_SNOOZE_UNTIL_TIMESTAMP)
            .apply()
        isDismissedForSession = false
    }
}
