package com.example.productivityapp.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.service.LockOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppLockAccessibilityService : AccessibilityService() {

    private lateinit var preferencesManager: PreferencesManager
    private lateinit var db: AppDatabase

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        db = AppDatabase.getInstance(this)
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
        if (!preferencesManager.isLocked) return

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
                LockOverlayService.show(this, isCurrentAppAllowed = true)
            }
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val allowedApp = db.allowedAppDao().getByPackage(packageName)
            launch(Dispatchers.Main) {
                LockOverlayService.show(this@AppLockAccessibilityService, isCurrentAppAllowed = allowedApp != null)
            }
        }
    }

    override fun onInterrupt() {}

    companion object {
        fun isEnabled(context: Context): Boolean {
            val prefs = context.getSharedPreferences("productivity_prefs", Context.MODE_PRIVATE)
            return prefs.getBoolean("accessibility_enabled", false)
        }
    }
}