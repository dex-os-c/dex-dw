package com.dex.dw.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dex.dw.DexApplication
import com.dex.dw.core.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? DexApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        DexWorkScheduler.schedulePeriodicSync(context)

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val container = app.container
                val advance = container.focusRepository.advanceExpiredPhase(allowAutoBreak = false)
                val active = container.focusRepository.getActiveSession()

                if (advance.transitionedEvent == "FOCUS_COMPLETED" || advance.transitionedEvent == "BREAK_COMPLETED") {
                    container.gamificationRepository.refreshAchievements()
                    if (container.preferencesRepository.snapshot().focusNotificationsEnabled) {
                        DexAlerts.postAlert(
                            context = context,
                            permissionInspector = container.permissionInspector,
                            notificationId = DexAlerts.FOCUS_ALERT_ID,
                            title = "Dex DW Focus",
                            message = "Your focus session finished while the device was off."
                        )
                    }
                } else if (active != null && (advance.remainingMillis > 0L || active.status == "PAUSED")) {
                    // Android 15-16 may block starting specialUse FGS from BOOT_COMPLETED;
                    // post a safe alert inviting the user to resume if FGS start is denied.
                    val started = runCatching {
                        context.startForegroundService(
                            Intent(context, FocusTimerService::class.java)
                                .setAction(FocusTimerService.ACTION_RECONCILE)
                        )
                    }.isSuccess
                    if (!started) {
                        DexAlerts.postAlert(
                            context = context,
                            permissionInspector = container.permissionInspector,
                            notificationId = DexAlerts.FOCUS_ALERT_ID,
                            title = "Focus session active",
                            message = "${active.profileName} has ${Formatters.formatCountdown(advance.remainingMillis)} remaining. Tap to open Dex DW."
                        )
                    }
                }
                container.challengeRepository.evaluateActiveChallenges()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
