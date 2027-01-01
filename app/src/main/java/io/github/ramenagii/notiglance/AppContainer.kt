package io.github.ramenagii.notiglance

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.updateAll
import io.github.ramenagii.notiglance.data.NotificationRepository
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.data.prefs.hasStoredSettings
import kotlinx.coroutines.withContext
import java.io.IOException
import io.github.ramenagii.notiglance.service.DebouncedWidgetRefresher
import io.github.ramenagii.notiglance.service.PendingIntentCache
import io.github.ramenagii.notiglance.widget.NotiGlanceWidget
import io.github.ramenagii.notiglance.widget.NotiGlanceWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AppContainer(context: Context, onStorageNeeded: () -> Unit = {}) {
    private val appContext = context.applicationContext

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val storage = lazy {
        onStorageNeeded()
        NotiGlanceDatabase.create(appContext)
    }
    val database by storage
    internal val storageInitialized get() = storage.isInitialized()
    private val preferences = lazy { SettingsStore(appContext) }
    val settingsStore by preferences
    internal val preferencesInitialized get() = preferences.isInitialized()
    suspend fun hasFinishedSetup(): Boolean = withContext(Dispatchers.IO) {
        try {
            appContext.hasStoredSettings() && settingsStore.getCurrent().onboardingCompleted
        } catch (_: IOException) {
            false
        }
    }

    private val monochromeState = MutableStateFlow(if (appContext.hasStoredSettings()) null else false)

    /** Null until the stored choice is read. A fresh install needs no read. */
    val monochrome = monochromeState.asStateFlow()

    suspend fun loadAppearance() {
        if (monochromeState.value != null) return
        val stored = withContext(Dispatchers.IO) {
            try { settingsStore.getCurrent().monochrome } catch (_: IOException) { false }
        }
        monochromeState.compareAndSet(null, stored)
    }

    suspend fun setMonochrome(enabled: Boolean) {
        monochromeState.value = enabled
        settingsStore.setMonochrome(enabled)
        widgetRefresher.refreshImmediate()
    }

    val repository by lazy { NotificationRepository(storage, settingsStore) }
    val pendingIntentCache by lazy { PendingIntentCache() }

    private val revision = MutableStateFlow(0L)
    val widgetRevision = revision.asStateFlow()

    val widgetRefresher: DebouncedWidgetRefresher = DebouncedWidgetRefresher(
        scope = appScope,
        onRefresh = {
            val provider = ComponentName(appContext, NotiGlanceWidgetReceiver::class.java)
            if (AppWidgetManager.getInstance(appContext).getAppWidgetIds(provider).isNotEmpty()) {
                // Active Glance sessions observe this. updateAll also wakes inactive widgets.
                revision.update { it + 1 }
                NotiGlanceWidget().updateAll(appContext)
            }
        }
    )
}
