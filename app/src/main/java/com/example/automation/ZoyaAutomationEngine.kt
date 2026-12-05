package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.service.ZoyaAccessibilityService
import com.example.service.ZoyaFloatingService
import com.example.service.ZoyaNotificationListenerService
import com.example.service.ZoyaNotificationSummary
import java.net.URLEncoder
import java.util.Locale

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class AutomationOutcome(
    val success: Boolean,
    val message: String
)

class ZoyaAutomationEngine(private val context: Context) {

    fun getInstalledLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim()
                InstalledAppInfo(label = label.ifBlank { pkg }, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun openAppByNameOrPackage(query: String): AutomationOutcome {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return AutomationOutcome(false, "Please specify an app name to launch.")
        val apps = getInstalledLaunchableApps()
        val match = apps.firstOrNull { it.packageName.equals(q, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.lowercase(Locale.ROOT) == q }
            ?: apps.firstOrNull { it.label.lowercase(Locale.ROOT).contains(q) }
            ?: apps.firstOrNull { it.packageName.lowercase(Locale.ROOT).contains(q) }

        if (match == null) {
            return AutomationOutcome(false, "App '$query' is not installed on this device.")
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?: return AutomationOutcome(false, "${match.label} cannot be launched directly.")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            AutomationOutcome(true, "Launched ${match.label}.")
        } catch (e: Exception) {
            AutomationOutcome(false, e.localizedMessage ?: "Failed to launch ${match.label}.")
        }
    }

    fun openSystemSettings(query: String): AutomationOutcome {
        val lower = query.lowercase(Locale.ROOT)
        val action = when {
            "wifi" in lower || "wi-fi" in lower -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" in lower -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" in lower || "brightness" in lower -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" in lower || "volume" in lower -> Settings.ACTION_SOUND_SETTINGS
            "battery" in lower -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location" in lower || "gps" in lower -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "security" in lower -> Settings.ACTION_SECURITY_SETTINGS
            "tts" in lower || "voice" in lower -> "com.android.settings.TTS_SETTINGS"
            else -> Settings.ACTION_SETTINGS
        }
        return startExternalIntent(Intent(action), "Opened phone settings.")
    }

    fun controlMedia(command: String): AutomationOutcome {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AutomationOutcome(false, "Audio service unavailable.")
        val keyCode = when (command.uppercase(Locale.ROOT)) {
            "NEXT" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "PREVIOUS", "PREV" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "PAUSE" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "PLAY" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "STOP" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return try {
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            AutomationOutcome(true, "Dispatched media command: $command.")
        } catch (e: Exception) {
            AutomationOutcome(false, e.localizedMessage ?: "Media control failed.")
        }
    }

    fun setAlarm(hourMinute: String, label: String): AutomationOutcome {
        val parts = hourMinute.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Zoya AI Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        return startExternalIntent(intent, "Opened Clock to set alarm for %02d:%02d.".format(hour, minute))
    }

    fun addCalendarEvent(title: String, startMillis: Long, description: String): AutomationOutcome {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Zoya Reminder" })
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 3_600_000L)
        }
        return startExternalIntent(intent, "Opened Calendar event composer.")
    }

    fun startNavigation(destination: String): AutomationOutcome {
        val encoded = Uri.encode(destination.ifBlank { "Islamabad" })
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded"))
        return startExternalIntent(intent, "Launched navigation to $destination.")
    }

    fun openWebsite(urlOrQuery: String): AutomationOutcome {
        val trimmed = urlOrQuery.trim()
        val url = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            '.' in trimmed && ' ' !in trimmed -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        return startExternalIntent(intent, "Opened web link: $url")
    }

    fun triggerAccessibilityAction(actionKey: String): AutomationOutcome {
        val service = ZoyaAccessibilityService.instance
            ?: return AutomationOutcome(false, "Zoya Accessibility Service is not enabled in Android Settings.")
        val ok = when (actionKey.uppercase(Locale.ROOT)) {
            "HOME" -> service.triggerGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            "BACK" -> service.triggerGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            "RECENTS" -> service.triggerGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            "NOTIFICATIONS" -> service.triggerGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            "QUICK_SETTINGS" -> service.triggerGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            "SCREENSHOT" -> service.takeScreenshotAction()
            else -> false
        }
        return if (ok) {
            AutomationOutcome(true, "Performed global action: $actionKey.")
        } else {
            AutomationOutcome(false, "Global action $actionKey unsupported or failed.")
        }
    }

    fun readNotificationsIfPermitted(): Pair<Boolean, List<ZoyaNotificationSummary>> {
        val connected = isNotificationAccessGranted()
        return connected to ZoyaNotificationListenerService.recentNotifications.value
    }

    fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(context)

    fun isAccessibilityGranted(): Boolean {
        if (ZoyaAccessibilityService.isConnected.value) return true
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val expected = ComponentName(context, ZoyaAccessibilityService::class.java).flattenToString()
        return enabledServices.contains(expected, ignoreCase = true)
    }

    fun isNotificationAccessGranted(): Boolean {
        if (ZoyaNotificationListenerService.isConnected.value) return true
        val listeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val expected = ComponentName(context, ZoyaNotificationListenerService::class.java).flattenToString()
        return listeners.contains(expected, ignoreCase = true)
    }

    fun startFloatingBubble(): AutomationOutcome {
        if (!isOverlayGranted()) {
            return AutomationOutcome(false, "Overlay permission ('Display over other apps') is required first.")
        }
        return try {
            val intent = Intent(context, ZoyaFloatingService::class.java)
            ContextCompat.startForegroundService(context, intent)
            AutomationOutcome(true, "Zoya Floating Bubble activated.")
        } catch (e: Exception) {
            AutomationOutcome(false, e.localizedMessage ?: "Failed to start floating bubble.")
        }
    }

    fun stopFloatingBubble(): AutomationOutcome {
        context.stopService(Intent(context, ZoyaFloatingService::class.java))
        return AutomationOutcome(true, "Zoya Floating Bubble minimized/stopped.")
    }

    fun openOverlaySettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openNotificationAccessIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openAppPermissionSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun startExternalIntent(intent: Intent, successMessage: String): AutomationOutcome {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            AutomationOutcome(true, successMessage)
        } catch (e: Exception) {
            AutomationOutcome(false, "No compatible Android app found for this action (${e.localizedMessage}).")
        }
    }
}
