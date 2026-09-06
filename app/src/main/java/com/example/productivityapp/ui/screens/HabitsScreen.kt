package com.example.productivityapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.productivityapp.data.db.entity.Habit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val WEEKS_TO_SHOW = 52
private val dialogDateFormat = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
private val monthFormat = SimpleDateFormat("MMM", Locale.getDefault())

private data class SelectedCell(val habitName: String, val dateKey: String, val completed: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(
    viewModel: HabitsViewModel = viewModel(factory = HabitsViewModelFactory())
) {
    val uiState by viewModel.uiState.collectAsState()
    val milestone by viewModel.milestone.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedCell by remember { mutableStateOf<SelectedCell?>(null) }
    var habitPendingDelete by remember { mutableStateOf<Habit?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Habits") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add habit")
                    }
                }
            )
        }
    ) { padding ->
        if (uiState.habits.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No habits yet — tap + to add one",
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
                items(uiState.habits, key = { it.id }) { habit ->
                    val completedDates = remember(uiState.completions, habit.id) {
                        uiState.completions
                            .filter { it.habitId == habit.id }
                            .map { it.date }
                            .toSet()
                    }
                    HabitCard(
                        habit = habit,
                        doneToday = viewModel.today in completedDates,
                        completedDates = completedDates,
                        streak = remember(completedDates) { currentStreak(completedDates, viewModel.today) },
                        totalDays = completedDates.size,
                        onToggleToday = { viewModel.toggleToday(habit.id) },
                        onDelete = { habitPendingDelete = habit },
                        onCellClick = { dateKey, completed ->
                            selectedCell = SelectedCell(habit.name, dateKey, completed)
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddHabitDialog(
            existingNames = remember(uiState.habits) {
                uiState.habits.map { it.name.trim().lowercase() }.toSet()
            },
            onDismiss = { showAddDialog = false },
            onConfirm = { name ->
                viewModel.addHabit(name)
                showAddDialog = false
            }
        )
    }

    selectedCell?.let { cell ->
        CellDetailDialog(cell = cell, onDismiss = { selectedCell = null })
    }

    habitPendingDelete?.let { habit ->
        DeleteHabitDialog(
            habit = habit,
            onConfirm = {
                viewModel.deleteHabit(habit)
                habitPendingDelete = null
            },
            onDismiss = { habitPendingDelete = null }
        )
    }

    milestone?.let { reached ->
        MilestoneCelebrationDialog(
            milestone = reached,
            onDismiss = { viewModel.dismissMilestone() }
        )
    }
}

@Composable
private fun MilestoneCelebrationDialog(milestone: StreakMilestone, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "🔥 ${milestone.streakDays}-Day Streak!",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Text(
                text = "You've kept up \"${milestone.habitName}\" for ${milestone.streakDays} days straight. Keep it going!",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Nice!")
            }
        }
    )
}

@Composable
private fun AddHabitDialog(
    existingNames: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()
    val isDuplicate = trimmed.isNotEmpty() && trimmed.lowercase() in existingNames

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New habit") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Habit name") },
                    isError = isDuplicate
                )
                if (isDuplicate) {
                    Text(
                        text = "You already have a habit with this name",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty() && !isDuplicate
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun CellDetailDialog(cell: SelectedCell, onDismiss: () -> Unit) {
    val formattedDate = remember(cell.dateKey) {
        runCatching {
            dialogDateFormat.format(cellDateFormat.parse(cell.dateKey)!!)
        }.getOrDefault(cell.dateKey)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(cell.habitName) },
        text = {
            Column {
                Text(formattedDate, style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (cell.completed) "Completed" else "Not completed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cell.completed)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun DeleteHabitDialog(
    habit: Habit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete habit?") },
        text = {
            Text("This will permanently delete \"${habit.name}\" and all of its tracked history. This can't be undone.")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun HabitCard(
    habit: Habit,
    doneToday: Boolean,
    completedDates: Set<String>,
    streak: Int,
    totalDays: Int,
    onToggleToday: () -> Unit,
    onDelete: () -> Unit,
    onCellClick: (dateKey: String, completed: Boolean) -> Unit
) {
    val color = habitColor(habit)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleToday) {
                    Icon(
                        imageVector = if (doneToday) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (doneToday) "Mark not done today" else "Mark done today",
                        tint = if (doneToday) color else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = habit.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete habit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "🔥 $streak day streak  ·  $totalDays days total",
                style = MaterialTheme.typography.labelMedium,
                color = if (streak > 0) color else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
            ContributionGraph(
                color = color,
                completedDates = completedDates,
                onCellClick = onCellClick,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

private const val MONTH_LABEL_MIN_GAP_WEEKS = 3
private val WEEKDAY_ROW_LABELS = listOf(null, "Mon", null, "Wed", null, "Fri", null) // Sun..Sat

@Composable
private fun ContributionGraph(
    color: Color,
    completedDates: Set<String>,
    onCellClick: (dateKey: String, completed: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { Calendar.getInstance().apply { clearTime() } }
    val gridStart = remember(today) {
        (today.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -(get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY))
            add(Calendar.WEEK_OF_YEAR, -(WEEKS_TO_SHOW - 1))
        }
    }
    val todayKey = remember(today) { cellDateFormat.format(today.time) }

    val monthLabels = remember(gridStart) {
        val labels = arrayOfNulls<String>(WEEKS_TO_SHOW)
        var lastMonth = -1
        var lastLabeledIndex = -MONTH_LABEL_MIN_GAP_WEEKS
        for (weekIndex in 0 until WEEKS_TO_SHOW) {
            val weekStart = (gridStart.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, weekIndex * 7)
            }
            val month = weekStart.get(Calendar.MONTH)
            if (month != lastMonth && weekIndex - lastLabeledIndex >= MONTH_LABEL_MIN_GAP_WEEKS) {
                labels[weekIndex] = monthFormat.format(weekStart.time)
                lastLabeledIndex = weekIndex
            }
            lastMonth = month
        }
        labels.toList()
    }

    Row(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Spacer(modifier = Modifier.height(16.dp))
            for (dayOfWeek in 0 until 7) {
                Box(modifier = Modifier.size(width = 28.dp, height = 12.dp)) {
                    WEEKDAY_ROW_LABELS[dayOfWeek]?.let { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        val listState = rememberLazyListState()
        LaunchedEffect(Unit) {
            listState.scrollToItem(WEEKS_TO_SHOW - 1)
        }
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            items(WEEKS_TO_SHOW) { weekIndex ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = monthLabels[weekIndex] ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        modifier = Modifier
                            .width(12.dp)
                            .height(16.dp)
                    )
                    for (dayOfWeek in 0 until 7) {
                        val cellDate = (gridStart.clone() as Calendar).apply {
                            add(Calendar.DAY_OF_YEAR, weekIndex * 7 + dayOfWeek)
                        }
                        val cellKey = cellDateFormat.format(cellDate.time)
                        if (cellKey > todayKey) {
                            Spacer(modifier = Modifier.size(12.dp))
                        } else {
                            val completed = cellKey in completedDates
                            val description = runCatching {
                                dialogDateFormat.format(cellDateFormat.parse(cellKey)!!)
                            }.getOrDefault(cellKey) + if (completed) ", completed" else ", not completed"
                            ContributionCell(
                                completed = completed,
                                color = color,
                                description = description,
                                onClick = { onCellClick(cellKey, completed) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributionCell(completed: Boolean, color: Color, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (completed) color else MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = description, onClick = onClick)
    )
}

private fun Calendar.clearTime(): Calendar = apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}
