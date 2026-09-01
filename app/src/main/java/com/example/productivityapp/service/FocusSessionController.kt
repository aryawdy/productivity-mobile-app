package com.example.productivityapp.service

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.productivityapp.accessibility.AppLockAccessibilityService
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.widget.WidgetUpdater
import com.example.productivityapp.worker.FocusSessionExpiryWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Single entry/exit point for focus sessions, mirroring the singleton-object
 * convention used elsewhere for cross-component actions (WidgetUpdater,
 * LockOverlayService.show/dismiss). Both the automatic-expiry path (the poll
 * loop in ScreenTimeService, the backup worker) and the manual-cancel path
 * (DashboardViewModel) call [end] so neither can leave stale state behind.
 */
object FocusSessionController {

    /**
     * Returns false without starting anything if overlay or accessibility
     * permission is missing -- a session started without those enforces
     * nothing, which would otherwise be a silent, confusing no-op.
     */
    fun start(context: Context, durationMinutes: Int): Boolean {
        if (!Settings.canDrawOverlays(context) || !AppLockAccessibilityService.isEnabled(context)) {
            return false
        }

        val prefs = PreferencesManager(context)
        prefs.focusSessionDurationMinutes = durationMinutes
        prefs.focusSessionEndAtMs = System.currentTimeMillis() + durationMinutes * 60_000L
        prefs.focusSessionActive = true

        // Unlike the daily limit (which only ever gets flipped on from
        // inside an already-running poll loop), starting a session is a
        // direct user tap -- ScreenTimeService may be stopped (the user can
        // turn tracking off from Settings), so make sure it's actually
        // running to enforce and expire the session.
        if (!ScreenTimeService.isRunning) {
            ContextCompat.startForegroundService(context, Intent(context, ScreenTimeService::class.java))
        }

        LockOverlayService.show(context, isCurrentAppAllowed = true, observedAtMs = SystemClock.elapsedRealtime())
        FocusSessionExpiryWorker.schedule(context, durationMinutes)
        CoroutineScope(Dispatchers.Default).launch { WidgetUpdater.refresh(context) }
        return true
    }

    /** Idempotent -- safe to call from multiple paths (poll expiry, backup worker, manual cancel). */
    fun end(context: Context) {
        val prefs = PreferencesManager(context)
        if (!prefs.focusSessionActive) return

        prefs.focusSessionActive = false
        prefs.focusSessionEndAtMs = 0L
        FocusSessionExpiryWorker.cancel(context)

        // Only dismiss if nothing else is holding the lock -- if the daily
        // limit is independently active, leave the overlay up for it.
        if (!prefs.isLocked) {
            LockOverlayService.dismiss(context)
        }
        CoroutineScope(Dispatchers.Default).launch { WidgetUpdater.refresh(context) }
    }
}
