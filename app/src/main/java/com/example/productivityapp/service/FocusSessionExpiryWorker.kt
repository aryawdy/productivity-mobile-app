package com.example.productivityapp.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.productivityapp.service.FocusSessionController
import java.util.concurrent.TimeUnit

/**
 * Backup expiry path for a focus session, alongside the primary one in
 * ScreenTimeService's poll loop -- covers the case where that service isn't
 * running for the whole session (killed, or Usage Access revoked mid-way).
 * doWork() doesn't re-verify the deadline: the only way this fires is at or
 * after the real delay, and FocusSessionController.end() is idempotent, so
 * a session already ended by some other path is simply a no-op here.
 */
class FocusSessionExpiryWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        FocusSessionController.end(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "focus_session_expiry"

        fun schedule(context: Context, durationMinutes: Int) {
            val request = OneTimeWorkRequestBuilder<FocusSessionExpiryWorker>()
                .setInitialDelay(durationMinutes.toLong(), TimeUnit.MINUTES)
                .build()

            // REPLACE, not KEEP (unlike ServiceWatchdogWorker's periodic
            // watchdog) -- a new session starting should always supersede
            // any stale prior one-shot rather than leave it pointing at the
            // old end time.
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
