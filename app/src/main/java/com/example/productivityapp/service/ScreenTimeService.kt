package com.example.productivityapp.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.productivityapp.R
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.data.db.entity.AppUsage
import com.example.productivityapp.data.db.entity.DailyUsage
import com.example.productivityapp.receiver.ResetReceiver
import com.example.productivityapp.widget.WidgetUpdater
import com.example.productivityapp.worker.ServiceWatchdogWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ScreenTimeService : Service() {

    private lateinit var preferencesManager: PreferencesManager
    private lateinit var db: AppDatabase
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var usageStatsManager: UsageStatsManager
    private lateinit var powerManager: PowerManager
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    private var currentForegroundPackage: String = ""
    private var totalTodayMs: Long = 0L
    private var lastWidgetPushAtMs: Long = 0L

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val pollingRunnable = object : Runnable {
        override fun run() {
            updateUsage()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        db = AppDatabase.getInstance(this)
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        createNotificationChannel()
        isRunning = true

        // Belt-and-suspenders: make sure the periodic restart check is
        // enqueued even if the service was started some way other than boot
        // (e.g. the user opened the app manually for the first time).
        ServiceWatchdogWorker.schedule(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        scheduleMidnightReset()

        val today = getToday()
        if (preferencesManager.isNewDay(today)) {
            preferencesManager.resetForNewDay(today)
        }

        serviceScope.launch {
            val existing = db.dailyUsageDao().getByDate(today)
            if (existing == null) {
                db.dailyUsageDao().upsert(DailyUsage(date = today, totalScreenTimeMs = 0L))
            }
            totalTodayMs = existing?.totalScreenTimeMs ?: 0L
        }

        handler.post(pollingRunnable)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // On several OEMs, swiping the app away from Recents kills the
        // service despite START_STICKY. Schedule a near-immediate restart so
        // tracking resumes without the user having to reopen the app.
        val restartIntent = Intent(applicationContext, ScreenTimeService::class.java)
        val pendingIntent = PendingIntent.getService(
            this,
            RESTART_REQUEST_CODE,
            restartIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        scheduleAlarmSafely(
            alarmManager = alarmManager,
            clockType = AlarmManager.ELAPSED_REALTIME_WAKEUP,
            triggerAtMillis = SystemClock.elapsedRealtime() + RESTART_DELAY_MS,
            pendingIntent = pendingIntent
        )
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollingRunnable)
        serviceScope.cancel()
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateUsage() {
        val today = getToday()
        val now = System.currentTimeMillis()
        // Some OEMs (MIUI in particular) delay UsageStatsManager event
        // reporting well beyond one poll interval even with Usage Access
        // granted. The loop below only ever keeps the chronologically last
        // event anyway, so a wider lookback than POLL_INTERVAL_MS costs
        // nothing but catches events a tighter window would miss entirely.
        val events = usageStatsManager.queryEvents(now - EVENT_LOOKBACK_MS, now)

        var foregroundPkg = ""
        val usageEvent = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(usageEvent)
            if (usageEvent.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                usageEvent.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            ) {
                foregroundPkg = usageEvent.packageName
            }
        }

        if (foregroundPkg.isEmpty()) {
            foregroundPkg = preferencesManager.currentForegroundPackage
        }

        if (currentForegroundPackage.isEmpty()) {
            currentForegroundPackage = preferencesManager.currentForegroundPackage
        }

        // Accumulate elapsed time on every poll so the timer advances automatically
        // with the actual screen time, instead of only when switching apps.
        if (currentForegroundPackage.isNotEmpty() && powerManager.isInteractive) {
            val timeSpent = now - preferencesManager.lastActiveTime
            if (timeSpent in 1..MAX_INTERVAL_MS) {
                recordAppUsage(currentForegroundPackage, timeSpent, today)
            }
        }
        preferencesManager.lastActiveTime = now

        if (foregroundPkg == packageName || foregroundPkg.isEmpty()) {
            if (currentForegroundPackage.isNotEmpty()) {
                currentForegroundPackage = ""
                preferencesManager.currentForegroundPackage = ""
            }
        } else if (foregroundPkg != currentForegroundPackage) {
            currentForegroundPackage = foregroundPkg
            preferencesManager.currentForegroundPackage = foregroundPkg
        }

        // Capture the foreground app *before* the async limit check below so
        // the blocker-trigger sees the app the user is actually looking at
        // right now, not whatever it is by the time the coroutine runs. The
        // timestamp travels with it to LockOverlayService, which uses it to
        // reject this call if a more recent observation (e.g. from the
        // accessibility service) has already landed by the time this
        // poll's async work finishes.
        val fgPkgForBlockerCheck = currentForegroundPackage
        val observedAtMs = SystemClock.elapsedRealtime()

        serviceScope.launch {
            val current = db.dailyUsageDao().getByDate(today)
            totalTodayMs = current?.totalScreenTimeMs ?: 0L

            val limitMs = preferencesManager.dailyLimitMinutes * 60_000L
            if (totalTodayMs >= limitMs && !preferencesManager.dailyLimitLocked) {
                preferencesManager.dailyLimitLocked = true
                db.dailyUsageDao().upsert(
                    DailyUsage(date = today, totalScreenTimeMs = totalTodayMs, limitReached = true)
                )
                // Bypass the throttle below -- the widget should reflect
                // "limit reached" right away, not up to 60s late.
                WidgetUpdater.refresh(applicationContext)
            }

            // Same continuously-running clock as the daily-limit check above,
            // reused so a focus session's expiry doesn't need its own polling
            // loop. FocusSessionController.end() is idempotent, so this is
            // safe to call every tick even once already ended by some other
            // path (manual cancel, the backup WorkManager shot).
            if (preferencesManager.focusSessionActive &&
                System.currentTimeMillis() >= preferencesManager.focusSessionEndAtMs
            ) {
                FocusSessionController.end(applicationContext)
            }

            // Re-check on every poll, not just the moment the limit is first
            // crossed. The one-time trigger above can miss (e.g. the limit
            // ticks over while the user is sitting on this app's own
            // Dashboard, where there's no foreground package to show the
            // blocker over), which would otherwise leave isLocked = true
            // forever with no overlay ever shown and nothing to retry it.
            // Polling here means the blocker gets asserted for whatever app
            // the user is actually in, independent of the accessibility
            // service ever seeing a window-switch event.
            if (preferencesManager.isLocked) {
                showBlockerIfNeeded(fgPkgForBlockerCheck, observedAtMs)
            }
        }

        updateNotification()

        // Push the widget on a throttle, not every 2s poll -- nobody watches
        // a home-screen widget tick in real time, and the OS rate-limits
        // widget updates anyway. Compared by elapsed time (not poll count)
        // so this doesn't silently break if POLL_INTERVAL_MS is ever tuned.
        if (now - lastWidgetPushAtMs >= WIDGET_PUSH_INTERVAL_MS) {
            lastWidgetPushAtMs = now
            serviceScope.launch { WidgetUpdater.refresh(applicationContext) }
        }
    }

    /**
     * Pokes the lock overlay with whether the current foreground app should
     * be blocked. Also acts as a fallback path to bring the overlay back
     * down for an allowed app (or this app itself) if the accessibility
     * service missed the switch or isn't enabled.
     */
    private suspend fun showBlockerIfNeeded(foregroundPackage: String, observedAtMs: Long) {
        if (foregroundPackage.isEmpty()) return
        val isAllowed = foregroundPackage == packageName ||
                db.allowedAppDao().getByPackage(foregroundPackage) != null
        withContext(Dispatchers.Main) {
            LockOverlayService.show(applicationContext, isCurrentAppAllowed = isAllowed, observedAtMs = observedAtMs)
        }
    }

    private fun recordAppUsage(pkg: String, timeMs: Long, date: String) {
        val key = "${date}_$pkg"
        val pm = applicationContext.packageManager
        serviceScope.launch {
            try {
                val appInfo = try {
                    pm.getApplicationInfo(pkg, 0)
                } catch (e: Exception) {
                    null
                }
                val appName = if (appInfo != null) {
                    pm.getApplicationLabel(appInfo).toString()
                } else pkg

                val existing = db.appUsageDao().getTimeForApp(key)
                val newTime = (existing ?: 0L) + timeMs
                db.appUsageDao().upsert(
                    AppUsage(
                        dateAndPackage = key,
                        date = date,
                        packageName = pkg,
                        appName = appName,
                        timeInForegroundMs = newTime
                    )
                )

                val allKeys = db.appUsageDao().getAllPackageKeysForDate(date)
                val newTotal = allKeys.sumOf { db.appUsageDao().getTimeForApp(it) ?: 0L }
                val limitMs = preferencesManager.dailyLimitMinutes * 60_000L
                db.dailyUsageDao().upsert(
                    DailyUsage(date = date, totalScreenTimeMs = newTotal, limitReached = newTotal >= limitMs)
                )
                totalTodayMs = newTotal
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(getString(R.string.tracking_active))
        .setContentText(getString(R.string.tracking_screen_time))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    private fun updateNotification() {
        val hours = totalTodayMs / 3600000
        val minutes = (totalTodayMs % 3600000) / 60000
        val limitMin = preferencesManager.dailyLimitMinutes
        val limitHours = limitMin / 60
        val limitRemainMin = limitMin % 60

        val contentText = if (preferencesManager.focusSessionActive) {
            getString(R.string.focus_session_notification_text)
        } else if (preferencesManager.dailyLimitLocked) {
            getString(R.string.limit_reached)
        } else {
            "${hours}h ${minutes}m used / ${limitHours}h ${limitRemainMin}m limit"
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.tracking_active))
            .setContentText(contentText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun scheduleMidnightReset() {
        val calendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val intent = Intent(this, ResetReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        scheduleAlarmSafely(
            alarmManager = alarmManager,
            clockType = AlarmManager.RTC_WAKEUP,
            triggerAtMillis = calendar.timeInMillis,
            pendingIntent = pendingIntent
        )
    }

    /**
     * Exact alarms require the user to have granted SCHEDULE_EXACT_ALARM on
     * Android 12+. Rather than crash with a SecurityException when that
     * hasn't happened, fall back to an inexact alarm -- it'll fire a little
     * late, which is fine for a midnight reset or a restart-after-swipe.
     */
    private fun scheduleAlarmSafely(
        alarmManager: AlarmManager,
        clockType: Int,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canScheduleExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
        if (canScheduleExact) {
            alarmManager.setExactAndAllowWhileIdle(clockType, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.set(clockType, triggerAtMillis, pendingIntent)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.tracking_channel_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun getToday(): String = dateFormat.format(Date())

    companion object {
        @Volatile
        var isRunning: Boolean = false

        private const val CHANNEL_ID = "screen_time_tracking"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 2000L
        private const val WIDGET_PUSH_INTERVAL_MS = 60_000L
        private const val EVENT_LOOKBACK_MS = 60_000L
        private const val MAX_INTERVAL_MS = 10_000L
        private const val RESTART_REQUEST_CODE = 2001
        private const val RESTART_DELAY_MS = 1_000L
    }
}