package com.dex.dw.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.dex.dw.DexApplication
import com.dex.dw.MainActivity
import com.dex.dw.R
import com.dex.dw.core.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground countdown timer service using Android's native chronometer countdown
 * so the OS renders live remaining time with zero 1-second notification wakeups.
 */
class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var phaseJob: Job? = null
    private var isInForeground = false

    override fun onCreate() {
        super.onCreate()
        DexNotificationChannels.ensureCreated(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter foreground immediately when started so Android 12-16 never throws
        // ForegroundServiceDidNotStartInTimeException for any action.
        if (!isInForeground) {
            val entered = enterForeground(
                buildNotification(
                    title = "Focus session",
                    content = "Syncing timer...",
                    endWallMillis = null,
                    isPaused = false,
                    isBreak = false
                )
            )
            if (!entered) {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val container = (application as DexApplication).container
        when (intent?.action) {
            ACTION_PAUSE -> {
                phaseJob?.cancel()
                serviceScope.launch {
                    container.focusRepository.pauseActiveSession()
                    renderCurrentState()
                }
            }
            ACTION_RESUME -> {
                serviceScope.launch {
                    container.focusRepository.resumeActiveSession()
                    schedulePhaseWatcher()
                }
            }
            ACTION_STOP -> {
                phaseJob?.cancel()
                serviceScope.launch {
                    container.focusRepository.cancelActiveSession()
                    container.gamificationRepository.refreshAchievements()
                    stopForegroundAndSelf()
                }
            }
            ACTION_SKIP_BREAK -> {
                phaseJob?.cancel()
                serviceScope.launch {
                    container.focusRepository.finishBreakPhase()
                    container.gamificationRepository.refreshAchievements()
                    notifyFocusMessage("Break finished. Ready when you are.")
                    stopForegroundAndSelf()
                }
            }
            else -> {
                schedulePhaseWatcher()
            }
        }
        return START_STICKY
    }

    private fun enterForeground(notification: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isInForeground = true
            true
        }.getOrDefault(false)
    }

    private fun schedulePhaseWatcher() {
        phaseJob?.cancel()
        phaseJob = serviceScope.launch {
            val container = (application as DexApplication).container
            while (isActive) {
                val now = System.currentTimeMillis()
                val advance = container.focusRepository.advanceExpiredPhase(
                    allowAutoBreak = true,
                    nowMillis = now
                )
                when (advance.transitionedEvent) {
                    "FOCUS_TO_BREAK" -> {
                        container.gamificationRepository.refreshAchievements(now)
                        notifyFocusMessage("Focus complete. Break started.")
                    }
                    "FOCUS_COMPLETED" -> {
                        container.gamificationRepository.refreshAchievements(now)
                        notifyFocusMessage("Focus session completed.")
                        stopForegroundAndSelf()
                        break
                    }
                    "BREAK_COMPLETED" -> {
                        container.gamificationRepository.refreshAchievements(now)
                        notifyFocusMessage("Break finished.")
                        stopForegroundAndSelf()
                        break
                    }
                }

                val session = container.focusRepository.getActiveSession()
                if (session == null) {
                    stopForegroundAndSelf()
                    break
                }

                renderCurrentState()

                if (session.status == "PAUSED") {
                    break
                }
                val sleepMs = advance.remainingMillis.coerceIn(500L, 60 * 60 * 1_000L)
                delay(sleepMs)
            }
        }
    }

    private suspend fun renderCurrentState() {
        val container = (application as DexApplication).container
        val session = container.focusRepository.getActiveSession()
        val prefs = container.preferencesRepository.snapshot()
        if (session == null) {
            stopForegroundAndSelf()
            return
        }

        val notification = when (session.status) {
            "PAUSED" -> buildNotification(
                title = session.profileName,
                content = "Paused · ${Formatters.formatCountdown(prefs.activeFocusPausedRemainingMillis)} left",
                endWallMillis = null,
                isPaused = true,
                isBreak = false
            )
            "BREAK" -> buildNotification(
                title = "${session.profileName} · Break",
                content = "Break in progress",
                endWallMillis = prefs.activeFocusEndWallMillis.takeIf { it > System.currentTimeMillis() },
                isPaused = false,
                isBreak = true
            )
            else -> buildNotification(
                title = session.profileName,
                content = "Focus in progress",
                endWallMillis = prefs.activeFocusEndWallMillis.takeIf { it > System.currentTimeMillis() },
                isPaused = false,
                isBreak = false
            )
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        title: String,
        content: String,
        endWallMillis: Long?,
        isPaused: Boolean,
        isBreak: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, DexNotificationChannels.FOCUS_TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_dex)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)

        if (endWallMillis != null) {
            builder
                .setWhen(endWallMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false)
        }

        if (isBreak) {
            builder.addAction(0, "Finish break", serviceActionIntent(ACTION_SKIP_BREAK, 11))
        } else {
            val toggleAction = if (isPaused) {
                NotificationCompat.Action(0, "Resume", serviceActionIntent(ACTION_RESUME, 12))
            } else {
                NotificationCompat.Action(0, "Pause", serviceActionIntent(ACTION_PAUSE, 13))
            }
            builder.addAction(toggleAction)
            builder.addAction(0, "End", serviceActionIntent(ACTION_STOP, 14))
        }
        return builder.build()
    }

    private suspend fun notifyFocusMessage(message: String) {
        val container = (application as DexApplication).container
        val prefs = container.preferencesRepository.snapshot()
        if (!prefs.focusNotificationsEnabled) return
        DexAlerts.postAlert(
            context = this,
            permissionInspector = container.permissionInspector,
            notificationId = DexAlerts.FOCUS_ALERT_ID,
            title = "Dex DW Focus",
            message = message
        )
    }

    private fun stopForegroundAndSelf() {
        isInForeground = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun serviceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, FocusTimerService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        phaseJob?.cancel()
        serviceScope.cancel()
        isInForeground = false
    }

    companion object {
        const val NOTIFICATION_ID = 4101
        const val ACTION_START = "com.dex.dw.focus.START"
        const val ACTION_PAUSE = "com.dex.dw.focus.PAUSE"
        const val ACTION_RESUME = "com.dex.dw.focus.RESUME"
        const val ACTION_STOP = "com.dex.dw.focus.STOP"
        const val ACTION_SKIP_BREAK = "com.dex.dw.focus.SKIP_BREAK"
        const val ACTION_RECONCILE = "com.dex.dw.focus.RECONCILE"

        fun start(context: Context, action: String = ACTION_START) {
            val intent = Intent(context, FocusTimerService::class.java).setAction(action)
            runCatching {
                context.startForegroundService(intent)
            }
        }
    }
}
