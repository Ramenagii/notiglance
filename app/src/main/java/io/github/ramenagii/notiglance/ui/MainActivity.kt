package io.github.ramenagii.notiglance.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import io.github.ramenagii.notiglance.NotiGlanceApplication
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.ui.theme.NotiGlanceTheme

internal fun needsSoftwareRendering(lowRam: Boolean, totalBytes: Long): Boolean =
    lowRam || totalBytes in 1L..(2L * 1024 * 1024 * 1024)

private fun Context.useLightweightRendering(): Boolean {
    val manager = getSystemService(ActivityManager::class.java) ?: return true
    val memory = ActivityManager.MemoryInfo()
    manager.getMemoryInfo(memory)
    return needsSoftwareRendering(manager.isLowRamDevice, memory.totalMem)
}

class MainActivity : ComponentActivity() {

    private val deepLinkCategory = mutableStateOf<CategoryId?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Window acceleration is opt-in here because Android cannot disable it once
        // the manifest enables it. Avoid GPU backing buffers on constrained devices.
        if (!useLightweightRendering()) {
            window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) parseDeepLink(intent)

        val container = (application as NotiGlanceApplication).container
        setContent {
            val monochrome by container.monochrome.collectAsState()
            LaunchedEffect(Unit) { container.loadAppearance() }
            if (monochrome == null) {
                // Waiting avoids a flash of the wrong colors.
                HoldLaunchWindow()
                return@setContent
            }
            NotiGlanceTheme(monochrome = monochrome == true) {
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
