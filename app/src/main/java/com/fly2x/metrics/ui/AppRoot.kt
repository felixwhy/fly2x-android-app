package com.fly2x.metrics.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fly2x.metrics.di.AppContainer
import com.fly2x.metrics.ui.components.GradientBackground
import com.fly2x.metrics.ui.dashboard.DashboardScreen
import com.fly2x.metrics.ui.dashboard.DashboardViewModel
import com.fly2x.metrics.ui.settings.SettingsScreen
import com.fly2x.metrics.ui.settings.SettingsViewModel
import com.fly2x.metrics.ui.workout.WorkoutScreen
import com.fly2x.metrics.ui.workout.WorkoutViewModel

private val WorkoutIcon: ImageVector = ImageVector.Builder(
    name = "Workout",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(2f, 7f)
        horizontalLineTo(5f)
        verticalLineTo(17f)
        horizontalLineTo(2f)
        close()
        moveTo(19f, 7f)
        horizontalLineTo(22f)
        verticalLineTo(17f)
        horizontalLineTo(19f)
        close()
        moveTo(5f, 11f)
        horizontalLineTo(19f)
        verticalLineTo(13f)
        horizontalLineTo(5f)
        close()
    }
}.build()

enum class AppDestination(val label: String, val icon: ImageVector, val showInNavBar: Boolean = true) {
    Dashboard("仪表盘", Icons.Filled.Home),
    Workout("锻炼", WorkoutIcon),
    Settings("设置", Icons.Filled.Settings, showInNavBar = false),
}

@Composable
fun AppRoot(
    container: AppContainer,
) {
    val factory = remember(container) { AppViewModelFactory(container) }
    val dashboardViewModel: DashboardViewModel = viewModel(factory = factory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
    val workoutViewModel: WorkoutViewModel = viewModel(factory = factory)

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val workoutState by workoutViewModel.uiState.collectAsStateWithLifecycle()

    var destination by rememberSaveable { mutableStateOf(AppDestination.Dashboard) }

    GradientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            // 渐变背景铺到状态栏后面，顶部内边距由页面自己用 statusBarsPadding 处理
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 0.dp,
                ) {
                    AppDestination.entries.filter { it.showInNavBar }.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (destination) {
                    AppDestination.Dashboard -> DashboardScreen(
                        state = dashboardState,
                        onSync = dashboardViewModel::syncNow,
                        onRefresh = dashboardViewModel::refresh,
                        onOpenSettings = { destination = AppDestination.Settings },
                        onPreviousDay = dashboardViewModel::previousPreviewDay,
                        onNextDay = dashboardViewModel::nextPreviewDay,
                        onOpenManual = dashboardViewModel::openManualSheet,
                        onDismissGate = dashboardViewModel::dismissGateDialog,
                        onCloseManual = dashboardViewModel::closeManualSheet,
                        onSaveManual = dashboardViewModel::saveManualEntry,
                        onClearMessage = dashboardViewModel::clearMessage,
                        onResumed = dashboardViewModel::onResumed,
                    )

                    AppDestination.Workout -> WorkoutScreen(
                        state = workoutState,
                        onCountChange = workoutViewModel::setWorkoutCount,
                        onPreviousDay = workoutViewModel::previousDay,
                        onNextDay = workoutViewModel::nextDay,
                        onRefresh = workoutViewModel::refreshFromServer,
                        onDismissMessage = workoutViewModel::clearMessage,
                    )

                    AppDestination.Settings -> SettingsScreen(
                        state = settingsState,
                        onBaseUrlChange = settingsViewModel::setBaseUrl,
                        onTokenChange = settingsViewModel::setToken,
                        onToggleShowToken = settingsViewModel::toggleShowToken,
                        onToggleAutoCheck = settingsViewModel::setAutoCheckEnabled,
                        onUpdateMapping = settingsViewModel::updateMapping,
                        onAddMapping = settingsViewModel::addMapping,
                        onRemoveMapping = settingsViewModel::removeMapping,
                        onRestoreDefaults = settingsViewModel::restoreDefaultMappings,
                        onWorkoutKeyChange = { kind, value ->
                            settingsViewModel.setWorkoutMetricKey(kind, value)
                        },
                        onSave = settingsViewModel::save,
                        onTestConnection = settingsViewModel::testConnection,
                        onCheckNow = settingsViewModel::checkNow,
                        onRefreshPermissions = settingsViewModel::refreshPermissions,
                        onDismissMessage = settingsViewModel::clearMessage,
                    )
                }
            }
        }
    }
}
