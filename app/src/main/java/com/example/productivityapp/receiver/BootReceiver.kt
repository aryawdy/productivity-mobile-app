package com.example.productivityapp.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.service.LockOverlayService
import com.example.productivityapp.service.ScreenTimeService
import com.example.productivityapp.worker.ServiceWatchdogWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ResetReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val preferencesManager = PreferencesManager(context)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val today = dateFormat.format(Date())

        preferencesManager.resetForNewDay(today)
        LockOverlayService.dismiss(context)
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

            if (preferencesManager.setupCompleted) {
                val serviceIntent = Intent(context, ScreenTimeService::class.java)
                context.startForegroundService(serviceIntent)
            }
        }
    }
}
