package io.github.ramenagii.notiglance.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import io.github.ramenagii.notiglance.NotiGlanceApplication
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.engine.ShadeDismissalPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class NotiGlanceNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // A single consumer preserves callback order across suspending database transactions.
    private val events = Channel<suspend () -> Unit>(capacity = 128)
    private val recoveryPending = AtomicBoolean()
    @Volatile private var connection: Any? = null

    private fun enqueue(event: suspend () -> Unit) {
        if (events.trySend(event).isSuccess || !recoveryPending.compareAndSet(false, true)) return
        // Bound memory during storms. Recover active alerts without dismissing anything
        // that could not be processed in order.
        serviceScope.launch {
            events.send {
                recoveryPending.set(false)
                connection?.let { reconcileActiveNotifications(it) }
                container.widgetRefresher.requestRefresh()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch {
            for (event in events) {
                try {
                    event()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A malformed payload or unavailable storage must leave the alert intact
                    // and must not stop delivery of subsequent notifications.
                }
            }
        }
    }

    private val container
        get() = (application as NotiGlanceApplication).container

    override fun onListenerConnected() {
        super.onListenerConnected()
        val session = Any()
        connection = session
        container.repository.setListenerStatus(ListenerStatus.CONNECTED)
        enqueue {
            if (session === connection) reconcileActiveNotifications(session)
            container.widgetRefresher.requestRefresh()
        }
    }

    override fun onListenerDisconnected() {
        connection = null
        container.pendingIntentCache.clear()
        super.onListenerDisconnected()
        val enabled = isNotificationAccessEnabled(this)
        container.repository.setListenerStatus(
            if (enabled) ListenerStatus.DISCONNECTED else ListenerStatus.PERMISSION_MISSING
        )
        container.widgetRefresher.requestRefresh()
        if (enabled) {
            try {
                requestRebind(ComponentName(this, NotiGlanceNotificationListenerService::class.java))
            } catch (_: Exception) {
                // System will rebind when eligible
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return

        val session = connection ?: return
        enqueue {
            if (session !== connection) return@enqueue
            val input = StatusBarNotificationExtractor.extract(this, sbn, rankingMap)
            val outcome = container.repository.ingest(input)
            if (session !== connection) return@enqueue
            cacheAction(sbn, outcome)
            if (outcome !is IngestOutcome.Stored) return@enqueue
            container.widgetRefresher.requestRefresh()

            val since = container.settingsStore.getCurrent().dismissAfterSavingSinceMs
            if (!ShadeDismissalPolicy.eligible(
                    input, outcome, since, sbn.isClearable, sbn.notification.fullScreenIntent != null
                )
            ) return@enqueue

            // Android cancels by key. A newer post can reuse the key while Room is writing.
            val live = getActiveNotifications(arrayOf(sbn.key))?.singleOrNull() ?: return@enqueue
            if (live.postTime != sbn.postTime || !live.isClearable || live.notification.fullScreenIntent != null) {
                return@enqueue
            }
            if (session === connection && StatusBarNotificationExtractor.extract(this, live, rankingMap) == input) {
                cancelNotification(sbn.key)
            }
        }
    }

    private fun cacheAction(sbn: StatusBarNotification, outcome: IngestOutcome) {
        // Never open an ignored replacement (e.g. an OTP) via the previous saved row.
        val captured = outcome is IngestOutcome.Stored || outcome is IngestOutcome.DeduplicatedNoChange
        container.pendingIntentCache.put(sbn.key, if (captured) sbn.notification.contentIntent else null)
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return

        enqueue {
            container.pendingIntentCache.remove(sbn.key)
            // Preserve the record in NotiGlance even after Clear All or swipe dismissal
            container.repository.onNotificationRemovedFromShade(sbn.key)
        }
    }

    override fun onDestroy() {
        connection = null
        events.cancel()
        serviceScope.cancel()
        container.pendingIntentCache.clear()
        super.onDestroy()
    }

    private suspend fun reconcileActiveNotifications(session: Any) {
        val active = try {
            activeNotifications ?: return
        } catch (_: Exception) {
            return
        }
        val rankingMap = try {
            currentRanking
        } catch (_: Exception) {
            null
        }
        val activeKeys = mutableSetOf<String>()
        for (sbn in active.sortedBy { it.postTime }) {
            if (session !== connection) return
            if (sbn.packageName == packageName) continue
            activeKeys += sbn.key
            try {
                val input = StatusBarNotificationExtractor.extract(this, sbn, rankingMap)
                val outcome = container.repository.ingest(input)
                if (session !== connection) return
                cacheAction(sbn, outcome)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Skip an unreadable alert without abandoning the rest of the shade.
            }
        }
        if (session === connection) container.repository.reconcileActiveShadeKeys(activeKeys)
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            return NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName)
        }
    }
}
