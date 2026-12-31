package io.github.ramenagii.notiglance.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import io.github.ramenagii.notiglance.NotiGlanceApplication
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NotiGlanceNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val container
        get() = (application as NotiGlanceApplication).container

    override fun onListenerConnected() {
        super.onListenerConnected()
        container.repository.setListenerStatus(ListenerStatus.CONNECTED)
        serviceScope.launch {
            reconcileActiveNotifications()
            container.widgetRefresher.requestRefresh()
        }
    }

    override fun onListenerDisconnected() {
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

        val input = StatusBarNotificationExtractor.extract(this, sbn, rankingMap)
        container.pendingIntentCache.put(sbn.key, sbn.notification.contentIntent)

        serviceScope.launch {
            val outcome = container.repository.ingest(input)
            if (outcome is IngestOutcome.Stored) {
                container.widgetRefresher.requestRefresh()
            }
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return

        container.pendingIntentCache.remove(sbn.key)
        serviceScope.launch {
            // Preserve the record in NotiGlance even after Clear All or swipe dismissal
            container.repository.onNotificationRemovedFromShade(sbn.key)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private suspend fun reconcileActiveNotifications() {
        val active = try {
            activeNotifications ?: emptyArray()
        } catch (_: Exception) {
            emptyArray()
        }
        val rankingMap = try {
            currentRanking
        } catch (_: Exception) {
            null
        }
        val activeKeys = mutableSetOf<String>()
        for (sbn in active) {
            if (sbn.packageName == packageName) continue
            activeKeys += sbn.key
            container.pendingIntentCache.put(sbn.key, sbn.notification.contentIntent)
            val input = StatusBarNotificationExtractor.extract(this, sbn, rankingMap)
            container.repository.ingest(input)
        }
        container.repository.reconcileActiveShadeKeys(activeKeys)
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            return NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName)
        }
    }
}
