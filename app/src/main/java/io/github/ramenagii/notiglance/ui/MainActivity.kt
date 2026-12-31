package io.github.ramenagii.notiglance.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import io.github.ramenagii.notiglance.NotiGlanceApplication
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.service.NotiGlanceNotificationListenerService
import io.github.ramenagii.notiglance.ui.theme.NotiGlanceTheme

class MainActivity : ComponentActivity() {

    private val deepLinkCategory = mutableStateOf<CategoryId?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseDeepLink(intent)

        val container = (application as NotiGlanceApplication).container
        setContent {
            NotiGlanceTheme {
                NotiGlanceApp(
                    container = container,
                    initialCategory = deepLinkCategory.value,
                    onConsumeInitialCategory = { deepLinkCategory.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        val container = (application as NotiGlanceApplication).container
        val accessGranted = NotiGlanceNotificationListenerService.isNotificationAccessEnabled(this)
        if (!accessGranted) {
            container.repository.setListenerStatus(ListenerStatus.PERMISSION_MISSING)
        } else if (container.repository.listenerStatus.value == ListenerStatus.PERMISSION_MISSING) {
            container.repository.setListenerStatus(ListenerStatus.DISCONNECTED)
        }
        container.widgetRefresher.requestRefresh()
    }

    private fun parseDeepLink(intent: Intent?) {
        val catName = intent?.getStringExtra(EXTRA_CATEGORY_ID)
        if (!catName.isNullOrBlank()) {
            deepLinkCategory.value = CategoryId.fromNameOrDefault(catName)
        }
    }

    companion object {
        const val EXTRA_CATEGORY_ID = "io.github.ramenagii.notiglance.EXTRA_CATEGORY_ID"
    }
}
