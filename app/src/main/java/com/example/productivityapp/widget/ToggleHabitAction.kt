package com.example.productivityapp.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.data.db.entity.HabitCompletion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val habitIdKey = ActionParameters.Key<Long>("habit_id")

/**
 * Mirrors HabitsViewModel.toggleToday() exactly (check-then-insert-or-delete
 * on HabitCompletion). Can't reuse the ViewModel directly -- there's no
 * Activity/ViewModel lifecycle inside a widget action -- but reuses the same
 * AppDatabase singleton. Keep this in sync with HabitsViewModel.toggleToday()
 * if that logic ever changes; there's no shared repository layer in this
 * app for the two to go through instead.
 */
class ToggleHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val habitId = parameters[habitIdKey] ?: return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val db = AppDatabase.getInstance(context)
        val existing = db.habitCompletionDao().get(habitId, today)
        if (existing != null) {
            db.habitCompletionDao().delete(habitId, today)
        } else {
            db.habitCompletionDao().insert(HabitCompletion(habitId, today))
        }

        WidgetUpdater.refresh(context)
    }
}
