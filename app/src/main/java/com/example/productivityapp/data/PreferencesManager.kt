package com.example.productivityapp.data

import android.content.Context
import com.example.productivityapp.R

class PreferencesManager(context: Context) {

    private val prefs = context.getSharedPreferences("productivity_prefs", Context.MODE_PRIVATE)

    var dailyLimitMinutes: Int
        get() = prefs.getInt(KEY_DAILY_LIMIT_MINUTES, 120)
        set(value) = prefs.edit().putInt(KEY_DAILY_LIMIT_MINUTES, value).apply()

    var lastProcessedDate: String
        get() = prefs.getString(KEY_LAST_PROCESSED_DATE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_PROCESSED_DATE, value).apply()

    var dailyLimitLocked: Boolean
        get() = prefs.getBoolean(KEY_IS_LOCKED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_LOCKED, value).apply()

    var focusSessionActive: Boolean
        get() = prefs.getBoolean(KEY_FOCUS_SESSION_ACTIVE, false)
        set(value) = prefs.edit().putBoolean(KEY_FOCUS_SESSION_ACTIVE, value).apply()

    var focusSessionEndAtMs: Long
        get() = prefs.getLong(KEY_FOCUS_SESSION_END_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_FOCUS_SESSION_END_AT, value).apply()

    var focusSessionDurationMinutes: Int
        get() = prefs.getInt(KEY_FOCUS_SESSION_DURATION_MINUTES, 0)
        set(value) = prefs.edit().putInt(KEY_FOCUS_SESSION_DURATION_MINUTES, value).apply()

    /** True while either the daily limit or a focus session is in effect. */
    val isLocked: Boolean
        get() = dailyLimitLocked || focusSessionActive

    var usageAccessGranted: Boolean
        get() = prefs.getBoolean(KEY_USAGE_ACCESS_GRANTED, false)
        set(value) = prefs.edit().putBoolean(KEY_USAGE_ACCESS_GRANTED, value).apply()

    var accessibilityServiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_ACCESSIBILITY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ACCESSIBILITY_ENABLED, value).apply()

    var setupCompleted: Boolean
        get() = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        set(value) = prefs.edit().putBoolean(KEY_SETUP_COMPLETED, value).apply()

    var currentForegroundPackage: String
        get() = prefs.getString(KEY_CURRENT_FOREGROUND_PACKAGE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CURRENT_FOREGROUND_PACKAGE, value).apply()

    var lastActiveTime: Long
        get() = prefs.getLong(KEY_LAST_ACTIVE_TIME, System.currentTimeMillis())
        set(value) = prefs.edit().putLong(KEY_LAST_ACTIVE_TIME, value).apply()

    var habitRemindersEnabled: Boolean
        get() = prefs.getBoolean(KEY_HABIT_REMINDERS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_HABIT_REMINDERS_ENABLED, value).apply()

    fun isNewDay(currentDate: String): Boolean {
        return lastProcessedDate != currentDate
    }

    fun resetForNewDay(date: String) {
        // Only the daily-limit lock resets here -- an in-progress focus
        // session has its own end time and must survive the midnight
        // rollover instead of being silently cleared by it.
        prefs.edit()
            .putString(KEY_LAST_PROCESSED_DATE, date)
            .putBoolean(KEY_IS_LOCKED, false)
            .putLong(KEY_LAST_ACTIVE_TIME, System.currentTimeMillis())
            .apply()
    }

    companion object {
        private const val KEY_DAILY_LIMIT_MINUTES = "daily_limit_minutes"
        private const val KEY_LAST_PROCESSED_DATE = "last_processed_date"
        private const val KEY_IS_LOCKED = "is_locked"
        private const val KEY_USAGE_ACCESS_GRANTED = "usage_access_granted"
        private const val KEY_ACCESSIBILITY_ENABLED = "accessibility_enabled"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_CURRENT_FOREGROUND_PACKAGE = "current_foreground_package"
        private const val KEY_LAST_ACTIVE_TIME = "last_active_time"
        private const val KEY_FOCUS_SESSION_ACTIVE = "focus_session_active"
        private const val KEY_FOCUS_SESSION_END_AT = "focus_session_end_at"
        private const val KEY_FOCUS_SESSION_DURATION_MINUTES = "focus_session_duration_minutes"
        private const val KEY_HABIT_REMINDERS_ENABLED = "habit_reminders_enabled"
    }
}
