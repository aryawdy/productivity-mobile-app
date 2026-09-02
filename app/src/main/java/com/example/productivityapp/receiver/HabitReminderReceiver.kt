package com.example.productivityapp.receiver

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.productivityapp.MainActivity
import com.example.productivityapp.R
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.ui.screens.currentStreak
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Fires once a day (see [scheduleNext]) and nudges the user about any
 * habits not yet checked off today. Deliberately independent of
 * ScreenTimeService's lifecycle -- habits don't require Usage Access or
 * screen-time tracking to be running at all.
 */
class HabitReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            val preferencesManager = PreferencesManager(appContext)
            if (preferencesManager.habitRemindersEnabled) {
                notifyIncompleteHabits(appContext)
            }
            // Always reschedule, even when reminders are off, so re-enabling
            // the setting later doesn't require an app restart to resume.
            scheduleNext(appContext)
        }
    }

    private suspend fun notifyIncompleteHabits(context: Context) {
        val db = AppDatabase.getInstance(context)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val habits = db.habitDao().getAllFlow().first()
        if (habits.isEmpty()) return

        val completions = db.habitCompletionDao().getAllFlow().first()
        val completedIds = completions.filter { it.date == today }.map { it.habitId }.toSet()
        val incomplete = habits.filter { it.id !in completedIds }
        if (incomplete.isEmpty()) return

        val message = if (incomplete.size == 1) {
            val habit = incomplete.first()
            val completedDates = completions
                .filter { it.habitId == habit.id }
                .map { it.date }
                .toSet()
            val streak = currentStreak(completedDates, today)
            if (streak > 0) {
                context.getString(R.string.habit_reminder_streak_format, streak, habit.name)
            } else {
                context.getString(R.string.habit_reminder_single_format, habit.name)
            }
        } else {
            context.getString(
                R.string.habit_reminder_multi_format,
                incomplete.size,
                incomplete.joinToString(", ") { it.name }
            )
        }

        postNotification(context, message)
    }

    private fun postNotification(context: Context, message: String) {
        createNotificationChannel(context)

        val contentIntent = PendingIntent.getActivity(
            context,
            CONTENT_REQUEST_CODE,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.habit_reminders_channel_name))
            .setContentText(message)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.habit_reminders_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.habit_reminders_channel_desc)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "habit_reminders"
        private const val NOTIFICATION_ID = 1003
        private const val ALARM_REQUEST_CODE = 4001
        private const val CONTENT_REQUEST_CODE = 4002
        private const val REMINDER_HOUR = 20

        fun scheduleNext(context: Context) {
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, REMINDER_HOUR)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                Intent(context, HabitReminderReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            // Same fallback as ScreenTimeService.scheduleAlarmSafely: exact
            // alarms need SCHEDULE_EXACT_ALARM granted on Android 12+, so
            // fail safe to an inexact alarm rather than crash.
            val canScheduleExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    alarmManager.canScheduleExactAlarms()
            if (canScheduleExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, target.timeInMillis, pendingIntent
                )
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, target.timeInMillis, pendingIntent)
            }
        }
    }
}
