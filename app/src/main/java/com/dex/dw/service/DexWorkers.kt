package com.dex.dw.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dex.dw.DexApplication
import java.util.concurrent.TimeUnit

class DailySyncAndEvaluateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DexApplication ?: return Result.failure()
        val container = app.container
        return runCatching {
            container.usageRepository.syncRecentDays(daysBack = 3)
            container.challengeRepository.evaluateActiveChallenges()
            container.gamificationRepository.refreshAchievements()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}

object DexWorkScheduler {
    private const val PERIODIC_SYNC_WORK = "dex_periodic_wellbeing_sync"

    fun schedulePeriodicSync(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailySyncAndEvaluateWorker>(
            2, TimeUnit.HOURS
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_SYNC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
