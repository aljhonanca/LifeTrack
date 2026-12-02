package com.example.services

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.LifeTrackDatabase
import com.example.data.local.LocalActivityLogEntity
import com.example.data.local.LocalNotificationEntity
import com.example.data.local.PreferencesManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

class LifeTrackNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val sensitiveKeywords = listOf(
        "otp", "verification code", "one-time", "passcode", "password",
        "2fa", "two-factor", "security code", "pin is", "auth code", "cvv"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        // Privacy filter: never store OTPs, passwords, or authentication codes
        val combinedLower = "$title $text".lowercase()
        if (sensitiveKeywords.any { combinedLower.contains(it) }) return

        scope.launch {
            val prefs = PreferencesManager(applicationContext)
            val settings = prefs.settingsFlow.first()
            if (pkg in settings.excludedNotificationPackages) return@launch

            val uid = Firebase.auth.currentUser?.uid ?: settings.activeUserId
            if (uid.isBlank()) return@launch

            val appName = try {
                val ai = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                pkg.substringAfterLast('.')
            }

            val deviceId = prefs.getOrCreateDeviceId()
            val db = LifeTrackDatabase.getInstance(applicationContext)
            val nowMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
            val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            db.notificationDao().insertNotification(
                LocalNotificationEntity(
                    id = notifId,
                    userId = uid,
                    deviceId = deviceId,
                    appName = appName.take(80),
                    packageName = pkg,
                    title = title.take(120).ifBlank { appName },
                    content = text.take(240),
                    receivedAtMs = nowMs,
                    viewed = false,
                    syncStatus = "LOCAL_ONLY"
                )
            )
            db.activityLogDao().insertLog(
                LocalActivityLogEntity(
                    id = "act_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    userId = uid,
                    deviceId = deviceId,
                    category = "NOTIFICATION",
                    title = "Notification Received",
                    description = "$appName: ${title.take(60)}",
                    timestampMs = nowMs,
                    syncStatus = "LOCAL_ONLY"
                )
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
