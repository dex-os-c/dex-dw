package com.dex.dw.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.dex.dw.MainActivity
import com.dex.dw.R
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.system.PermissionInspector

object DexAlerts {
    const val FOCUS_ALERT_ID = 4102
    const val GOAL_ALERT_ID = 4103
    const val CHALLENGE_ALERT_ID = 4104

    fun postAlert(
        context: Context,
        permissionInspector: PermissionInspector,
        notificationId: Int,
        title: String,
        message: String
    ) {
        if (!permissionInspector.hasNotificationPermission()) return
        DexNotificationChannels.ensureCreated(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val tapIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, DexNotificationChannels.ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_dex)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(notificationId, notification) }
    }

    suspend fun maybePostDailyGoalAlert(
        context: Context,
        preferencesRepository: DexPreferencesRepository,
        permissionInspector: PermissionInspector,
        dateKey: String,
        totalForegroundMillis: Long,
        goalMinutes: Int
    ) {
        val prefs = preferencesRepository.snapshot()
        if (!prefs.goalAlertNotificationsEnabled) return
        if (prefs.lastGoalAlertDateKey == dateKey) return
        val goalMillis = goalMinutes.toLong() * 60_000L
        if (goalMillis <= 0L || totalForegroundMillis < goalMillis) return

        preferencesRepository.setLastGoalAlertDateKey(dateKey)
        postAlert(
            context = context,
            permissionInspector = permissionInspector,
            notificationId = GOAL_ALERT_ID,
            title = "Daily screen-time goal reached",
            message = "You have used ${totalForegroundMillis / 60_000L}m today (goal: ${goalMinutes}m)."
        )
    }
}
