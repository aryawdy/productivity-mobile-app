package com.example.productivityapp.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import java.util.Calendar
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.productivityapp.R
import com.example.productivityapp.data.PreferencesManager
import java.util.concurrent.TimeUnit

class LockOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var preferencesManager: PreferencesManager
    private val handler = Handler(Looper.getMainLooper())
    private var overlayAdded = false

    private val countdownRunnable = object : Runnable {
        override fun run() {
            val now = Calendar.getInstance()
            val midnight = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val remainingMs = midnight.timeInMillis - now.timeInMillis
            val hours = TimeUnit.MILLISECONDS.toHours(remainingMs)
            val minutes = TimeUnit.MILLISECONDS.toMinutes(remainingMs) % 60

            val countdownText = overlayView.findViewById<TextView>(R.id.lock_countdown)
            countdownText?.text = String.format(
                getString(R.string.resets_in_format), hours, minutes
            )

            handler.postDelayed(this, 30_000L)
        }
    }

    /**
     * The single source of truth for whether the blocker is allowed to go
     * away. It only ever gets dismissed here, when [PreferencesManager.isLocked]
     * turns false (e.g. after the midnight reset) -- never from a user
     * gesture. It also re-adds the overlay window if it somehow gets
     * detached (OEM overlay killers, window manager quirks, etc.) while the
     * limit is still in effect, so the blocker can't be made to disappear by
     * anything other than the limit actually being lifted.
     */
    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!preferencesManager.isLocked) {
                removeOverlay()
                stopSelf()
                return
            }

            if (!overlayAdded || !overlayView.isAttachedToWindow) {
                overlayAdded = false
                showOverlay()
            }

            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Every start of this service goes through startForegroundService(),
        // which requires startForeground() to be called within a few seconds
        // no matter what -- otherwise the whole app process gets killed with
        // a ForegroundServiceDidNotStartInTimeException. Call it first, even
        // on the early-return path below.
        startForeground(NOTIFICATION_ID, buildNotification())

        if (!preferencesManager.isLocked) {
            // Nothing to enforce -- e.g. a stray restart alarm firing after
            // the limit was already lifted. Don't resurrect the blocker.
            stopSelf()
            return START_NOT_STICKY
        }

        showOverlay()
        handler.removeCallbacks(watchdogRunnable)
        handler.postDelayed(watchdogRunnable, WATCHDOG_INTERVAL_MS)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Swiping the app away from Recents can kill this service on some
        // OEMs even though it's a foreground service. If the limit is still
        // in effect, bring the blocker straight back.
        if (preferencesManager.isLocked) {
            scheduleRestart()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdownRunnable)
        handler.removeCallbacks(watchdogRunnable)
        removeOverlay()
        isRunning = false
        // Being torn down while the limit is still active means this wasn't
        // a legitimate dismissal -- restart so the blocker reappears.
        if (preferencesManager.isLocked) {
            scheduleRestart()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleRestart() {
        val restartIntent = Intent(applicationContext, LockOverlayService::class.java)
        val pendingIntent = PendingIntent.getService(
            this,
            RESTART_REQUEST_CODE,
            restartIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = SystemClock.elapsedRealtime() + RESTART_DELAY_MS
        val canScheduleExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
        if (canScheduleExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent
            )
        } else {
            alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun showOverlay() {
        if (overlayAdded) return
        overlayAdded = true

        overlayView = View.inflate(this, R.layout.overlay_lock_screen, null)

        val quoteText = overlayView.findViewById<TextView>(R.id.lock_quote)
        quoteText?.text = getRandomMotivationalQuote()

        val statusText = overlayView.findViewById<TextView>(R.id.lock_status)
        val limitHours = preferencesManager.dailyLimitMinutes / 60
        val limitMins = preferencesManager.dailyLimitMinutes % 60
        statusText?.text = String.format(
            getString(R.string.daily_limit_reached_format), limitHours, limitMins
        )

        // Note: the layout's dismiss-area view (if present) is intentionally
        // left without a click listener. The blocker only comes down when
        // the daily limit is actually lifted (see watchdogRunnable) -- there
        // is no tap gesture that closes it early anymore.

        overlayView.isFocusable = true
        overlayView.isFocusableInTouchMode = true

        val params = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
        } else {
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
        }

        params.gravity = Gravity.CENTER
        windowManager.addView(overlayView, params)

        handler.post(countdownRunnable)
    }

    private fun removeOverlay() {
        handler.removeCallbacks(countdownRunnable)
        if (overlayAdded) {
            try {
                windowManager.removeView(overlayView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            overlayAdded = false
        }
    }

    private fun getRandomMotivationalQuote(): String {
        val quotes = listOf(
            getString(R.string.quote_1),
            getString(R.string.quote_2),
            getString(R.string.quote_3),
            getString(R.string.quote_4),
            getString(R.string.quote_5)
        )
        return quotes.random()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.tracking_active),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(getString(R.string.limit_reached))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    companion object {
        @Volatile
        var isRunning: Boolean = false

        private const val CHANNEL_ID = "app_lock_overlay"
        private const val NOTIFICATION_ID = 1002
        private const val RESTART_REQUEST_CODE = 3001
        private const val RESTART_DELAY_MS = 1_000L
        private const val WATCHDOG_INTERVAL_MS = 3_000L

        fun show(context: Context) {
            val intent = Intent(context, LockOverlayService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Only call this after the underlying limit has actually been
         * lifted (i.e. after setting [PreferencesManager.isLocked] = false).
         * Calling it while still locked will simply cause the service's own
         * watchdog/restart logic to bring the blocker straight back.
         */
        fun dismiss(context: Context) {
            context.stopService(Intent(context, LockOverlayService::class.java))
        }
    }
}