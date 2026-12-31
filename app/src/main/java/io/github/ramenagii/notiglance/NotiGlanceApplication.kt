package io.github.ramenagii.notiglance

import android.app.Application
import androidx.work.Configuration
import io.github.ramenagii.notiglance.data.RetentionPrunerWorker
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

class NotiGlanceApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration by lazy { Configuration.Builder().build() }

    val container by lazy { AppContainer(this, onStorageNeeded = ::ensureRetention) }

    private val retention by lazy {
        container.appScope.launch(start = CoroutineStart.LAZY) { RetentionPrunerWorker.schedule(this@NotiGlanceApplication) }
    }

    private fun ensureRetention() {
        retention.start()
    }

    override fun onCreate() {
        super.onCreate()
        // Existing installs still need cleanup after a reboot even without new posts.
        container.appScope.launch {
            if (NotiGlanceDatabase.exists(this@NotiGlanceApplication)) ensureRetention()
        }
    }
}
