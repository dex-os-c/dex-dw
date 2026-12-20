package com.dex.dw

import android.app.Application
import com.dex.dw.service.DexNotificationChannels
import com.dex.dw.service.DexWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DexApplication : Application() {

    lateinit var container: DexAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = DexAppContainer(this)
        DexNotificationChannels.ensureCreated(this)
        DexWorkScheduler.schedulePeriodicSync(this)

        appScope.launch {
            container.focusRepository.ensureBuiltInProfiles()
            container.gamificationRepository.ensureAchievementsSeeded()
            container.focusRepository.reconcileAfterRestart()
        }
    }
}
