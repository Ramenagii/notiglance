package io.github.ramenagii.notiglance.domain.engine

import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import java.security.MessageDigest

/**
 * Pure Kotlin normalization, deduplication helpers, and group-summary reconciliation.
 */
object NotificationNormalizer {

    private const val MAX_TITLE_LEN = 120
    private const val MAX_PREVIEW_LEN = 220

    fun isNoise(input: RawNotificationInput, filterOngoingNoise: Boolean): Boolean {
        if (!filterOngoingNoise) return false
        return input.isOngoing || input.isProgress || input.isMedia ||
            input.androidCategory == "transport" ||
            input.androidCategory == "service" ||
            input.androidCategory == "progress"
    }

    fun isBlankContent(input: RawNotificationInput): Boolean {
        return input.title.isNullOrBlank() &&
            input.text.isNullOrBlank() &&
            input.senderName.isNullOrBlank()
    }

    fun normalizeTitle(input: RawNotificationInput): String {
        val raw = input.conversationTitle?.takeIf { it.isNotBlank() }
            ?: input.title?.takeIf { it.isNotBlank() }
            ?: input.senderName?.takeIf { it.isNotBlank() }
            ?: input.appLabel
        return cleanWhitespace(raw).take(MAX_TITLE_LEN)
    }

    fun normalizePreview(input: RawNotificationInput): String {
        val raw = input.text?.takeIf { it.isNotBlank() }
            ?: input.subText?.takeIf { it.isNotBlank() }
            ?: input.title?.takeIf { it.isNotBlank() }
            ?: ""
        return cleanWhitespace(raw).take(MAX_PREVIEW_LEN)
    }

    /**
     * Alerts with the same key share one row. A bare title only names a conversation for chats:
     * two "Money Received" alerts are separate payments and must not overwrite each other.
     */
    fun computeConversationKey(input: RawNotificationInput, category: CategoryId): String {
        val anchor = cleanWhitespace(
            input.conversationTitle?.takeIf { it.isNotBlank() }
                ?: input.senderName?.takeIf { it.isNotBlank() }
                ?: input.title?.takeIf { it.isNotBlank() && category == CategoryId.PEOPLE }
                ?: input.notificationKey
        ).lowercase()
        return "${input.packageName}:$anchor"
    }

    fun computeContentHash(title: String, preview: String, senderName: String?): String {
        val payload = "${title.trim()}|${preview.trim()}|${senderName?.trim().orEmpty()}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    /**
     * Excludes Android group summary notifications whenever at least one non-summary
     * child notification exists for the same (packageName, groupKey).
     * Prevents double-counting (e.g., 1 summary + 4 children must count as 4, not 5).
     */
    fun filterRedundantGroupSummaries(items: List<NotificationItem>): List<NotificationItem> {
        val groupsWithChildren = items
            .asSequence()
            .filter { !it.isGroupSummary && !it.groupKey.isNullOrBlank() }
            .map { it.packageName to it.groupKey }
            .toSet()

        return items.filter { item ->
            if (!item.isGroupSummary) {
                true
            } else {
                val key = item.packageName to item.groupKey
                key !in groupsWithChildren
            }
        }
    }

    private fun cleanWhitespace(value: String): String {
        return value.replace(Regex("\\s+"), " ").trim()
    }
}
