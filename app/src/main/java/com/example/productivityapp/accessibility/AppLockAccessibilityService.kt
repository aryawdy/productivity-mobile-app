package com.example.productivityapp.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.service.LockOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AppLockAccessibilityService : AccessibilityService() {

    private lateinit var preferencesManager: PreferencesManager
    private lateinit var db: AppDatabase

    // A single-threaded dispatcher, not just Dispatchers.IO, so events are
    // resolved strictly in the order they arrived. A fresh scope per event
    // let a slow lookup for an earlier (already-stale) package finish after
    // a fast lookup for the app the user is actually on now, re-showing the
    // blocker a beat late over an allowed app -- another source of the
    // flicker on top of the show-debounce in LockOverlayService.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        db = AppDatabase.getInstance(this)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return

        // Deliberately re-evaluate on every matching event, even if it's for
        // the same package as last time. LockOverlayService.show() is cheap
        // to call when the overlay is already in the right state (it's a
        // no-op), and this is what lets the blocker come back if it was
        // ever dismissed some other way while the user is still sitting
        // inside a locked app -- or come DOWN promptly once the user
        // switches to an allowed app.
        handleAppSwitch(packageName, event.className)
    }

    private fun handleAppSwitch(packageName: String, className: CharSequence?) {
        // Keep the tracked foreground package fresh regardless of lock
        // state -- ScreenTimeService's usage-time accumulation depends on
        // this being accurate all day, not just once the limit is hit.
        // Accessibility events are delivered immediately, unlike
        // UsageStatsManager, which some OEMs (MIUI in particular) throttle
        // or delay by a long margin even with Usage Access granted. When
        // that happens, ScreenTimeService's own polling falls back to
        // whatever this pref last said and never updates again on its own,
        // which is what caused hours of real usage to get silently
        // attributed to whatever app was open the last time a poll
        // actually saw a fresh event (e.g. Settings, from granting
        // permissions) instead of what was actually used afterward.
        if (packageName != this.packageName) {
            preferencesManager.currentForegroundPackage = packageName
        }

        if (!preferencesManager.isLocked) return

        // Captured now, at detection time, rather than after the async
        // allow-list lookup below finishes -- see the comment on
        // LockOverlayService.lastAppliedObservedAtMs for why that matters.
        val observedAtMs = SystemClock.elapsedRealtime()

        if (packageName == this.packageName) {
            // The lock overlay window itself belongs to this same package,
            // so it generates window-state-changed events too. Without this
            // check, showing the overlay would immediately be misread as
            // "the user switched to this app", hiding it again -- which
            // then lets the real blocked app's window regain top spot and
            // re-trigger a show, forever: exactly what looked like the
            // blocker "blinking". Only MainActivity actually genuinely
            // means the user opened this app's own UI.
            if (className?.toString()?.contains("MainActivity") == true) {
                LockOverlayService.show(this, isCurrentAppAllowed = true, observedAtMs = observedAtMs)
            }
            return
        }

        serviceScope.launch {
            val allowedApp = db.allowedAppDao().getByPackage(packageName)
            launch(Dispatchers.Main) {
                LockOverlayService.show(
                    this@AppLockAccessibilityService,
                    isCurrentAppAllowed = allowedApp != null,
                    observedAtMs = observedAtMs
                )
            }
        }
    }

    override fun onInterrupt() {}

    companion object {
        /**
         * Asks the OS directly. The user switches this service on in system
         * Settings, outside the app, so there's no in-app moment to record
         * it -- a stored flag would just stay false forever and block Focus
         * Session even with the service on. Entries are compared as
         * ComponentNames since some OEMs store the short ".Class" form.
         */
        fun isEnabled(context: Context): Boolean {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val self = ComponentName(context, AppLockAccessibilityService::class.java)
            return enabledServices.split(':').any { ComponentName.unflattenFromString(it) == self }
        }
    }
}