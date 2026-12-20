package com.dex.dw.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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

class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        DexNotificationChannels.ensureCreated(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as DexApplication
        val container = app.container

        when (intent?.action) {
            ACTION_PAUSE -> {
                serviceScope.launch {
                    container.focusRepository.pauseActiveSession()
                    updateOrStopNotification()
                }
            }
            ACTION_RESUME -> {
                serviceScope.launch {
                    container.focusRepository.resumeActiveSession()
                    startForegroundLoop()
                }
            }
            ACTION_STOP -> {
                serviceScope.launch {
                    container.focusRepository.cancelActiveSession()
                    tickerJob?.cancel()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_SKIP_BREAK -> {
                serviceScope.launch {
                    container.focusRepository.finishBreakPhase()
                    tickerJob?.cancel()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            else -> {
                val started = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            NOTIFICATION_ID,
                            buildNotification("Focus Session", "Preparing...", isPaused = false, isBreak = false),
                            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        )
                    } else {
                        startForeground(
                            NOTIFICATION_ID,
                            buildNotification("Focus Session", "Preparing...", isPaused = false, isBreak = false)
                        )
                    }
                }.isSuccess
                if (!started) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundLoop()
            }
        }
        return START_STICKY
    }

    private fun startForegroundLoop() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            val container = (application as DexApplication).container
            while (isActive) {
                val now = System.currentTimeMillis()
                val remaining = container.focusRepository.reconcileAfterRestart(now)
                val session = container.focusRepository.getActiveSession()

                if (session == null) {
                    // Check if a focus phase just completed -> refresh achievements & notify
                    container.gamificationRepository.refreshAchievements(now)
                    notifyPhaseComplete("Focus session updated")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                when (session.status) {
                    "PAUSED" -> {
                        val text = "Paused • ${Formatters.formatCountdown(remaining)} remaining"
                        postNotification(session.profileName, text, isPaused = true, isBreak = false)
                        break
                    }
                    "BREAK" -> {
                        val text = "Break • ${Formatters.formatCountdown(remaining)}"
                        postNotification(session.profileName, text, isPaused = false, isBreak = true)
                    }
                    "RUNNING" -> {
                        val text = "Focus • ${Formatters.formatCountdown(remaining)}"
                        postNotification(session.profileName, text, isPaused = false, isBreak = false)
                    }
                    else -> {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                }
                delay(1_000L)
            }
        }
    }

    private suspend fun updateOrStopNotification() {
        val container = (application as DexApplication).container
        val session = container.focusRepository.getActiveSession()
        val prefs = container.preferencesRepository.snapshot()
        if (session == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val text = "Paused • ${Formatters.formatCountdown(prefs.activeFocusPausedRemainingMillis)} remaining"
        postNotification(session.profileName, text, isPaused = true, isBreak = false)
    }

    private fun postNotification(title: String, content: String, isPaused: Boolean, isBreak: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(title, content, isPaused, isBreak))
    }

    private fun buildNotification(
        title: String,
        content: String,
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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)

        if (isBreak) {
            val skipIntent = serviceActionIntent(ACTION_SKIP_BREAK, 11)
            builder.addAction(0, "Finish Break", skipIntent)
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

    private suspend fun notifyPhaseComplete(message: String) {
        val container = (application as DexApplication).container
        val prefs = container.preferencesRepository.snapshot()
        if (!prefs.focusNotificationsEnabled) return
        if (!container.permissionInspector.hasNotificationPermission()) return

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notification = NotificationCompat.Builder(this, DexNotificationChannels.ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Dex DW Focus")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        nm.notify(ALERT_NOTIFICATION_ID, notification)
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
        tickerJob?.cancel()
        serviceScope.cancel()
    }

    companion object {
        const val NOTIFICATION_ID = 4101
        const val ALERT_NOTIFICATION_ID = 4102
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
