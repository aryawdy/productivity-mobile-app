package com.example.productivityapp.worker

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.productivityapp.service.ScreenTimeService
import java.util.concurrent.TimeUnit

/**
 * Periodically checks whether [ScreenTimeService] is alive and restarts it if
 * the OS (or an aggressive OEM battery manager) has killed it.
 *
 * WorkManager is used instead of a raw Handler/alarm loop because enqueued
 * work survives process death and reboots (once re-enqueued), and it
 * respects Doze instead of fighting it. Android enforces a 15-minute minimum
 * interval for periodic work, so treat this as a safety net -- pair it with
 * START_STICKY, the boot receiver, and a battery optimization exemption
 * rather than relying on it alone.
 */
class ServiceWatchdogWorker(
        context: Context,
        params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!ScreenTimeService.isRunning) {
            val serviceIntent = Intent(applicationContext, ScreenTimeService::class.java)
            ContextCompat.startForegroundService(applicationContext, serviceIntent)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "screen_time_service_watchdog"

        /** Safe to call repeatedly (e.g. from Application.onCreate, boot, and service onCreate). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ServiceWatchdogWorker>(
            15, TimeUnit.MINUTES
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
            )
        }
    }
}