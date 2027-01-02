package io.github.ramenagii.notiglance.ui

import android.content.Context
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import io.github.ramenagii.notiglance.ui.theme.appColors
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

    // Robolectric otherwise advances 1 ms per frame, which captures entrances before they finish.
    // Pausing ties frames to idleFor, so an animation can't spin the looper forever.
    @org.junit.Before
    fun useRealisticFrames() {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
    }

    @After
    fun close() {
        if (::container.isInitialized) {
            container.appScope.cancel()
            if (container.storageInitialized) container.database.close()
        }
    }

    @Test fun buttonAndHeroTextStayLegibleInEveryPalette() {
        for (dark in listOf(false, true)) for (mono in listOf(false, true)) {
            val c = appColors(dark, mono)
            fun checkPair(name: String, text: ComposeColor, surface: ComposeColor) {
                val a = text.luminance() + 0.05f
                val b = surface.luminance() + 0.05f
                val ratio = maxOf(a, b) / minOf(a, b)
                assertTrue("$name contrast $ratio, dark=$dark mono=$mono", ratio >= 4.5f)
            }
            checkPair("Button top", c.onTint, c.buttonTop)
            checkPair("Button bottom", c.onTint, c.buttonBottom)
            checkPair("Selected tab and switch", c.onTint, c.tint)
            checkPair("Action", c.tint, c.tile)
            checkPair("Destructive action", c.red, c.tile)
            checkPair("Hero top", ComposeColor.White, c.heroTop)
            checkPair("Hero bottom", ComposeColor.White, c.heroBottom)
            checkPair("Segment", c.tint, c.segmentThumb)
            checkPair("Undo", c.toastAction, c.toast)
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
        render(R.drawable.glance_owl_shield, "shield", 640, 384)
        render(R.drawable.glance_archive, "archive", 640, 320)
        val mono = render(R.drawable.ic_launcher_mono, "themed", 432, 432)
        // A single-color launcher must preserve the negative space in both eyes.
        assertEquals(0, Color.alpha(mono.getPixel(166, 221)))
        assertEquals(0, Color.alpha(mono.getPixel(243, 221)))
        assertEquals(255, Color.alpha(mono.getPixel(204, 200)))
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

    private fun walk(prefix: String, monochrome: Boolean = false) {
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
            NotiGlanceTheme(monochrome = monochrome) { NotiGlanceApp(container, CategoryId.PEOPLE) {} }
        }
        settle()
        capture(activity, "$prefix-detail")

        // System Back from a category returns to the overview instead of leaving the app
        activity.onBackPressedDispatcher.onBackPressed()
        settle()
        assertFalse(activity.isFinishing)
        capture(activity, "$prefix-overview")
        runBlocking { container.repository.acknowledgeAll() }
        settle()
        capture(activity, "$prefix-caught-up")
    }

    private fun settle() = repeat(40) {
        Thread.sleep(20) // Room and DataStore emit from real background threads
        shadowOf(Looper.getMainLooper()).let { looper -> repeat(6) { looper.idleFor(17, TimeUnit.MILLISECONDS) } }
    }

    private fun capture(activity: ComponentActivity, name: String) {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idleFor(17, TimeUnit.MILLISECONDS)
        assertEquals(PixelCopy.SUCCESS, result)
        File("build/app-renders").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        if (name.startsWith("light-") || name.startsWith("dark-")) {
            // Rows must be visible, not just the header: compare the card color with the page.
            val left = bitmap.width / 8
            val right = bitmap.width * 7 / 8
            val yStart = bitmap.height * 28 / 100
            val yEnd = bitmap.height * 52 / 100
            val colors = mutableSetOf<Int>()
            val page = bitmap.getPixel(2, bitmap.height / 2)
            var covered = 0
            var sampled = 0
            for (y in yStart until yEnd step 2) {
                for (x in left until right step 2) {
                    val pixel = bitmap.getPixel(x, y)
                    colors.add(pixel)
                    sampled++
                    if (pixel != page) covered++
                }
            }
            assertTrue("Expected visible rows in $name", covered > sampled / 2)
            assertTrue("Expected visible text in $name, found ${colors.size} colors", colors.size > 20)
        }
    }

    @Test fun light() = walk("light")

    @Test fun lightMonochrome() = walk("light-mono", monochrome = true)

    @Test @Config(qualifiers = "+night") fun darkMonochrome() = walk("dark-mono", monochrome = true)

    @Test @Config(qualifiers = "+night") fun dark() = walk("dark")
}
