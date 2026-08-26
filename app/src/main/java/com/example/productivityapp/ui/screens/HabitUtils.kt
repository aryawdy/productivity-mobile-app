package com.example.productivityapp.ui.screens

import androidx.compose.ui.graphics.Color
import com.example.productivityapp.data.db.entity.Habit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

val cellDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

private val HABIT_COLORS = listOf(
    Color(0xFF2E7D32), // green
    Color(0xFF1565C0), // blue
    Color(0xFFEF6C00), // orange
    Color(0xFFb438d6), // purple
    Color(0xFFC62828), // red
    Color(0xFF01FD0B), // teal
    Color(0xFFf7079f), // pink
    Color(0xFF9E9D24), // olive
    Color(0xFFFFFFFF), // white
    Color(0xFF3cdec6)
)

fun habitColor(habit: Habit): Color =
    HABIT_COLORS[(habit.id % HABIT_COLORS.size).toInt()]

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
