package com.example.productivityapp.ui.screens

import androidx.compose.ui.graphics.Color
import com.example.productivityapp.data.db.entity.Habit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

val cellDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

private val HABIT_COLORS = listOf(
    Color(0xFF3B4FE0), // indigo (brand primary)
    Color(0xFF00A896), // teal
    Color(0xFFE8590C), // burnt orange
    Color(0xFF9C36B5), // purple
    Color(0xFFE64980), // pink
    Color(0xFF2F9E44), // green
    Color(0xFFF08C00), // amber
    Color(0xFF1971C2), // blue
    Color(0xFFAE3EC9), // violet
    Color(0xFF0CA678), // emerald
)

fun habitColor(habit: Habit): Color =
    HABIT_COLORS[(habit.id % HABIT_COLORS.size).toInt()]

/** Streak lengths (in days) worth calling out with a celebration. */
val STREAK_MILESTONES = setOf(7, 14, 30, 50, 100, 200, 365)

fun currentStreak(completedDates: Set<String>, today: String): Int {
    val cursor = (cellDateFormat.parse(today) ?: return 0).let {
        Calendar.getInstance().apply { time = it }
    }
    if (today !in completedDates) {
        cursor.add(Calendar.DAY_OF_YEAR, -1)
    }
    var streak = 0
    while (cellDateFormat.format(cursor.time) in completedDates) {
        streak++
        cursor.add(Calendar.DAY_OF_YEAR, -1)
    }
    return streak
}

fun daysSince(dateKey: String, today: String): Int {
    val start = cellDateFormat.parse(dateKey) ?: return 1
    val end = cellDateFormat.parse(today) ?: return 1
    val diffDays = (end.time - start.time) / (24 * 60 * 60 * 1000)
    return (diffDays.toInt() + 1).coerceAtLeast(1)
}
