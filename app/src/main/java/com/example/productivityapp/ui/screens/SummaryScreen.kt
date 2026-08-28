package com.example.productivityapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.productivityapp.data.db.entity.Habit
import com.example.productivityapp.ui.components.CompletionDay
import com.example.productivityapp.ui.components.ScreenTimeDay
import com.example.productivityapp.ui.components.WeeklyCompletionChart
import com.example.productivityapp.ui.components.WeeklyScreenTimeChart
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class HabitSummary(
    val habit: Habit,
    val streak: Int,
    val totalDays: Int,
    val completionRate: Int
)

private data class TrendDay(val dateKey: String, val label: String)

private val trendDayLabelFormat = SimpleDateFormat("EEE", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    viewModel: SummaryViewModel = viewModel(factory = SummaryViewModelFactory())
) {
    val uiState by viewModel.uiState.collectAsState()
    val today = viewModel.today

    val summaries = remember(uiState.habits, uiState.completions) {
        uiState.habits.map { habit ->
            val completedDates = uiState.completions
                .filter { it.habitId == habit.id }
                .map { it.date }
                .toSet()
            val total = completedDates.size
            val span = daysSince(habit.createdDate, today)
            val rate = ((total.toFloat() / span) * 100).toInt().coerceIn(0, 100)
            HabitSummary(
                habit = habit,
                streak = currentStreak(completedDates, today),
                totalDays = total,
                completionRate = rate
            )
        }.sortedByDescending { it.streak }
    }

    val doneToday = uiState.completions.count { it.date == today }
    val totalHabits = uiState.habits.size

    val trendDays = remember(today) {
        val cursor = (cellDateFormat.parse(today) ?: return@remember emptyList()).let {
            Calendar.getInstance().apply { time = it; add(Calendar.DAY_OF_YEAR, -6) }
        }
        (0 until 7).map {
            val dateKey = cellDateFormat.format(cursor.time)
            val label = trendDayLabelFormat.format(cursor.time)
            cursor.add(Calendar.DAY_OF_YEAR, 1)
            TrendDay(dateKey, label)
        }
    }

    val screenTimeByDay = remember(trendDays, uiState.dailyUsage) {
        val byDate = uiState.dailyUsage.associateBy { it.date }
        trendDays.map { day ->
            val row = byDate[day.dateKey]
            ScreenTimeDay(
                label = day.label,
                totalMs = row?.totalScreenTimeMs ?: 0L,
                limitReached = row?.limitReached ?: false
            )
        }
    }

    val completionByDay = remember(trendDays, uiState.completions, totalHabits) {
        trendDays.map { day ->
            val done = uiState.completions.count { it.date == day.dateKey }
            val fraction = if (totalHabits == 0) 0f else (done.toFloat() / totalHabits).coerceIn(0f, 1f)
            CompletionDay(day.label, fraction)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Summary") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        if (totalHabits == 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No habits yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                item {
                    WeeklyTrendsCard(screenTimeDays = screenTimeByDay, completionDays = completionByDay)
                }
                item {
                    TodayOverviewCard(doneToday = doneToday, totalHabits = totalHabits)
                }
                items(summaries, key = { it.habit.id }) { summary ->
                    HabitSummaryRow(summary)
                }
            }
        }
    }
}

@Composable
private fun WeeklyTrendsCard(screenTimeDays: List<ScreenTimeDay>, completionDays: List<CompletionDay>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "This Week",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Screen Time",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            WeeklyScreenTimeChart(days = screenTimeDays, modifier = Modifier.fillMaxWidth())

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Habits Completed",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            WeeklyCompletionChart(days = completionDays, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TodayOverviewCard(doneToday: Int, totalHabits: Int) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Today",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$doneToday / $totalHabits habits done",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            val progress = if (totalHabits == 0) 0f else doneToday.toFloat() / totalHabits
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun HabitSummaryRow(summary: HabitSummary) {
    val color = habitColor(summary.habit)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.habit.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "🔥 ${summary.streak} day streak  ·  ${summary.totalDays} days total",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${summary.completionRate}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
