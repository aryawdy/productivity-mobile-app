package com.example.productivityapp.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.GlanceTheme
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.productivityapp.MainActivity
import com.example.productivityapp.R
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.data.db.entity.Habit
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TodayWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_COMPACT, SIZE_MEDIUM, SIZE_LARGE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val db = AppDatabase.getInstance(context)
        val preferencesManager = PreferencesManager(context)

        val usedMs = db.dailyUsageDao().getByDate(today)?.totalScreenTimeMs ?: 0L
        val limitMs = preferencesManager.dailyLimitMinutes * 60_000L
        val isLocked = preferencesManager.isLocked

        val habits = db.habitDao().getAllFlow().first()
        val completedIds = db.habitCompletionDao().getAllFlow().first()
            .filter { it.date == today }
            .map { it.habitId }
            .toSet()

        val limitReachedText = context.getString(R.string.limit_reached)

        provideContent {
            GlanceTheme(colors = WidgetColors) {
                WidgetContent(
                    usedMs = usedMs,
                    limitMs = limitMs,
                    isLocked = isLocked,
                    limitReachedText = limitReachedText,
                    habits = habits,
                    completedIds = completedIds
                )
            }
        }
    }

    companion object {
        private val SIZE_COMPACT = DpSize(120.dp, 60.dp)
        private val SIZE_MEDIUM = DpSize(200.dp, 120.dp)
        private val SIZE_LARGE = DpSize(280.dp, 200.dp)
    }
}

@Composable
private fun WidgetContent(
    usedMs: Long,
    limitMs: Long,
    isLocked: Boolean,
    limitReachedText: String,
    habits: List<Habit>,
    completedIds: Set<Long>
) {
    val fraction = if (limitMs > 0) (usedMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f) else 0f
    val remainingMinutes = ((limitMs - usedMs).coerceAtLeast(0L) / 60_000L).toInt()
    val overLimit = isLocked || fraction >= 1f

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Text(
            text = if (overLimit) limitReachedText else "${remainingMinutes}m left today",
            style = TextStyle(
                fontWeight = FontWeight.Bold,
                color = if (overLimit) GlanceTheme.colors.error else GlanceTheme.colors.onSurface
            ),
            maxLines = 1
        )

        Spacer(GlanceModifier.height(6.dp))

        ProgressBar(
            progress = if (overLimit) 1f else fraction,
            isOverLimit = overLimit
        )

        Spacer(GlanceModifier.height(10.dp))

        if (!isLocked) {
            StartFocusSessionRow()
            Spacer(GlanceModifier.height(10.dp))
        }

        if (habits.isEmpty()) {
            Text(
                text = "No habits yet",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant)
            )
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxWidth()) {
                items(habits, itemId = { it.id }) { habit ->
                    HabitRow(habit = habit, isCompleted = habit.id in completedIds)
                }
            }
        }
    }
}

/**
 * Fill/track colors follow this app's own error-state logic (mirrors the
 * fraction >= 1f branch in ui/components/UsageProgressBar.kt) rather than
 * Glance's indicator theming defaults.
 */
@Composable
private fun ProgressBar(progress: Float, isOverLimit: Boolean) {
    LinearProgressIndicator(
        modifier = GlanceModifier.fillMaxWidth().height(8.dp),
        progress = progress.coerceIn(0f, 1f),
        color = if (isOverLimit) GlanceTheme.colors.error else GlanceTheme.colors.primary,
        backgroundColor = GlanceTheme.colors.surfaceVariant
    )
}

@Composable
private fun StartFocusSessionRow() {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(actionRunCallback<StartFocusSessionAction>())
    ) {
        Text(
            text = "▶",
            style = TextStyle(
                fontWeight = FontWeight.Bold,
                color = GlanceTheme.colors.primary
            )
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = "Start ${StartFocusSessionAction.WIDGET_FOCUS_SESSION_MINUTES}m Focus",
            style = TextStyle(color = GlanceTheme.colors.onSurface),
            maxLines = 1
        )
    }
}

@Composable
private fun HabitRow(habit: Habit, isCompleted: Boolean) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(
                actionRunCallback<ToggleHabitAction>(
                    actionParametersOf(habitIdKey to habit.id)
                )
            )
    ) {
        Text(
            text = if (isCompleted) "✓" else "○",
            style = TextStyle(
                fontWeight = FontWeight.Bold,
                color = if (isCompleted) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant
            )
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = habit.name,
            style = TextStyle(color = GlanceTheme.colors.onSurface),
            maxLines = 1
        )
    }
}
