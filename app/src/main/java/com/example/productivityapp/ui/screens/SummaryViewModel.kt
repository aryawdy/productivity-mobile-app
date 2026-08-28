package com.example.productivityapp.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.productivityapp.ProductivityApp
import com.example.productivityapp.data.db.entity.DailyUsage
import com.example.productivityapp.data.db.entity.Habit
import com.example.productivityapp.data.db.entity.HabitCompletion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SummaryUiState(
    val habits: List<Habit> = emptyList(),
    val completions: List<HabitCompletion> = emptyList(),
    val dailyUsage: List<DailyUsage> = emptyList()
)

class SummaryViewModel(
    app: ProductivityApp
) : ViewModel() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val db = app.database
    val today: String = dateFormat.format(Date())

    private val _uiState = MutableStateFlow(SummaryUiState())
    val uiState: StateFlow<SummaryUiState> = _uiState

    init {
        viewModelScope.launch {
            combine(
                db.habitDao().getAllFlow(),
                db.habitCompletionDao().getAllFlow(),
                db.dailyUsageDao().getAllFlow()
            ) { habits, completions, dailyUsage ->
                SummaryUiState(habits = habits, completions = completions, dailyUsage = dailyUsage)
            }.collect { state ->
                _uiState.value = state
            }
        }
    }
}

class SummaryViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ProductivityApp
        return SummaryViewModel(app) as T
    }
}
