package com.example.productivityapp.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.productivityapp.data.db.entity.AllowedApp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModelFactory())
) {
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsState()

    var showLimitDialog by remember {
        mutableStateOf(false)
    }

    var sliderValue by remember {
        mutableFloatStateOf(uiState.dailyLimitMinutes.toFloat())
    }

    /*
     * ------------------------------------------------------------
     * REFRESH PERMISSIONS WHEN RETURNING FROM ANDROID SETTINGS
     * ------------------------------------------------------------
     *
     * When the user goes to Android Settings and grants/revokes
     * a permission, the Activity resumes when they press Back.
     *
     * ON_RESUME -> refreshPermissions()
     *
     * This makes the UI update without restarting the app.
     */
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {

        val observer = LifecycleEventObserver { _, event ->

            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Settings")
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {

            /*
             * ----------------------------------------------------
             * DAILY LIMIT
             * ----------------------------------------------------
             */
            item {

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {

                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {

                        Text(
                            text = "Daily Limit",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        val limitMin = uiState.dailyLimitMinutes
                        val hours = limitMin / 60
                        val minutes = limitMin % 60

                        val limitText = if (hours > 0) {
                            "${hours}h ${minutes}m"
                        } else {
                            "${minutes}m"
                        }

                        Text(
                            text = "Current limit: $limitText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(
                            modifier = Modifier.height(12.dp)
                        )

                        Button(
                            onClick = {
                                sliderValue =
                                    uiState.dailyLimitMinutes.toFloat()

                                showLimitDialog = true
                            }
                        ) {
                            Text("Change Limit")
                        }
                    }
                }
            }

            /*
             * ----------------------------------------------------
             * PERMISSIONS
             * ----------------------------------------------------
             */
            item {

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {

                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {

                        Text(
                            text = "Permissions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(
                            modifier = Modifier.height(12.dp)
                        )

                        /*
                         * USAGE ACCESS
                         */
                        PermissionRow(
                            label = "Usage Access",
                            isGranted = uiState.hasUsageAccess,
                            onManage = {

                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_USAGE_ACCESS_SETTINGS
                                    )
                                )
                            }
                        )

                        Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        /*
                         * OVERLAY PERMISSION
                         */
                        PermissionRow(
                            label = "Overlay Permission",
                            isGranted = uiState.hasOverlayPermission,
                            onManage = {

                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse(
                                        "package:${context.packageName}"
                                    )
                                )

                                context.startActivity(intent)
                            }
                        )

                        Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        /*
                         * ACCESSIBILITY SERVICE
                         */
                        PermissionRow(
                            label = "Accessibility Service",
                            isGranted = uiState.hasAccessibility,
                            onManage = {

                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_ACCESSIBILITY_SETTINGS
                                    )
                                )
                            }
                        )

                        Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        /*
                         * BATTERY OPTIMIZATION
                         */
                        PermissionRow(
                            label = "Battery Optimization",
                            isGranted = uiState.hasBatteryOptimization,
                            onManage = {

                                val intent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                ).apply {

                                    data = Uri.parse(
                                        "package:${context.packageName}"
                                    )
                                }

                                context.startActivity(intent)
                            }
                        )
                    }
                }
            }

            /*
             * ----------------------------------------------------
             * ALLOWED APPS
             * ----------------------------------------------------
             */
            item {

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {

                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Text(
                                text = "Allowed Apps",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            TextButton(
                                onClick = {
                                    viewModel.showAppPicker(context)
                                }
                            ) {

                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null
                                )

                                Spacer(
                                    modifier = Modifier.width(4.dp)
                                )

                                Text("Add")
                            }
                        }

                        Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        if (uiState.allowedApps.isEmpty()) {

                            Text(
                                text = "No apps added. These apps will remain accessible even when the daily limit is reached.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                        } else {

                            uiState.allowedApps.forEach { app ->

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {

                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyMedium
                                    )

                                    IconButton(
                                        onClick = {
                                            viewModel.removeAllowedApp(app)
                                        }
                                    ) {

                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            /*
             * ----------------------------------------------------
             * HABIT REMINDERS
             * ----------------------------------------------------
             */
            item {

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Column(modifier = Modifier.weight(1f)) {

                            Text(
                                text = "Habit Reminders",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "A daily reminder at 8 PM for any habits not done yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = uiState.habitRemindersEnabled,
                            onCheckedChange = { viewModel.setHabitRemindersEnabled(it) }
                        )
                    }
                }
            }

            /*
             * ----------------------------------------------------
             * BOTTOM SPACING
             * ----------------------------------------------------
             */
            item {

                Spacer(
                    modifier = Modifier.height(24.dp)
                )
            }
        }
    }

    /*
     * ------------------------------------------------------------
     * DAILY LIMIT DIALOG
     * ------------------------------------------------------------
     */
    if (showLimitDialog) {

        AlertDialog(

            onDismissRequest = {
                showLimitDialog = false
            },

            title = {
                Text("Set Daily Limit")
            },

            text = {

                Column {

                    val hours =
                        sliderValue.toInt() / 60

                    val minutes =
                        sliderValue.toInt() % 60

                    Text(
                        text = "${hours}h ${minutes}m",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(
                        modifier = Modifier.height(8.dp)
                    )

                    Slider(
                        value = sliderValue,

                        onValueChange = {
                            sliderValue = it
                        },

                        valueRange = 15f..480f,

                        steps = 30,

                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {

                        Text(
                            text = "15m",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Text(
                            text = "8h",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },

            confirmButton = {

                TextButton(
                    onClick = {

                        viewModel.setDailyLimit(
                            sliderValue.toInt()
                        )

                        showLimitDialog = false
                    }
                ) {

                    Text("Set")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showLimitDialog = false
                    }
                ) {

                    Text("Cancel")
                }
            }
        )
    }

    /*
     * ------------------------------------------------------------
     * APP PICKER DIALOG
     * ------------------------------------------------------------
     */
    if (uiState.isAppPickerOpen) {

        var searchQuery by remember { mutableStateOf("") }

        val allowedPackageNames = uiState.allowedApps.map { it.packageName }.toSet()

        val filteredApps = uiState.installableApps
            .filter { it.packageName !in allowedPackageNames }
            .filter { it.appName.contains(searchQuery, ignoreCase = true) }

        AlertDialog(
            onDismissRequest = { viewModel.dismissAppPicker() },
            title = {
                Text("Select an app to allow")
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search apps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    if (filteredApps.isEmpty()) {

                        Text(
                            text = "No apps found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                    } else {

                        LazyColumn(
                            modifier = Modifier.heightIn(max = 360.dp)
                        ) {

                            items(filteredApps, key = { it.packageName }) { app ->

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.addAllowedApp(app)
                                        }
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {

                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyMedium
                                    )

                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "Add"
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.dismissAppPicker() }
                ) {
                    Text("Done")
                }
            }
        )
    }
}

/*
 * ------------------------------------------------------------
 * PERMISSION ROW
 * ------------------------------------------------------------
 */
@Composable
fun PermissionRow(
    label: String,
    isGranted: Boolean,
    onManage: () -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium
        )

        if (isGranted) {

            // Tapping when already granted opens the same OS settings
            // screen, so the user has somewhere to go if they want to
            // revoke it -- not just a dead checkmark.
            IconButton(
                onClick = onManage
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Granted, tap to manage",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

        } else {

            TextButton(
                onClick = onManage
            ) {

                Text("Grant")
            }
        }
    }
}