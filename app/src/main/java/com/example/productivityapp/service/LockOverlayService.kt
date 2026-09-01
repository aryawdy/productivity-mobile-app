package com.example.productivityapp.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import java.util.Calendar
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.productivityapp.R
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.data.db.entity.AllowedApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class LockOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var db: AppDatabase
    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var overlayAdded = false
    private var pendingShowRunnable: Runnable? = null

    /**
     * Whether the app currently in the foreground is allow-listed (or is
     * this app itself). Set from the intent that starts/re-pokes this
     * service -- callers compute it fresh from the actual package they just
     * detected, since [PreferencesManager.currentForegroundPackage] can lag
     * a couple of seconds behind. Defaults to false so a bare restart (e.g.
     * the alarm in [scheduleRestart]) fails safe by showing the blocker.
     */
    private var currentAppIsAllowed = false

    /**
     * [SystemClock.elapsedRealtime] of the observation behind the last
     * applied [currentAppIsAllowed]. Callers do an async allow-list lookup
     * before calling [show], so two calls can arrive out of order relative
     * to when the underlying app switches actually happened (a fast lookup
     * for the current app can finish before a slow lookup for an already-
     * stale one). Without this, a stale call can overwrite a fresh one and
     * cause the blocker to flicker back on over an app that's actually
     * allowed. Callers stamp the intent with when they *observed* the
     * switch, not when their lookup finished, so ordering by this value
     * reflects reality even when the lookups themselves finish out of order.
     */
    private var lastAppliedObservedAtMs = Long.MIN_VALUE

    private val countdownRunnable = object : Runnable {
        override fun run() {
            val countdownText = overlayView.findViewById<TextView>(R.id.lock_countdown)

            if (preferencesManager.focusSessionActive) {
                val remainingMs = (preferencesManager.focusSessionEndAtMs - System.currentTimeMillis())
                    .coerceAtLeast(0L)
                val minutes = TimeUnit.MILLISECONDS.toMinutes(remainingMs)
                countdownText?.text = String.format(
                    getString(R.string.focus_session_ends_in_format), minutes
                )
            } else {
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
                countdownText?.text = String.format(
                    getString(R.string.resets_in_format), hours, minutes
                )
            }

            handler.postDelayed(this, 30_000L)
        }
    }

    /**
     * The single source of truth for whether the blocker is allowed to be
     * off-screen. The service only ever fully stops here, when
     * [PreferencesManager.isLocked] turns false (e.g. after the midnight
     * reset) -- never from a user gesture. Otherwise it just re-applies
     * [applyOverlayVisibility], which re-adds the overlay window if it
     * somehow got detached (OEM overlay killers, window manager quirks,
     * etc.) while still locked and not on an allowed app -- so the blocker
     * can't be made to disappear by anything other than the limit actually
     * being lifted or the foreground app actually being allowed.
     */
    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!preferencesManager.isLocked) {
                removeOverlay()
                stopSelf()
                return
            }

            applyOverlayVisibility()
            // The lock *reason* can change while the overlay stays mounted
            // (e.g. a focus session ends right as the daily limit is newly
            // crossed, or vice versa) -- showOverlay() only sets the text
            // once per hide->show transition, so re-apply it here on every
            // tick to pick up a reason switch without a visible flicker.
            if (overlayAdded && ::overlayView.isInitialized && overlayView.isAttachedToWindow) {
                refreshOverlayContent()
            }
            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        db = AppDatabase.getInstance(this)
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

        // No EXTRA_OBSERVED_AT (a bare restart from scheduleRestart(), which
        // carries no extras at all) always applies -- restarts are a rare
        // recovery path, not part of the rapid-switch flow this ordering
        // guard protects, and skipping it here preserves the existing
        // fail-safe-to-showing behavior.
        val observedAtMs = intent?.getLongExtra(EXTRA_OBSERVED_AT, Long.MIN_VALUE) ?: Long.MIN_VALUE
        if (observedAtMs == Long.MIN_VALUE || observedAtMs >= lastAppliedObservedAtMs) {
            if (observedAtMs != Long.MIN_VALUE) lastAppliedObservedAtMs = observedAtMs
            currentAppIsAllowed = intent?.getBooleanExtra(EXTRA_IS_ALLOWED, false) ?: currentAppIsAllowed
        }
        applyOverlayVisibility()

        handler.removeCallbacks(watchdogRunnable)
        handler.postDelayed(watchdogRunnable, WATCHDOG_INTERVAL_MS)
        return START_STICKY
    }

    /**
     * Shows or hides the overlay window based on [currentAppIsAllowed],
     * without stopping the service either way -- staying alive (even while
     * hidden) is what keeps the restart-on-destroy guard in [onDestroy]
     * from firing, so a legitimate "you're on an allowed app" hide doesn't
     * get fought by that same guard.
     *
     * Hiding is instant, but showing is debounced by [SHOW_DEBOUNCE_MS] and,
     * right before it actually happens, re-verified from scratch. Switching
     * into an allowed app is rarely a single clean event -- splash screens,
     * permission dialogs, and launcher transition frames can all momentarily
     * report as "not allowed" before the real app settles in, and a slower
     * app can still be mid-launch by the time the debounce window elapses,
     * with no follow-up event yet to correct [currentAppIsAllowed]. So
     * instead of just trusting whatever that flag says once the debounce
     * fires, [confirmStillNotAllowedThenShow] asks fresh -- pulling the
     * live foreground package rather than waiting on a push that might not
     * have arrived yet -- and only actually adds the window if that says
     * the same thing. A genuinely blocked app still gets covered almost
     * immediately either way.
     */
    private fun applyOverlayVisibility() {
        if (currentAppIsAllowed) {
            pendingShowRunnable?.let { handler.removeCallbacks(it) }
            pendingShowRunnable = null
            removeOverlay()
            return
        }

        val alreadyShowing = overlayAdded && ::overlayView.isInitialized && overlayView.isAttachedToWindow
        if (alreadyShowing || pendingShowRunnable != null) return

        val runnable = Runnable {
            pendingShowRunnable = null
            confirmStillNotAllowedThenShow()
        }
        pendingShowRunnable = runnable
        handler.postDelayed(runnable, SHOW_DEBOUNCE_MS)
    }

    private fun confirmStillNotAllowedThenShow() {
        if (currentAppIsAllowed) return
        if (overlayAdded && ::overlayView.isInitialized && overlayView.isAttachedToWindow) return

        serviceScope.launch {
            val fgPkg = preferencesManager.currentForegroundPackage
            val isAllowedNow = fgPkg.isNotEmpty() &&
                    (fgPkg == packageName || db.allowedAppDao().getByPackage(fgPkg) != null)

            withContext(Dispatchers.Main) {
                if (isAllowedNow) {
                    // The debounce window elapsed with no corrective show()
                    // call, but the live foreground package says otherwise --
                    // trust that over the stale flag and stay hidden.
                    currentAppIsAllowed = true
                    removeOverlay()
                } else if (!currentAppIsAllowed &&
                    (!overlayAdded || !::overlayView.isInitialized || !overlayView.isAttachedToWindow)
                ) {
                    overlayAdded = false
                    showOverlay()
                }
            }
        }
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
        pendingShowRunnable?.let { handler.removeCallbacks(it) }
        pendingShowRunnable = null
        removeOverlay()
        serviceScope.cancel()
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

        refreshOverlayContent()

        // There's no generic tap-to-dismiss gesture on the overlay itself --
        // it only comes down via applyOverlayVisibility() (the limit being
        // lifted, or the foreground app being allowed), or via the quick
        // access shortcuts below for allowed apps specifically.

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
        loadAllowedAppShortcuts()
    }

    /**
     * Sets the overlay's status line for whichever reason is currently
     * locking -- called once from [showOverlay] and again every watchdog
     * tick so a reason change while already mounted doesn't leave stale
     * text on screen (see the comment on [watchdogRunnable]'s call site).
     */
    private fun refreshOverlayContent() {
        val statusText = overlayView.findViewById<TextView>(R.id.lock_status)
        statusText?.text = if (preferencesManager.focusSessionActive) {
            getString(R.string.focus_session_active_status)
        } else {
            val limitHours = preferencesManager.dailyLimitMinutes / 60
            val limitMins = preferencesManager.dailyLimitMinutes % 60
            String.format(getString(R.string.daily_limit_reached_format), limitHours, limitMins)
        }
    }

    /**
     * Populates the "quick access" list on the blocker with the user's
     * allow-listed apps, so they can actually get to something they've
     * allowed without having to fight the always-on-top overlay to find it
     * themselves.
     */
    private fun loadAllowedAppShortcuts() {
        serviceScope.launch {
            val apps = db.allowedAppDao().getAll()
            withContext(Dispatchers.Main) {
                if (overlayAdded) {
                    populateAllowedAppShortcuts(apps)
                }
            }
        }
    }

    private fun populateAllowedAppShortcuts(apps: List<AllowedApp>) {
        val label = overlayView.findViewById<TextView>(R.id.lock_allowed_apps_label)
        val container = overlayView.findViewById<LinearLayout>(R.id.lock_allowed_apps_container)
        container?.removeAllViews()

        if (apps.isEmpty()) {
            label?.visibility = View.GONE
            return
        }
        label?.visibility = View.VISIBLE

        apps.forEach { app ->
            val row = TextView(this).apply {
                text = app.appName
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 15f
                setPadding(32, 28, 32, 28)
                background = GradientDrawable().apply {
                    cornerRadius = 16f
                    setColor(0x33FFFFFF)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { launchAllowedApp(app.packageName) }
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            container?.addView(row, params)
        }
    }

    private fun launchAllowedApp(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Hide immediately rather than waiting for the accessibility service
        // to notice the switch -- applyOverlayVisibility() will simply
        // confirm this once that event arrives. Bump the observed-at clock
        // too, so a lookup for the app being left behind that was already
        // in flight when this was tapped can't land afterwards and undo it.
        lastAppliedObservedAtMs = SystemClock.elapsedRealtime()
        currentAppIsAllowed = true
        removeOverlay()
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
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
        .setContentText(
            if (preferencesManager.focusSessionActive) {
                getString(R.string.focus_session_notification_text)
            } else {
                getString(R.string.limit_reached)
            }
        )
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
        private const val SHOW_DEBOUNCE_MS = 400L
        private const val EXTRA_IS_ALLOWED = "is_allowed"
        private const val EXTRA_OBSERVED_AT = "observed_at_elapsed_ms"

        /**
         * Ensures the service is running and tells it whether the app the
         * caller just detected in the foreground is allowed -- the service
         * shows or hides the overlay accordingly. Cheap to call on every
         * app switch or poll tick; it's a no-op when nothing changes.
         *
         * [observedAtMs] should be [SystemClock.elapsedRealtime] captured at
         * the moment the caller detected the switch, *not* when it finished
         * resolving whether the app is allowed -- callers that do an async
         * allow-list lookup should capture it before that lookup starts.
         * The service uses it to drop stale calls that arrive after a more
         * recent one, which otherwise flickers the blocker back on.
         */
        fun show(
            context: Context,
            isCurrentAppAllowed: Boolean = false,
            observedAtMs: Long = SystemClock.elapsedRealtime()
        ) {
            val intent = Intent(context, LockOverlayService::class.java)
                .putExtra(EXTRA_IS_ALLOWED, isCurrentAppAllowed)
                .putExtra(EXTRA_OBSERVED_AT, observedAtMs)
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