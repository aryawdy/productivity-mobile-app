package com.example.productivityapp.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.productivityapp.ProductivityApp
import com.example.productivityapp.data.db.entity.AppUsage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DashboardUiState(
    val totalTimeMs: Long = 0L,
    val limitMs: Long = 0L,
    val isLocked: Boolean = false,
    val appUsages: List<AppUsage> = emptyList()
)

class DashboardViewModel(
    private val app: ProductivityApp
) : ViewModel() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val db = app.database
    private val prefs = app.preferencesManager

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState

    init {
        viewModelScope.launch {
            val today = dateFormat.format(Date())
            combine(
                db.dailyUsageDao().getByDateFlow(today),
                db.appUsageDao().getByDateFlow(today)
            ) { dailyUsage, appUsages ->
                val limitMs = prefs.dailyLimitMinutes * 60_000L
                DashboardUiState(
                    totalTimeMs = dailyUsage?.totalScreenTimeMs ?: 0L,
                    limitMs = limitMs.toLong(),
                    isLocked = prefs.isLocked,
                    appUsages = appUsages
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }
}

class DashboardViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ProductivityApp
        return DashboardViewModel(app) as T
    }
}
