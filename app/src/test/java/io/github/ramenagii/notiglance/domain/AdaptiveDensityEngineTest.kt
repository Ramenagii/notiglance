package io.github.ramenagii.notiglance.domain

import io.github.ramenagii.notiglance.domain.engine.AdaptiveDensityEngine
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.DensityMode
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveDensityEngineTest {

    @Test
    fun hysteresisPreventsDensityOscillation() {
        assertEquals(DensityMode.LOW, AdaptiveDensityEngine.resolveDensityWithHysteresis(6, null))
        assertEquals(DensityMode.LOW, AdaptiveDensityEngine.resolveDensityWithHysteresis(8, DensityMode.LOW))
        assertEquals(DensityMode.MEDIUM, AdaptiveDensityEngine.resolveDensityWithHysteresis(9, DensityMode.LOW))
        assertEquals(DensityMode.MEDIUM, AdaptiveDensityEngine.resolveDensityWithHysteresis(7, DensityMode.MEDIUM))
        assertEquals(DensityMode.LOW, AdaptiveDensityEngine.resolveDensityWithHysteresis(6, DensityMode.MEDIUM))
        assertEquals(DensityMode.HIGH, AdaptiveDensityEngine.resolveDensityWithHysteresis(31, DensityMode.MEDIUM))
        assertEquals(DensityMode.HIGH, AdaptiveDensityEngine.resolveDensityWithHysteresis(26, DensityMode.HIGH))
        assertEquals(DensityMode.MEDIUM, AdaptiveDensityEngine.resolveDensityWithHysteresis(24, DensityMode.HIGH))
    }

    @Test
    fun preservesFixedCategoryOrderAndExcludesGroupSummaryDuplicates() {
        val items = listOf(
            sampleItem("s1", CategoryId.DELIVERIES, seq = 1),
            sampleItem("s2", CategoryId.PEOPLE, seq = 2, groupKey = "g1", isSummary = true),
            sampleItem("s3", CategoryId.PEOPLE, seq = 3, groupKey = "g1", sender = "Anna"),
            sampleItem("s4", CategoryId.PEOPLE, seq = 4, groupKey = "g1", sender = "Josh"),
            sampleItem("s5", CategoryId.MONEY, seq = 5)
        )

        val snapshot = AdaptiveDensityEngine.computeSnapshot(
            rawItems = items,
            globalAckSequence = 0L,
            globalAckWallTimeMs = 0L,
            sizeClass = WidgetSizeClass.STANDARD
        )

        assertEquals(listOf(CategoryId.PEOPLE, CategoryId.MONEY, CategoryId.DELIVERIES), snapshot.categories.map { it.category })
        assertEquals(4, snapshot.totalCount) // Summary excluded because children exist
        assertEquals(2, snapshot.categories.first { it.category == CategoryId.PEOPLE }.totalCount)
    }

    @Test
    fun handlesExtremeVolumeWithinWidgetBudget() {
        val items = (1..1000).map { i ->
            val cat = CategoryId.FIXED_ORDER[i % CategoryId.FIXED_ORDER.size]
            sampleItem(
                key = "k$i",
                category = cat,
                seq = i.toLong(),
                conversationKey = "pkg:conv${i % 10}",
                sender = "Sender${i % 10}"
            )
        }

        val compact = AdaptiveDensityEngine.computeSnapshot(
            rawItems = items,
            globalAckSequence = 900L,
            globalAckWallTimeMs = 1000L,
            sizeClass = WidgetSizeClass.COMPACT
        )
        assertEquals(DensityMode.HIGH, compact.densityMode)
        assertEquals(WidgetSizeClass.COMPACT.maxCategories, compact.categories.size)
        assertEquals(1000, compact.totalCount)
        assertEquals(100, compact.totalNewCount)
        assertTrue(compact.overflowCount > 0)
        assertTrue(compact.categories.all { it.previewLines.size <= 1 })
    }

    private fun sampleItem(
        key: String,
        category: CategoryId,
        seq: Long,
        groupKey: String? = null,
        isSummary: Boolean = false,
        conversationKey: String = "pkg:$key",
        sender: String? = null
    ) = NotificationItem(
        notificationKey = key,
        packageName = "com.test.app",
        appLabel = "TestApp",
        conversationKey = conversationKey,
        groupKey = groupKey,
        category = category,
        title = sender ?: "Title $key",
        textPreview = "Preview $key",
        senderName = sender,
        contentHash = "hash_$key",
        firstSeenAtMs = seq * 1000L,
        lastUpdatedAtMs = seq * 1000L,
        lastEventSequence = seq,
        isActiveInShade = true,
        isGroupSummary = isSummary,
        isPinned = false,
        isDismissedFromOverview = false,
        updateCount = 1,
        messageCount = 1
    )
}
