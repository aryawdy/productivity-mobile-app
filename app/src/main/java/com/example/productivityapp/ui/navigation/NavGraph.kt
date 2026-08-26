package com.example.productivityapp.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.productivityapp.ui.screens.DashboardScreen
import com.example.productivityapp.ui.screens.HabitsScreen
import com.example.productivityapp.ui.screens.SettingsScreen
import com.example.productivityapp.ui.screens.SummaryScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val SETTINGS = "settings"
    const val HABITS = "habits"
    const val SUMMARY = "summary"
}

@Composable
fun NavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Routes.DASHBOARD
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
