package io.github.ramenagii.notiglance.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ramenagii.notiglance.NotiGlanceApplication

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? NotiGlanceApplication ?: return
        app.container.widgetRefresher.requestRefresh()
    }
}
