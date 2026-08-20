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
        if (packageName == this.packageName) return

        // Deliberately re-evaluate on every matching event, even if it's for
        // the same package as last time. LockOverlayService.show() is cheap
        // to call when the overlay is already up (it's a no-op), and this is
        // what lets the blocker come back if it was ever dismissed some
        // other way while the user is still sitting inside a locked app.
        handleAppSwitch(packageName)
    }

    private fun handleAppSwitch(packageName: String) {
        if (!preferencesManager.isLocked) return

        CoroutineScope(Dispatchers.IO).launch {
            val allowedApp = db.allowedAppDao().getByPackage(packageName)
            if (allowedApp != null) return@launch

            launch(Dispatchers.Main) {
                LockOverlayService.show(this@AppLockAccessibilityService)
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