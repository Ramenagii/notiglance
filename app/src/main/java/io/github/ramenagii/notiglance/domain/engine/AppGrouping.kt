package io.github.ramenagii.notiglance.domain.engine

import io.github.ramenagii.notiglance.domain.model.AppRowModel
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.NotificationItem

/** The overview grouped by source app. Counts the same items as [AdaptiveDensityEngine]. */
object AppGrouping {
    private const val PREVIEWS = 2

    /** Apps with something new come first, then whichever posted most recently. */
    fun group(
        rawItems: List<NotificationItem>,
        globalAckSequence: Long,
        categoryAckSequences: Map<CategoryId, Long> = emptyMap()
    ): List<AppRowModel> = NotificationNormalizer.filterRedundantGroupSummaries(rawItems)
        .filter { !it.isDismissedFromOverview }
        .groupBy { it.packageName }
        .map { (packageName, items) ->
            val newest = items.sortedWith(
                compareByDescending<NotificationItem> { it.isNew(globalAckSequence, categoryAckSequences) }
                    .thenByDescending { it.lastUpdatedAtMs }
            )
            AppRowModel(
                packageName = packageName,
                appLabel = items.maxBy { it.lastUpdatedAtMs }.appLabel,
                totalCount = items.size,
                newCount = items.count { it.isNew(globalAckSequence, categoryAckSequences) },
                previewLines = newest.take(PREVIEWS).map { item ->
                    listOf(item.title, item.textPreview).filter { it.isNotBlank() }.joinToString(" · ")
                },
                latestTimestampMs = items.maxOf { it.lastUpdatedAtMs }
            )
        }
        .sortedWith(
            compareByDescending<AppRowModel> { it.newCount > 0 }
                .thenByDescending { it.latestTimestampMs }
                .thenBy { it.appLabel }
        )
}
