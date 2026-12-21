package com.dex.dw.service

import android.app.Notification
import android.service.notification.NotificationListenerService

/** Lets Mr. Dex read current notifications aloud when asked. Nothing is stored or uploaded. */
class DexNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    fun summary(): String {
        val pm = packageManager
        val lines = activeNotifications.orEmpty()
            .filter { !it.isOngoing && it.packageName != packageName }
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .filter { it.notification.visibility != Notification.VISIBILITY_SECRET }
            .sortedByDescending { it.postTime }
            .mapNotNull { item ->
                val extras = item.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE) ?: return@mapNotNull null
                val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                val app = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(item.packageName, 0))
                }.getOrDefault(item.packageName)
                "$app: $title. ${body.take(120)}"
            }
        return if (lines.isEmpty()) "No new notifications, boss."
        else "You have ${lines.size}. " + lines.take(5).joinToString("\n")
    }

    companion object {
        @Volatile
        var instance: DexNotificationListener? = null
            private set
    }
}
