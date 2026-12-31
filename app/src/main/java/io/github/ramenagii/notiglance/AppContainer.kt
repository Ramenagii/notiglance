package io.github.ramenagii.notiglance

import android.content.Context
import androidx.glance.appwidget.updateAll
import io.github.ramenagii.notiglance.data.NotificationRepository
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.service.DebouncedWidgetRefresher
import io.github.ramenagii.notiglance.service.PendingIntentCache
import io.github.ramenagii.notiglance.widget.NotiGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: NotiGlanceDatabase = NotiGlanceDatabase.create(appContext)
    val settingsStore: SettingsStore = SettingsStore(appContext)
    val repository: NotificationRepository = NotificationRepository(database, settingsStore)
    val pendingIntentCache: PendingIntentCache = PendingIntentCache()

    val widgetRefresher: DebouncedWidgetRefresher = DebouncedWidgetRefresher(
        scope = appScope,
        onRefresh = {
            NotiGlanceWidget().updateAll(appContext)
        }
    )
}
