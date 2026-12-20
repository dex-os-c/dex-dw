package com.dex.dw

import android.content.Context
import com.dex.dw.data.local.DexDatabase
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.repository.BackupRepository
import com.dex.dw.data.repository.ChallengeRepository
import com.dex.dw.data.repository.FocusRepository
import com.dex.dw.data.repository.GamificationRepository
import com.dex.dw.data.repository.RulesRepository
import com.dex.dw.data.repository.UsageRepository
import com.dex.dw.data.system.EssentialPackages
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.data.system.UsageStatsReader

class DexAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: DexDatabase by lazy { DexDatabase.create(appContext) }
    val preferencesRepository: DexPreferencesRepository by lazy { DexPreferencesRepository(appContext) }
    val permissionInspector: PermissionInspector by lazy { PermissionInspector(appContext) }
    val essentialPackages: EssentialPackages by lazy { EssentialPackages(appContext) }
    val installedAppsProvider: InstalledAppsProvider by lazy { InstalledAppsProvider(appContext) }
    val usageStatsReader: UsageStatsReader by lazy {
        UsageStatsReader(appContext, permissionInspector, essentialPackages)
    }

    val usageRepository: UsageRepository by lazy {
        UsageRepository(
            usageDao = database.usageDao(),
            rulesDao = database.rulesDao(),
            gamificationDao = database.gamificationDao(),
            preferencesRepository = preferencesRepository,
            usageStatsReader = usageStatsReader,
            installedAppsProvider = installedAppsProvider,
            permissionInspector = permissionInspector
        )
    }

    val rulesRepository: RulesRepository by lazy {
        RulesRepository(
            rulesDao = database.rulesDao(),
            usageDao = database.usageDao(),
            focusDao = database.focusDao(),
            interventionDao = database.interventionDao(),
            gamificationDao = database.gamificationDao(),
            preferencesRepository = preferencesRepository,
            installedAppsProvider = installedAppsProvider
        )
    }

    val focusRepository: FocusRepository by lazy {
        FocusRepository(
            focusDao = database.focusDao(),
            gamificationDao = database.gamificationDao(),
            preferencesRepository = preferencesRepository
        )
    }

    val gamificationRepository: GamificationRepository by lazy {
        GamificationRepository(
            gamificationDao = database.gamificationDao(),
            usageDao = database.usageDao(),
            focusDao = database.focusDao(),
            interventionDao = database.interventionDao(),
            challengeDao = database.challengeDao()
        )
    }

    val challengeRepository: ChallengeRepository by lazy {
        ChallengeRepository(
            challengeDao = database.challengeDao(),
            usageDao = database.usageDao(),
            rulesDao = database.rulesDao(),
            gamificationDao = database.gamificationDao(),
            preferencesRepository = preferencesRepository,
            usageStatsReader = usageStatsReader,
            installedAppsProvider = installedAppsProvider,
            essentialPackages = essentialPackages
        )
    }

    val backupRepository: BackupRepository by lazy {
        BackupRepository(
            database = database,
            preferencesRepository = preferencesRepository,
            focusRepository = focusRepository,
            gamificationRepository = gamificationRepository
        )
    }
}
