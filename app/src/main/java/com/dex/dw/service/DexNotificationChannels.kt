package com.dex.dw.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object DexNotificationChannels {
    const val FOCUS_TIMER_CHANNEL_ID = "dex_focus_timer"
    const val ALERTS_CHANNEL_ID = "dex_wellbeing_alerts"

    const val WAKE = "dex_wake_word"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val focusChannel = NotificationChannel(
            FOCUS_TIMER_CHANNEL_ID,
            "Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Displays live countdown for active focus and break sessions."
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            ALERTS_CHANNEL_ID,
            "Focus & Challenge Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies when a focus phase or challenge finishes."
        }

        manager.createNotificationChannel(focusChannel)
        manager.createNotificationChannel(
            NotificationChannel(WAKE, "Hey Dex wake word", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(alertsChannel)
    }
}
