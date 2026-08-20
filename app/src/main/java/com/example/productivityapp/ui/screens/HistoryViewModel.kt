package com.example.productivityapp.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.productivityapp.ProductivityApp
import com.example.productivityapp.data.db.entity.DailyUsage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val app: ProductivityApp
) : ViewModel() {

    private val db = app.database

    private val _history = MutableStateFlow<List<DailyUsage>>(emptyList())
    val history: StateFlow<List<DailyUsage>> = _history

    init {
        viewModelScope.launch {
            db.dailyUsageDao().getAllFlow().collect { list ->
                _history.value = list.sortedByDescending { it.date }
            }
        }
    }
}

class HistoryViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ProductivityApp
        return HistoryViewModel(app) as T
    }
}
