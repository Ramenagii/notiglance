package io.github.ramenagii.notiglance.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.ramenagii.notiglance.domain.model.AppRule
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.NotificationItem

@Entity(
    tableName = "notification_records",
    indices = [
        Index(value = ["category", "last_event_sequence"]),
        Index(value = ["is_active_in_shade"]),
        Index(value = ["last_updated_at_ms"]),
        Index(value = ["package_name", "group_key"])
    ]
)
data class NotificationRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "notification_key")
    val notificationKey: String,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "app_label")
    val appLabel: String,
    @ColumnInfo(name = "conversation_key")
    val conversationKey: String,
    @ColumnInfo(name = "group_key")
    val groupKey: String?,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "text_preview")
    val textPreview: String,
    @ColumnInfo(name = "sender_name")
    val senderName: String?,
    @ColumnInfo(name = "content_hash")
    val contentHash: String,
    @ColumnInfo(name = "first_seen_at_ms")
    val firstSeenAtMs: Long,
    @ColumnInfo(name = "last_updated_at_ms")
    val lastUpdatedAtMs: Long,
    @ColumnInfo(name = "last_event_sequence")
    val lastEventSequence: Long,
    @ColumnInfo(name = "is_active_in_shade")
    val isActiveInShade: Boolean,
    @ColumnInfo(name = "is_group_summary")
    val isGroupSummary: Boolean,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean,
    @ColumnInfo(name = "is_dismissed_from_overview")
    val isDismissedFromOverview: Boolean,
    @ColumnInfo(name = "update_count")
    val updateCount: Int,
    @ColumnInfo(name = "message_count")
    val messageCount: Int,
    @ColumnInfo(name = "seen_sequence", defaultValue = "0")
    val seenSequence: Long = 0L
) {
    fun toDomain(): NotificationItem = NotificationItem(
        notificationKey = notificationKey,
        packageName = packageName,
        appLabel = appLabel,
        conversationKey = conversationKey,
        groupKey = groupKey,
        category = CategoryId.fromNameOrDefault(category),
        title = title,
        textPreview = textPreview,
        senderName = senderName,
        contentHash = contentHash,
        firstSeenAtMs = firstSeenAtMs,
        lastUpdatedAtMs = lastUpdatedAtMs,
        lastEventSequence = lastEventSequence,
        isActiveInShade = isActiveInShade,
        isGroupSummary = isGroupSummary,
        isPinned = isPinned,
        isDismissedFromOverview = isDismissedFromOverview,
        updateCount = updateCount,
        messageCount = messageCount,
        seenSequence = seenSequence
    )
}

/**
 * Remembers an alert the user deleted while Android still shows it, so reconnecting the
 * listener does not save it again. Never holds the message itself. Rows for alerts that have
 * left the shade are removed the next time the listener connects.
 */
@Entity(tableName = "deleted_alerts")
data class DeletedAlertEntity(
    @PrimaryKey
    @ColumnInfo(name = "notification_key")
    val notificationKey: String,
    @ColumnInfo(name = "content_hash")
    val contentHash: String,
    @ColumnInfo(name = "conversation_key")
    val conversationKey: String,
    @ColumnInfo(name = "last_updated_at_ms")
    val lastUpdatedAtMs: Long,
    @ColumnInfo(name = "is_active_in_shade")
    val isActiveInShade: Boolean
)

@Entity(tableName = "ack_state")
data class AckStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "scope_key")
    val scopeKey: String,
    @ColumnInfo(name = "ack_sequence")
    val ackSequence: Long,
    @ColumnInfo(name = "ack_wall_time_ms")
    val ackWallTimeMs: Long
) {
    companion object {
        const val GLOBAL_SCOPE = "GLOBAL"
        fun categoryScope(category: CategoryId): String = "CAT_${category.name}"
    }
}

@Entity(tableName = "app_rules")
data class AppRuleEntity(
    @PrimaryKey
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "override_category")
    val overrideCategory: String?,
    @ColumnInfo(name = "is_hidden")
    val isHidden: Boolean
) {
    fun toDomain(): AppRule = AppRule(
        packageName = packageName,
        overrideCategory = overrideCategory?.let { CategoryId.fromNameOrDefault(it) },
        isHidden = isHidden
    )
}

@Entity(tableName = "sequence_counter")
data class SequenceCounterEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = 1,
    @ColumnInfo(name = "current_value")
    val currentValue: Long
)
