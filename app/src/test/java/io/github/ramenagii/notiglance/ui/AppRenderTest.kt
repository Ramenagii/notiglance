package io.github.ramenagii.notiglance.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.github.ramenagii.notiglance.R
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun close() {
        if (::container.isInitialized) {
            container.appScope.cancel()
            if (container.storageInitialized) container.database.close()
        }
    }

    @Test fun brandAssets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun render(id: Int, name: String, width: Int, height: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val drawable = requireNotNull(context.getDrawable(id))
            drawable.setBounds(0, 0, width, height)
            drawable.draw(Canvas(bitmap))
            File("build/app-renders").apply { mkdirs() }.resolve("$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            return bitmap
        }
        render(R.mipmap.ic_launcher, "launcher", 432, 432)
        render(R.drawable.glance_mark, "mark", 288, 288)
        render(R.drawable.glance_mail, "mail", 640, 320)
        val mono = render(R.drawable.ic_launcher_mono, "themed", 432, 432)
        // A single-color launcher must preserve the negative space in both eyes.
        assertEquals(0, Color.alpha(mono.getPixel(45 * 4, 53 * 4)))
        assertEquals(0, Color.alpha(mono.getPixel(65 * 4, 53 * 4)))
        assertEquals(255, Color.alpha(mono.getPixel(54 * 4, 53 * 4)))
        for (y in 0 until 432) for (x in 0 until 432) {
            if (Color.alpha(mono.getPixel(x, y)) > 0) {
                assertTrue("Outside adaptive icon safe zone", (x-216)*(x-216) + (y-216)*(y-216) <= 132*132)
            }
        }
    }

    private fun firstRun(name: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // AndroidX caches enabled packages. Explicitly model a fresh install after other tests.
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
        container = AppContainer(context)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.enableEdgeToEdge()
        activity.setContent {
            NotiGlanceTheme { NotiGlanceApp(container, null) {} }
        }
        settle()
        capture(activity, name)
        assertFalse("Trying the demo should not initialize Room", container.storageInitialized)
        assertFalse("Trying the demo should not read preferences", container.preferencesInitialized)
    }

    // Isolate the process-wide DataStore delegate from SDK 34's disposable render contexts.
    @Test @Config(sdk = [35])
    fun skippingAccessSurvivesReopening() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        container = AppContainer(context)
        assertFalse(container.hasFinishedSetup())
        container.settingsStore.setOnboardingCompleted(true)
        val reopened = AppContainer(context)
        try {
            assertTrue(reopened.hasFinishedSetup())
            assertFalse(reopened.storageInitialized)
        } finally {
            reopened.appScope.cancel()
            container.settingsStore.setOnboardingCompleted(false)
        }
    }

    @Test fun onboarding() = firstRun("onboarding")

    @Test @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    fun narrowOnboarding() = firstRun("onboarding-narrow")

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
        if (name.endsWith("-detail")) {
            // The seeded People view has two rows. Catch invisible lazy items even
            // when the header and the count are rendered successfully.
            val left = bitmap.width / 8
            val right = bitmap.width * 7 / 8
            val yStart = bitmap.height * 28 / 100
            val yEnd = bitmap.height * 52 / 100
            val colors = mutableSetOf<Int>()
            for (y in yStart until yEnd step 2) {
                for (x in left until right step 2) colors.add(bitmap.getPixel(x, y))
            }
            assertTrue("Expected visible text in category rows", colors.size > 20)
        }
        File("build/app-renders").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun light() = walk("light")

    @Test @Config(qualifiers = "+night") fun dark() = walk("dark")
}
