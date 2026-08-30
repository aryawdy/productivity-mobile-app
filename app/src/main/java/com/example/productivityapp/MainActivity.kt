package com.example.productivityapp

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.service.ScreenTimeService
import com.example.productivityapp.ui.navigation.Routes
import com.example.productivityapp.widget.WidgetUpdater
import com.example.productivityapp.ui.screens.DashboardScreen
import com.example.productivityapp.ui.screens.HabitsScreen
import com.example.productivityapp.ui.screens.SettingsScreen
import com.example.productivityapp.ui.screens.SummaryScreen
import com.example.productivityapp.ui.theme.ProductivityAppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ProductivityAppTheme {
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        // Nothing else in the app ever starts tracking on its
                        // own -- the daily-limit feature is useless if the
                        // user has to know to flip some hidden switch. Do it
                        // here instead, every time the app comes to the
                        // foreground, so granting Usage Access (whether
                        // during onboarding or later from Settings) is
                        // immediately enough to get tracking going.
                        if (event == Lifecycle.Event.ON_RESUME) {
                            startTrackingIfPermitted(context)
                            // Last-resort reconciliation if the midnight
                            // alarm or a service push was missed on this
                            // device -- everything else already pushes the
                            // widget on its own specific trigger.
                            lifecycleScope.launch { WidgetUpdater.refresh(context) }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                label = { Text("Dashboard") },
                                selected = currentRoute == Routes.DASHBOARD,
                                onClick = {
                                    navController.navigate(Routes.DASHBOARD) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                            NavigationBarItem(
                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                label = { Text("Settings") },
                                selected = currentRoute == Routes.SETTINGS,
                                onClick = {
                                    navController.navigate(Routes.SETTINGS) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                            NavigationBarItem(
                                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                                label = { Text("Habits") },
                                selected = currentRoute == Routes.HABITS,
                                onClick = {
                                    navController.navigate(Routes.HABITS) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                            NavigationBarItem(
                                icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                                label = { Text("Summary") },
                                selected = currentRoute == Routes.SUMMARY,
                                onClick = {
                                    navController.navigate(Routes.SUMMARY) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Routes.DASHBOARD,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable(Routes.DASHBOARD) {
                            DashboardScreen()
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen()
                        }
                        composable(Routes.HABITS) {
                            HabitsScreen()
                        }
                        composable(Routes.SUMMARY) {
                            SummaryScreen()
                        }
                    }
                }
            }
        }
    }
}

private fun startTrackingIfPermitted(context: Context) {
    if (ScreenTimeService.isRunning) return

    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        context.packageName
    )
    if (mode != AppOpsManager.MODE_ALLOWED) return

    PreferencesManager(context).setupCompleted = true
    ContextCompat.startForegroundService(context, Intent(context, ScreenTimeService::class.java))
}
