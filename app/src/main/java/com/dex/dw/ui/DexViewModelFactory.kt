package com.dex.dw.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.dex.dw.DexAppContainer
import com.dex.dw.ui.apps.AppsViewModel
import com.dex.dw.ui.challenges.ChallengesViewModel
import com.dex.dw.ui.focus.FocusViewModel
import com.dex.dw.ui.home.HomeViewModel
import com.dex.dw.ui.insights.InsightsViewModel
import com.dex.dw.ui.settings.SettingsViewModel

class DexViewModelFactory(private val container: DexAppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                usageRepository = container.usageRepository,
                focusRepository = container.focusRepository,
                gamificationRepository = container.gamificationRepository,
                rulesRepository = container.rulesRepository,
                installedAppsProvider = container.installedAppsProvider,
                permissionInspector = container.permissionInspector,
                preferencesRepository = container.preferencesRepository
            ) as T

            modelClass.isAssignableFrom(AppsViewModel::class.java) -> AppsViewModel(
                usageRepository = container.usageRepository,
                rulesRepository = container.rulesRepository,
                installedAppsProvider = container.installedAppsProvider,
                permissionInspector = container.permissionInspector,
                preferencesRepository = container.preferencesRepository
            ) as T

            modelClass.isAssignableFrom(FocusViewModel::class.java) -> FocusViewModel(
                focusRepository = container.focusRepository,
                gamificationRepository = container.gamificationRepository,
                preferencesRepository = container.preferencesRepository
            ) as T

            modelClass.isAssignableFrom(ChallengesViewModel::class.java) -> ChallengesViewModel(
                challengeRepository = container.challengeRepository,
                gamificationRepository = container.gamificationRepository,
                permissionInspector = container.permissionInspector
            ) as T

            modelClass.isAssignableFrom(InsightsViewModel::class.java) -> InsightsViewModel(
                usageRepository = container.usageRepository,
                database = container.database,
                installedAppsProvider = container.installedAppsProvider,
                permissionInspector = container.permissionInspector
            ) as T

            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                preferencesRepository = container.preferencesRepository,
                permissionInspector = container.permissionInspector,
                backupRepository = container.backupRepository
            ) as T

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
