package com.fly2x.metrics.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.fly2x.metrics.di.AppContainer
import com.fly2x.metrics.ui.dashboard.DashboardViewModel
import com.fly2x.metrics.ui.settings.SettingsViewModel
import com.fly2x.metrics.ui.workout.WorkoutViewModel

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
            DashboardViewModel(container) as T

        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(container) as T

        modelClass.isAssignableFrom(WorkoutViewModel::class.java) ->
            WorkoutViewModel(container) as T

        else -> throw IllegalArgumentException("未知的 ViewModel: ${modelClass.name}")
    }
}
