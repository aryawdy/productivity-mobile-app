package com.example.productivityapp.ui.screens

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.productivityapp.ProductivityApp
import com.example.productivityapp.accessibility.AppLockAccessibilityService
import com.example.productivityapp.data.db.entity.AllowedApp
import com.example.productivityapp.service.ScreenTimeService
import com.example.productivityapp.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val dailyLimitMinutes: Int = 120,
    val hasUsageAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibility: Boolean = false,
    val hasBatteryOptimization: Boolean = false,
    val isTracking: Boolean = false,
    val allowedApps: List<AllowedApp> = emptyList(),
    val isAppPickerOpen: Boolean = false,
    val installableApps: List<AppInfo> = emptyList(),
    val habitRemindersEnabled: Boolean = true
)

class SettingsViewModel(
    private val app: ProductivityApp
) : ViewModel() {

    private val db = app.database
    private val prefs = app.preferencesManager

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    init {
        viewModelScope.launch {
            refreshPermissions()
            db.allowedAppDao().getAllFlow().collect { apps ->
                _uiState.value = _uiState.value.copy(allowedApps = apps)
            }
        }
    }

    fun refreshPermissions() {
        val context = app.applicationContext
        _uiState.value = _uiState.value.copy(
            dailyLimitMinutes = prefs.dailyLimitMinutes,
            hasUsageAccess = hasUsageAccess(context),
            hasOverlayPermission = Settings.canDrawOverlays(context),
            hasAccessibility = isAccessibilityServiceEnabled(context),
            hasBatteryOptimization = isIgnoringBatteryOptimizations(context),
            isTracking = ScreenTimeService.isRunning,
            habitRemindersEnabled = prefs.habitRemindersEnabled
        )
    }

    fun setHabitRemindersEnabled(enabled: Boolean) {
        prefs.habitRemindersEnabled = enabled
        _uiState.value = _uiState.value.copy(habitRemindersEnabled = enabled)
    }

    fun setDailyLimit(minutes: Int) {
        prefs.dailyLimitMinutes = minutes
        _uiState.value = _uiState.value.copy(dailyLimitMinutes = minutes)
        // Otherwise the widget's denominator is stale until the next
        // ScreenTimeService throttled push (up to ~60s away).
        viewModelScope.launch { WidgetUpdater.refresh(app.applicationContext) }
    }

    fun removeAllowedApp(app: AllowedApp) {
        viewModelScope.launch {
            db.allowedAppDao().delete(app)
        }
    }

    fun showAppPicker(context: Context) {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.Default) {
                getInstalledLaunchableApps(context)
            }
            _uiState.value = _uiState.value.copy(
                installableApps = apps,
                isAppPickerOpen = true
            )
        }
    }

    fun dismissAppPicker() {
        _uiState.value = _uiState.value.copy(isAppPickerOpen = false)
    }

    fun addAllowedApp(appInfo: AppInfo) {
        viewModelScope.launch {
            db.allowedAppDao().insert(
                AllowedApp(packageName = appInfo.packageName, appName = appInfo.appName)
            )
        }
    }

    fun toggleTracking(context: Context) {
        val intent = Intent(context, ScreenTimeService::class.java)
        if (ScreenTimeService.isRunning) {
            context.stopService(intent)
            ScreenTimeService.isRunning = false
            _uiState.value = _uiState.value.copy(isTracking = false)
        } else {
            context.startForegroundService(intent)
            ScreenTimeService.isRunning = true
            _uiState.value = _uiState.value.copy(isTracking = true)
        }
    }

    private fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val serviceName = "${context.packageName}/${AppLockAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(serviceName, ignoreCase = true) }
    }

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    companion object {
        fun getInstalledLaunchableApps(context: Context): List<AppInfo> {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            return pm.queryIntentActivities(intent, 0).mapNotNull { resolveInfo ->
                val pkg = resolveInfo.activityInfo.packageName
                val appName = resolveInfo.loadLabel(pm).toString()
                AppInfo(packageName = pkg, appName = appName)
            }.sortedBy { it.appName.lowercase() }
        }
    }
}

data class AppInfo(
    val packageName: String,
    val appName: String
)

class SettingsViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ProductivityApp
        return SettingsViewModel(app) as T
    }
}
