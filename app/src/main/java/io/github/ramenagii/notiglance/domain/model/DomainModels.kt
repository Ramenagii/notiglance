package io.github.ramenagii.notiglance.domain.model

enum class CategoryId(val orderIndex: Int, val displayName: String) {
    PEOPLE(0, "People"),
    WORK(1, "Work"),
    MONEY(2, "Money"),
    DELIVERIES(3, "Deliveries"),
    UPDATES(4, "Updates"),
    OTHERS(5, "Others");

    companion object {
        val FIXED_ORDER: List<CategoryId> = entries.sortedBy { it.orderIndex }

        fun fromNameOrDefault(name: String?): CategoryId {
            if (name.isNullOrBlank()) return OTHERS
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OTHERS
        }
    }
}

enum class DensityMode {
    LOW,
    MEDIUM,
    HIGH
}

enum class WidgetSizeClass(
    val maxCategories: Int,
    val totalLineBudget: Int,
    val maxLinesLow: Int,
    val maxLinesMedium: Int
) {
    COMPACT(maxCategories = 3, totalLineBudget = 6, maxLinesLow = 1, maxLinesMedium = 1),
    STANDARD(maxCategories = 5, totalLineBudget = 10, maxLinesLow = 2, maxLinesMedium = 1),
    EXPANDED(maxCategories = 6, totalLineBudget = 14, maxLinesLow = 3, maxLinesMedium = 2)
}

enum class ListenerStatus {
    PERMISSION_MISSING,
    CONNECTED,
    DISCONNECTED
}

data class RawNotificationInput(
    val notificationKey: String,
    val packageName: String,
    val appLabel: String,
    val postTimeMs: Long,
    val channelId: String? = null,
    val channelName: String? = null,
    val androidCategory: String? = null,
    val groupKey: String? = null,
    val isGroupSummary: Boolean = false,
    val isOngoing: Boolean = false,
    val isProgress: Boolean = false,
    val isMedia: Boolean = false,
    val isRedactedSensitive: Boolean = false,
    val title: String? = null,
    val text: String? = null,
    val subText: String? = null,
    val senderName: String? = null,
    val conversationTitle: String? = null,
    val messageCountInStyle: Int = 1
)

data class NotificationItem(
    val notificationKey: String,
    val packageName: String,
    val appLabel: String,
    val conversationKey: String,
    val groupKey: String?,
    val category: CategoryId,
    val title: String,
    val textPreview: String,
    val senderName: String?,
    val contentHash: String,
    val firstSeenAtMs: Long,
    val lastUpdatedAtMs: Long,
    val lastEventSequence: Long,
    val isActiveInShade: Boolean,
    val isGroupSummary: Boolean,
    val isPinned: Boolean,
    val isDismissedFromOverview: Boolean,
    val updateCount: Int,
    val messageCount: Int,
    val seenSequence: Long = 0L
) {
    fun isNew(globalAckSeq: Long, categoryAckSeqs: Map<CategoryId, Long> = emptyMap()): Boolean {
        val effectiveAck = maxOf(globalAckSeq, categoryAckSeqs[category] ?: 0L, seenSequence)
        return lastEventSequence > effectiveAck
    }
}

data class CategoryRowModel(
    val category: CategoryId,
    val totalCount: Int,
    val newCount: Int,
    val previewLines: List<String>,
    val latestTimestampMs: Long
) {
    val hasNew: Boolean get() = newCount > 0
}

data class AppRowModel(
    val packageName: String,
    val appLabel: String,
    val totalCount: Int,
    val newCount: Int,
    val previewLines: List<String>,
    val latestTimestampMs: Long
)

data class WidgetOverviewSnapshot(
    val totalCount: Int,
    val totalNewCount: Int,
    val globalAckSequence: Long,
    val globalAckWallTimeMs: Long,
    val densityMode: DensityMode,
    val categories: List<CategoryRowModel>,
    val overflowCount: Int,
    val overflowNewCount: Int,
    val listenerStatus: ListenerStatus,
    val generatedAtMs: Long
)

data class AppRule(
    val packageName: String,
    val overrideCategory: CategoryId? = null,
    val isHidden: Boolean = false
)

/** Names are persisted in DataStore, so keep them even though the looks have changed. */
enum class WidgetThemeMode(val displayName: String) {
    SYSTEM("Auto"),
    CERAMIC("Light"),
    OBSIDIAN("Dark");

    companion object {
        fun fromNameOrDefault(name: String?): WidgetThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SYSTEM
    }
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val retentionDays: Int = 7,
    val overviewHorizonHours: Int = 24,
    val hideSensitiveOtp: Boolean = true,
    val filterOngoingNoise: Boolean = true,
    val widgetThemeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val dismissAfterSavingSinceMs: Long? = null,
    val hideWidgetPreviews: Boolean = false,
    val swapSwipes: Boolean = false,
    val swipeHintSeen: Boolean = false,
    val groupByApp: Boolean = false,
    val monochrome: Boolean = false
)

data class ClassificationResult(
    val category: CategoryId,
    val confidence: Double,
    val reason: String
)

sealed interface IngestOutcome {
    data object IgnoredNoise : IngestOutcome
    data object IgnoredHiddenApp : IngestOutcome
    data object IgnoredSensitiveOtp : IngestOutcome
    data object IgnoredEmpty : IngestOutcome
    data object IgnoredDeleted : IngestOutcome
    data class DeduplicatedNoChange(val notificationKey: String) : IngestOutcome
    data class Stored(val notificationKey: String, val sequence: Long, val isUpdate: Boolean) : IngestOutcome
}
