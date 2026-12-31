package io.github.ramenagii.notiglance.domain.engine

import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.CategoryRowModel
import io.github.ramenagii.notiglance.domain.model.DensityMode
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import io.github.ramenagii.notiglance.domain.model.WidgetOverviewSnapshot
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass

/**
 * Deterministic Adaptive Information Density Engine.
 * - Preserves fixed category vertical order for spatial memory.
 * - Applies hysteresis between LOW / MEDIUM / HIGH density regimes to avoid visual oscillation.
 * - Allocates line budgets fairly so no single conversation or category starves others.
 */
object AdaptiveDensityEngine {

    private const val LOW_TO_MEDIUM_ENTER = 9
    private const val MEDIUM_TO_LOW_EXIT = 6
    private const val MEDIUM_TO_HIGH_ENTER = 31
    private const val HIGH_TO_MEDIUM_EXIT = 24

    fun resolveDensityWithHysteresis(
        totalCount: Int,
        previous: DensityMode?
    ): DensityMode {
        return when (previous) {
            null -> when {
                totalCount <= MEDIUM_TO_LOW_EXIT -> DensityMode.LOW
                totalCount <= 25 -> DensityMode.MEDIUM
                else -> DensityMode.HIGH
            }
            DensityMode.LOW -> when {
                totalCount >= MEDIUM_TO_HIGH_ENTER -> DensityMode.HIGH
                totalCount >= LOW_TO_MEDIUM_ENTER -> DensityMode.MEDIUM
                else -> DensityMode.LOW
            }
            DensityMode.MEDIUM -> when {
                totalCount <= MEDIUM_TO_LOW_EXIT -> DensityMode.LOW
                totalCount >= MEDIUM_TO_HIGH_ENTER -> DensityMode.HIGH
                else -> DensityMode.MEDIUM
            }
            DensityMode.HIGH -> when {
                totalCount <= MEDIUM_TO_LOW_EXIT -> DensityMode.LOW
                totalCount <= HIGH_TO_MEDIUM_EXIT -> DensityMode.MEDIUM
                else -> DensityMode.HIGH
            }
        }
    }

