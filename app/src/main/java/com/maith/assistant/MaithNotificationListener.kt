package com.maith.assistant

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentLinkedDeque

class MaithNotificationListener : NotificationListenerService() {

    companion object {
        private const val MAX_ITEMS = 10
        private val recentNotifications = ConcurrentLinkedDeque<String>()

        fun getRecentSummary(): String {
            return recentNotifications.joinToString("\n")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras ?: return
        val title = extras.getString("android.title") ?: return
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val pkg = sbn.packageName ?: ""
        val entry = "[$pkg] $title: $text".trim()

        recentNotifications.addFirst(entry)
        while (recentNotifications.size > MAX_ITEMS) {
            recentNotifications.removeLast()
        }
    }
}
