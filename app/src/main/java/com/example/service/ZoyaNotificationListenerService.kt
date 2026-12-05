package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ZoyaNotificationSummary(
    val key: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long
)

class ZoyaNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshActive()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActive()
    }

    private fun refreshActive() {
        val list = try {
            activeNotifications.orEmpty()
                .filter { it.packageName != packageName }
                .take(12)
                .mapNotNull { sbn ->
                    val extras = sbn.notification.extras
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                    if (title.isBlank() && text.isBlank()) null
                    else ZoyaNotificationSummary(
                        key = sbn.key,
                        appName = sbn.packageName.substringAfterLast('.'),
                        title = title.ifBlank { "Notification" },
                        text = text,
                        postTime = sbn.postTime
                    )
                }
        } catch (_: Exception) {
            emptyList()
        }
        _recentNotifications.value = list
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<ZoyaNotificationSummary>>(emptyList())
        val recentNotifications: StateFlow<List<ZoyaNotificationSummary>> = _recentNotifications.asStateFlow()
    }
}
