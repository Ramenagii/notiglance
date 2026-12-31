package io.github.ramenagii.notiglance

import android.app.Application
import io.github.ramenagii.notiglance.data.RetentionPrunerWorker

class NotiGlanceApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        RetentionPrunerWorker.schedule(this)
    }
}
