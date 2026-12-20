package com.dex.dw.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dex.dw.DexApplication
import com.dex.dw.core.util.Formatters
import com.dex.dw.domain.challenges.ChallengeStatus
import java.util.concurrent.TimeUnit

class DailySyncAndEvaluateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DexApplication ?: return Result.failure()
        val container = app.container
        return runCatching {
            val activeBefore = container.database.challengeDao().getActive().associateBy { it.id }

            container.usageRepository.syncRecentDays(daysBack = 3)
            container.challengeRepository.evaluateActiveChallenges()
            container.gamificationRepository.refreshAchievements()

            val prefs = container.preferencesRepository.snapshot()
            if (prefs.goalAlertNotificationsEnabled) {
                val todayKey = Formatters.todayDateKey()
                val todayStats = container.database.usageDao().getDayStats(todayKey)
                if (todayStats != null) {
                    DexAlerts.maybePostDailyGoalAlert(
                        context = applicationContext,
                        preferencesRepository = container.preferencesRepository,
                        permissionInspector = container.permissionInspector,
                        dateKey = todayKey,
                        totalForegroundMillis = todayStats.totalForegroundMillis,
                        goalMinutes = prefs.dailyScreenTimeGoalMinutes
                    )
                }

                // Notify for any challenge that just transitioned out of ACTIVE
                if (activeBefore.isNotEmpty()) {
                    val allAfter = container.database.challengeDao().getAll()
                    for (after in allAfter) {
                        if (after.id in activeBefore && after.status != ChallengeStatus.ACTIVE.name) {
                            val message = when (after.status) {
                                ChallengeStatus.COMPLETED.name ->
                                    "Completed \"${after.title}\" (+${after.xpReward} XP)."
                                ChallengeStatus.FAILED.name ->
                                    after.failureReason ?: "\"${after.title}\" did not meet its rules."
                                else -> null
                            }
                            if (message != null) {
                                DexAlerts.postAlert(
                                    context = applicationContext,
                                    permissionInspector = container.permissionInspector,
                                    notificationId = DexAlerts.CHALLENGE_ALERT_ID,
                                    title = "Challenge update",
                                    message = message
                                )
                            }
                        }
                    }
                }
            }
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
