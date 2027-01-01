package io.github.ramenagii.notiglance.service

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput

/**
 * Defensively extracts normalized metadata from Android StatusBarNotification objects.
 * Never logs raw notification titles, bodies, or sender names (PRIV-003).
 */
object StatusBarNotificationExtractor {

    private val systemRedactedString: String? by lazy {
        try {
            val resId = Resources.getSystem().getIdentifier(
                "redacted_notification_message",
                "string",
                "android"
            )
            if (resId != 0) Resources.getSystem().getString(resId) else null
        } catch (_: Exception) {
            null
        }
    }

    fun extract(
        context: Context,
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap?
    ): RawNotificationInput {
        val notification = sbn.notification
        val extras = notification.extras

        val ranking = NotificationListenerService.Ranking()
        val hasRanking = rankingMap?.getRanking(sbn.key, ranking) == true
        val channel = if (hasRanking) ranking.channel else null

        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0

        val progressMax = extras?.getInt(Notification.EXTRA_PROGRESS_MAX, 0) ?: 0
        val progressIndeterminate = extras?.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) ?: false
        val isProgress = progressMax > 0 || progressIndeterminate

        val isMedia = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
            notification.category == Notification.CATEGORY_TRANSPORT

        val appLabel = resolveAppLabel(context, sbn.packageName)

        // Extract MessagingStyle first when available for accurate sender + latest message
        val messagingStyle = try {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        } catch (_: Exception) {
            null
        }

        // Replying from the shade reposts the chat with your own message last. That is not news.
        val me = messagingStyle?.user
        val latestMsg = messagingStyle?.messages?.lastOrNull { message ->
            val person = message.person
            person != null && if (person.key != null && me?.key != null) person.key != me.key else person.name != me?.name
        } ?: messagingStyle?.messages?.lastOrNull()
        val senderName = latestMsg?.person?.name?.toString()?.takeIf { it.isNotBlank() }
        val conversationTitle = messagingStyle?.conversationTitle?.toString()?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.takeIf { it.isNotBlank() }

        val rawTitle = conversationTitle
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }

        val rawText = latestMsg?.text?.toString()?.takeIf { it.isNotBlank() }
            ?: extractInboxLine(extras)
            ?: extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }

        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.isNotBlank() }
        val messageCount = messagingStyle?.messages?.size?.coerceAtLeast(1) ?: 1

        val isRedactedSensitive = detectRedactedSensitive(rawText)

        return RawNotificationInput(
            notificationKey = sbn.key,
            packageName = sbn.packageName,
            appLabel = appLabel,
            postTimeMs = sbn.postTime,
            channelId = notification.channelId ?: channel?.id,
            channelName = channel?.name?.toString(),
            androidCategory = notification.category,
            groupKey = sbn.groupKey,
            isGroupSummary = isGroupSummary,
            isOngoing = isOngoing,
            isProgress = isProgress,
            isMedia = isMedia,
            isRedactedSensitive = isRedactedSensitive,
            title = rawTitle,
            text = rawText,
            subText = subText,
            senderName = senderName,
            conversationTitle = conversationTitle,
            messageCountInStyle = messageCount
        )
    }

    private fun extractInboxLine(extras: android.os.Bundle?): String? {
        val lines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) ?: return null
        return lines.lastOrNull()?.toString()?.takeIf { it.isNotBlank() }
    }

    private fun detectRedactedSensitive(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val sysStr = systemRedactedString
        if (!sysStr.isNullOrBlank() && text.equals(sysStr, ignoreCase = true)) {
            return true
        }
        return text.equals("Sensitive notification content hidden", ignoreCase = true)
    }

    private val knownPackageLabels = mapOf(
        "com.facebook.lite" to "Facebook Lite",
        "com.facebook.orca" to "Messenger",
        "com.facebook.mlite" to "Messenger Lite",
        "com.facebook.katana" to "Facebook",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.zhiliaoapp.musically.go" to "TikTok Lite",
        "com.instagram.android" to "Instagram",
        "com.whatsapp" to "WhatsApp",
        "com.viber.voip" to "Viber",
        "org.telegram.messenger" to "Telegram",
        "com.globe.gcash.android" to "GCash",
        "com.paymaya" to "Maya",
        "com.shopee.ph" to "Shopee",
        "com.lazada.android" to "Lazada",
        "com.grabtaxi.passenger" to "Grab",
        "com.global.foodpanda.android" to "foodpanda",
        "com.google.android.gm" to "Gmail",
        "com.android.systemui" to "System UI"
    )

    private fun resolveAppLabel(context: Context, packageName: String): String {
        val resolved = try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: Exception) {
            null
        }
        if (resolved != null) return resolved
        knownPackageLabels[packageName]?.let { return it }
        val tail = packageName.substringAfterLast('.')
        return tail.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
