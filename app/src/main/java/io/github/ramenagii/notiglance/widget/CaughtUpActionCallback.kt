package io.github.ramenagii.notiglance.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import io.github.ramenagii.notiglance.NotiGlanceApplication

class CaughtUpActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val app = context.applicationContext as? NotiGlanceApplication ?: return
        app.container.repository.acknowledgeAll()
        app.container.widgetRefresher.refreshImmediate()
    }
}
