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

    var isLocked: Boolean
        get() = prefs.getBoolean(KEY_IS_LOCKED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_LOCKED, value).apply()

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

    fun isNewDay(currentDate: String): Boolean {
        return lastProcessedDate != currentDate
    }

    fun resetForNewDay(date: String) {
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
    }
}
