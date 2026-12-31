package io.github.ramenagii.notiglance.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class DebouncedWidgetRefresherTest {

    @Test
    fun coalescesRapidBurstIntoSingleRefresh() = runTest {
        val refreshCount = AtomicInteger(0)
        val refresher = DebouncedWidgetRefresher(
            scope = this,
            debounceMs = 500L,
            maxWaitMs = 1500L,
            clockMs = { testScheduler.currentTime },
            onRefresh = { refreshCount.incrementAndGet() }
        )

        repeat(25) {
            refresher.requestRefresh()
            advanceTimeBy(10L)
        }
        assertEquals(0, refreshCount.get())

        advanceUntilIdle()
        assertEquals(1, refreshCount.get())
    }

    @Test
    fun immediateRefreshCancelsPendingDebounce() = runTest {
        val refreshCount = AtomicInteger(0)
        val refresher = DebouncedWidgetRefresher(
            scope = this,
            debounceMs = 500L,
            maxWaitMs = 1500L,
            clockMs = { testScheduler.currentTime },
            onRefresh = { refreshCount.incrementAndGet() }
        )

        refresher.requestRefresh()
        refresher.refreshImmediate()
        advanceUntilIdle()

        assertTrue(refreshCount.get() == 1)
    }
}
