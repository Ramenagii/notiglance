package io.github.ramenagii.notiglance.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coalesces rapid bursts of notification arrivals into bounded widget refreshes.
 * - Normal arrival: waits [debounceMs] before refreshing.
 * - Sustained burst: guarantees a refresh at least every [maxWaitMs].
 * - User action (e.g., Caught up): [refreshImmediate] cancels pending debounce and updates now.
 */
class DebouncedWidgetRefresher(
    private val scope: CoroutineScope,
    private val debounceMs: Long = 500L,
    private val maxWaitMs: Long = 1500L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onRefresh: suspend () -> Unit
) {
    private val lock = Any()
    private var pendingJob: Job? = null
    private val firstPendingAtMs = AtomicLong(0L)
    private val dirty = AtomicBoolean(false)

    fun requestRefresh() {
        val now = clockMs()
        synchronized(lock) {
            if (!dirty.getAndSet(true)) {
                firstPendingAtMs.set(now)
            }
            val elapsed = now - firstPendingAtMs.get()
            val remainingDelay = if (elapsed >= maxWaitMs) {
                0L
            } else {
                minOf(debounceMs, maxWaitMs - elapsed)
            }

            pendingJob?.cancel()
            pendingJob = scope.launch {
                if (remainingDelay > 0L) {
                    delay(remainingDelay)
                }
                flush()
            }
        }
    }

    suspend fun refreshImmediate() {
        synchronized(lock) {
            pendingJob?.cancel()
            pendingJob = null
            dirty.set(false)
            firstPendingAtMs.set(0L)
        }
        onRefresh()
    }

    private suspend fun flush() {
        if (!dirty.getAndSet(false)) return
        firstPendingAtMs.set(0L)
        onRefresh()
    }
}
