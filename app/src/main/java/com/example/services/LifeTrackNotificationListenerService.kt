package com.example.services

import android.app.Notification
import android.os.Build
import android.os.Bundle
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

    private val knownAppNames = mapOf(
        "com.facebook.orca" to "Messenger",
        "com.facebook.mlite" to "Messenger Lite",
        "com.facebook.katana" to "Facebook",
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.instagram.android" to "Instagram",
        "org.telegram.messenger" to "Telegram",
        "com.viber.voip" to "Viber",
        "com.google.android.gm" to "Gmail",
        "com.google.android.apps.messaging" to "Messages",
        "com.samsung.android.messaging" to "Messages",
        "com.discord" to "Discord",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.snapchat.android" to "Snapchat",
        "jp.naver.line.android" to "LINE"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extras = notification.extras ?: return
        val (resolvedTitle, resolvedText) = extractTitleAndText(extras)

        // Skip empty group summary containers that contain no message preview text
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isGroupSummary && resolvedText.isBlank()) return
        if (resolvedTitle.isBlank() && resolvedText.isBlank()) return

        // Privacy filter: never store OTPs, passwords, or authentication codes
        val combinedLower = "$resolvedTitle $resolvedText".lowercase()
        if (sensitiveKeywords.any { combinedLower.contains(it) }) return

        scope.launch {
            val prefs = PreferencesManager(applicationContext)
            val settings = prefs.settingsFlow.first()
            if (pkg in settings.excludedNotificationPackages) return@launch

            val uid = Firebase.auth.currentUser?.uid ?: settings.activeUserId
            if (uid.isBlank()) return@launch

            val appName = resolveAppName(pkg, extras)
            val finalTitle = resolvedTitle.take(120).ifBlank { appName }
            val finalContent = resolvedText.take(600)

            val db = LifeTrackDatabase.getInstance(applicationContext)
            val nowMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
            val dupCount = db.notificationDao().countRecentDuplicate(
                userId = uid,
                packageName = pkg,
                title = finalTitle,
                content = finalContent,
                sinceMs = nowMs - 8_000L
            )
            if (dupCount > 0) return@launch

            val deviceId = prefs.getOrCreateDeviceId()
            val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            db.notificationDao().insertNotification(
                LocalNotificationEntity(
                    id = notifId,
                    userId = uid,
                    deviceId = deviceId,
                    appName = appName.take(80),
                    packageName = pkg,
                    title = finalTitle,
                    content = finalContent,
                    receivedAtMs = nowMs,
                    viewed = false,
                    syncStatus = "LOCAL_ONLY"
                )
            )
            val timelineSummary = if (finalContent.isNotBlank()) {
                "$appName • $finalTitle: ${finalContent.take(140)}"
            } else {
                "$appName • $finalTitle"
            }
            db.activityLogDao().insertLog(
                LocalActivityLogEntity(
                    id = "act_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    userId = uid,
                    deviceId = deviceId,
                    category = "NOTIFICATION",
                    title = "$appName Notification",
                    description = timelineSummary,
                    timestampMs = nowMs,
                    syncStatus = "LOCAL_ONLY"
                )
            )
        }
    }

    private fun extractTitleAndText(extras: Bundle): Pair<String, String> {
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val baseTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()

        val title = convTitle.ifBlank { bigTitle }.ifBlank { baseTitle }

        // 1. MessagingStyle (Messenger, WhatsApp, Messages, Telegram)
        val messagingLines = extractMessagingStyleLines(extras)
        // 2. BigTextStyle
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        // 3. InboxStyle lines
        val inboxLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { line -> line.isNotEmpty() } }
            .orEmpty()
        // 4. Standard text / subtext
        val baseText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val content = when {
            messagingLines.isNotEmpty() -> messagingLines.takeLast(3).joinToString("\n")
            bigText.isNotBlank() -> bigText
            inboxLines.isNotEmpty() -> inboxLines.takeLast(4).joinToString("\n")
            baseText.isNotBlank() -> baseText
            else -> subText
        }
        return title to content
    }

    @Suppress("DEPRECATION")
    private fun extractMessagingStyleLines(extras: Bundle): List<String> {
        val parcelables = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        } ?: return emptyList()

        return parcelables.mapNotNull { item ->
            val bundle = item as? Bundle ?: return@mapNotNull null
            val msgText = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (msgText.isBlank()) return@mapNotNull null
            val senderName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val person = bundle.getParcelable<android.app.Person>("sender_person")
                person?.name?.toString()?.trim()
            } else {
                null
            } ?: bundle.getCharSequence("sender")?.toString()?.trim()

            if (!senderName.isNullOrBlank()) "$senderName: $msgText" else msgText
        }
    }

    private fun resolveAppName(pkg: String, extras: Bundle): String {
        knownAppNames[pkg]?.let { return it }
        val substitute = extras.getCharSequence("android.substName")?.toString()?.trim()
        if (!substitute.isNullOrBlank()) return substitute
        return try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