    fun computeSnapshot(
        rawItems: List<NotificationItem>,
        globalAckSequence: Long,
        globalAckWallTimeMs: Long,
        categoryAckSequences: Map<CategoryId, Long> = emptyMap(),
        sizeClass: WidgetSizeClass = WidgetSizeClass.STANDARD,
        previousDensityMode: DensityMode? = null,
        listenerStatus: ListenerStatus = ListenerStatus.CONNECTED,
        nowMs: Long = System.currentTimeMillis(),
        hidePreviews: Boolean = false
    ): WidgetOverviewSnapshot {
        val visibleItems = NotificationNormalizer
            .filterRedundantGroupSummaries(rawItems)
            .filter { !it.isDismissedFromOverview }

        val totalCount = visibleItems.size
        val totalNewCount = visibleItems.count { it.isNew(globalAckSequence, categoryAckSequences) }
        val densityMode = resolveDensityWithHysteresis(totalCount, previousDensityMode)

        val buckets = CategoryId.FIXED_ORDER.mapNotNull { category ->
            val items = visibleItems
                .filter { it.category == category }
                .sortedWith(
                    compareByDescending<NotificationItem> { it.isNew(globalAckSequence, categoryAckSequences) }
                        .thenByDescending { it.lastUpdatedAtMs }
                        .thenByDescending { it.lastEventSequence }
                )
            if (items.isEmpty()) return@mapNotNull null
            val newItems = items.filter { it.isNew(globalAckSequence, categoryAckSequences) }
            val byConversation = items.groupBy { it.conversationKey }
            CategoryBucket(
                category = category,
                items = items,
                newItems = newItems,
                byConversation = byConversation
            )
        }

        val shownBuckets = buckets.take(sizeClass.maxCategories)
        val overflowBuckets = buckets.drop(sizeClass.maxCategories)

        var remainingPreviewLines = (sizeClass.totalLineBudget - shownBuckets.size).coerceAtLeast(0)
        val maxLinesPerCategory = when (densityMode) {
            DensityMode.LOW -> sizeClass.maxLinesLow
            DensityMode.MEDIUM -> sizeClass.maxLinesMedium
            DensityMode.HIGH -> 1
        }

        val allocation = mutableMapOf<CategoryId, Int>()
        val priorityOrder = shownBuckets.sortedWith(
            compareByDescending<CategoryBucket> { it.newItems.isNotEmpty() }
                .thenByDescending { it.newItems.size }
                .thenByDescending { it.items.size }
                .thenBy { it.category.orderIndex }
        )

        for (pass in 1..maxLinesPerCategory) {
            for (bucket in priorityOrder) {
                if (remainingPreviewLines <= 0) break
                val current = allocation[bucket.category] ?: 0
                val maxUseful = bucket.byConversation.size.coerceAtMost(maxLinesPerCategory)
                if (current < maxUseful) {
                    allocation[bucket.category] = current + 1
                    remainingPreviewLines--
                }
            }
        }

        val rows = shownBuckets.map { bucket ->
            val lines = if (hidePreviews) emptyList() else buildAdaptivePreviewLines(
                bucket = bucket,
                lineBudget = allocation[bucket.category] ?: 0,
                densityMode = densityMode,
                globalAckSequence = globalAckSequence,
                categoryAckSequences = categoryAckSequences
            )
            CategoryRowModel(
                category = bucket.category,
                totalCount = bucket.items.size,
                newCount = bucket.newItems.size,
                previewLines = lines,
                latestTimestampMs = bucket.items.maxOf { it.lastUpdatedAtMs }
            )
        }

        return WidgetOverviewSnapshot(
            totalCount = totalCount,
            totalNewCount = totalNewCount,
            globalAckSequence = globalAckSequence,
            globalAckWallTimeMs = globalAckWallTimeMs,
            densityMode = densityMode,
            categories = rows,
            overflowCount = overflowBuckets.sumOf { it.items.size },
            overflowNewCount = overflowBuckets.sumOf { it.newItems.size },
            listenerStatus = listenerStatus,
            generatedAtMs = nowMs
        )
    }

    private fun buildAdaptivePreviewLines(
        bucket: CategoryBucket,
        lineBudget: Int,
        densityMode: DensityMode,
        globalAckSequence: Long,
        categoryAckSequences: Map<CategoryId, Long>
    ): List<String> {
        if (lineBudget <= 0 || bucket.items.isEmpty()) return emptyList()

        // Representative item per distinct conversation (ensures diversity across senders/apps)
        val distinctReps = bucket.byConversation.values
            .map { convItems ->
                convItems.maxWith(
                    compareBy<NotificationItem> { it.isNew(globalAckSequence, categoryAckSequences) }
                        .thenBy { it.lastUpdatedAtMs }
                        .thenBy { it.lastEventSequence }
                )
            }
            .sortedWith(
                compareByDescending<NotificationItem> { it.isNew(globalAckSequence, categoryAckSequences) }
                    .thenByDescending { it.lastUpdatedAtMs }
                    .thenByDescending { it.lastEventSequence }
            )

        return when {
            densityMode == DensityMode.HIGH || (lineBudget == 1 && distinctReps.size > 1) -> {
                listOf(NotificationSummaryFormatter.summarizeGroup(distinctReps))
            }
            else -> {
                distinctReps.take(lineBudget).map { item ->
                    NotificationSummaryFormatter.summarizeItem(item)
                }
            }
        }
    }

    private data class CategoryBucket(
        val category: CategoryId,
        val items: List<NotificationItem>,
        val newItems: List<NotificationItem>,
        val byConversation: Map<String, List<NotificationItem>>
    )
}
