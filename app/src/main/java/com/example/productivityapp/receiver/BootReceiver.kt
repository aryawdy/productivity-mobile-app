package com.example.productivityapp.receiver

import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Process
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.service.LockOverlayService
import com.example.productivityapp.service.ScreenTimeService
import com.example.productivityapp.widget.WidgetUpdater
import com.example.productivityapp.worker.ServiceWatchdogWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ResetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val preferencesManager = PreferencesManager(context)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val today = dateFormat.format(Date())

        preferencesManager.resetForNewDay(today)
        // Only dismiss if nothing is holding the lock anymore -- an
        // in-progress focus session survives resetForNewDay() by design and
        // shouldn't have its overlay yanked at midnight (it would just
        // bounce back via LockOverlayService's own watchdog anyway, but
        // there's no reason to cause that flicker).
        if (!preferencesManager.isLocked) {
            LockOverlayService.dismiss(context)
        }

        // Exact-at-midnight trigger for the widget's date-keyed habit
        // checklist, rather than waiting on ScreenTimeService's next ~60s
        // push (which could land anywhere relative to the actual rollover).
        CoroutineScope(Dispatchers.Default).launch { WidgetUpdater.refresh(context) }
    }
}

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val preferencesManager = PreferencesManager(context)
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val today = dateFormat.format(Date())

            if (preferencesManager.isNewDay(today)) {
                preferencesManager.resetForNewDay(today)
            }

            ServiceWatchdogWorker.schedule(context)
            HabitReminderReceiver.scheduleNext(context)

            // setupCompleted alone isn't enough: it can be restored by Auto Backup onto a
            // fresh install/new device before usage-access has actually been re-granted there,
            // since OS permissions never survive a reinstall. Re-verify the real grant, the
            // same way MainActivity.startTrackingIfPermitted does.
            if (preferencesManager.setupCompleted && hasUsageAccess(context)) {
                val serviceIntent = Intent(context, ScreenTimeService::class.java)
                context.startForegroundService(serviceIntent)
            }
        }
    }

    private fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
