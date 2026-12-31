package io.github.ramenagii.notiglance.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.test.core.app.ApplicationProvider
import io.github.ramenagii.notiglance.AppContainer
import io.github.ramenagii.notiglance.debug.SyntheticNotificationGenerator
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.ui.theme.NotiGlanceTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

/** Runs the real app on SDK 34, where the glass blur path is active. PNGs land in build/app-renders. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class AppRenderTest {

    init {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
    }

    private lateinit var container: AppContainer

    @After
    fun close() = container.database.close()

    private fun walk(prefix: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        android.provider.Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "${context.packageName}/${io.github.ramenagii.notiglance.service.NotiGlanceNotificationListenerService::class.java.name}"
        )
        container = AppContainer(context)
        runBlocking { container.repository.ingestBatch(SyntheticNotificationGenerator.mediumVolumeScenario()) }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.enableEdgeToEdge()
        activity.setContent {
            NotiGlanceTheme { NotiGlanceApp(container, CategoryId.PEOPLE) {} }
        }
        settle()
        capture(activity, "$prefix-detail")

        // System Back from a category returns to the overview instead of leaving the app
        activity.onBackPressedDispatcher.onBackPressed()
        settle()
        assertFalse(activity.isFinishing)
        capture(activity, "$prefix-overview")
    }

    private fun settle() = repeat(15) {
        Thread.sleep(20) // Room and DataStore emit from real background threads
        shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)
    }

    private fun capture(activity: ComponentActivity, name: String) {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(PixelCopy.SUCCESS, result)
        File("build/app-renders").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun light() = walk("light")

    @Test @Config(qualifiers = "+night") fun dark() = walk("dark")
}
