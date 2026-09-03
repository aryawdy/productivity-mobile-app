package com.example.productivityapp.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.productivityapp.ProductivityApp
import com.example.productivityapp.data.db.entity.Habit
import com.example.productivityapp.data.db.entity.HabitCompletion
import com.example.productivityapp.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HabitsUiState(
    val habits: List<Habit> = emptyList(),
    val completions: List<HabitCompletion> = emptyList()
)

data class StreakMilestone(val habitName: String, val streakDays: Int)

class HabitsViewModel(
    private val app: ProductivityApp
) : ViewModel() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val db = app.database
    val today: String get() = dateFormat.format(Date())

    private val _uiState = MutableStateFlow(HabitsUiState())
    val uiState: StateFlow<HabitsUiState> = _uiState

    // Kept separate from _uiState rather than folded into it -- _uiState is
    // fully re-derived from the DB combine() below on every habits/completions
    // change (including the very write that triggers a milestone), so a
    // milestone flag living inside it would get clobbered back to null the
    // instant it was set.
    private val _milestone = MutableStateFlow<StreakMilestone?>(null)
    val milestone: StateFlow<StreakMilestone?> = _milestone

    init {
        viewModelScope.launch {
            combine(
                db.habitDao().getAllFlow(),
                db.habitCompletionDao().getAllFlow()
            ) { habits, completions ->
                HabitsUiState(habits = habits, completions = completions)
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun addHabit(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            db.habitDao().insert(Habit(name = trimmed, createdDate = today))
            WidgetUpdater.refresh(app.applicationContext)
        }
    }

    fun deleteHabit(habit: Habit) {
        viewModelScope.launch {
            db.habitCompletionDao().deleteAllForHabit(habit.id)
            db.habitDao().delete(habit)
            WidgetUpdater.refresh(app.applicationContext)
        }
    }

    fun toggleToday(habitId: Long) {
        viewModelScope.launch {
            val existing = db.habitCompletionDao().get(habitId, today)
            if (existing != null) {
                db.habitCompletionDao().delete(habitId, today)
            } else {
                db.habitCompletionDao().insert(HabitCompletion(habitId, today))
                checkMilestone(habitId)
            }
            WidgetUpdater.refresh(app.applicationContext)
        }
    }

    fun dismissMilestone() {
        _milestone.value = null
    }

    /** Only called right after marking a habit done -- never on un-marking. */
    private suspend fun checkMilestone(habitId: Long) {
        val habit = db.habitDao().getAllFlow().first().find { it.id == habitId } ?: return
        val completedDates = db.habitCompletionDao().getAllFlow().first()
            .filter { it.habitId == habitId }
            .map { it.date }
            .toSet()
        val streak = currentStreak(completedDates, today)
        if (streak in STREAK_MILESTONES) {
            _milestone.value = StreakMilestone(habitName = habit.name, streakDays = streak)
        }
    }
}

class HabitsViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ProductivityApp
        return HabitsViewModel(app) as T
    }
}
