package io.github.ramenagii.notiglance.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.CategoryRowModel
import io.github.ramenagii.notiglance.domain.model.DensityMode
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.model.WidgetOverviewSnapshot
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Inflates the real RemoteViews and checks no text is clipped. PNGs land in build/widget-renders. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class WidgetRenderTest {

    private val lines = listOf(
        "Anna, Josh +1 · \"Are you coming later?\"",
        "Slack · Meeting moved to 3 PM",
        "GCash · +₱2,500 from Josh",
        "Shopee · Arriving nearby",
        "GCash · Promo offer",
        "System · Backup finished"
    )

    private class Host(
        private val snapshot: WidgetOverviewSnapshot,
        private val mode: WidgetThemeMode,
        private val monochrome: Boolean
    ) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Exact
        override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
            val h = LocalSize.current.height.value
            WidgetSurface(context, snapshot, resolveWidgetThemeTokens(mode, monochrome), h, compact = h < 170f)
        }
    }

    private fun check(
        name: String,
        heightDp: Int,
        mode: WidgetThemeMode,
        caughtUp: Boolean = false,
        widthDp: Int = 320,
        hidden: Boolean = false,
        status: ListenerStatus = ListenerStatus.CONNECTED,
        monochrome: Boolean = false
    ) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val all = CategoryId.FIXED_ORDER.mapIndexed { i, cat ->
            CategoryRowModel(cat, i + 3, if (caughtUp || i == 4) 0 else i + 1, if (hidden) emptyList() else listOf(lines[i]), 0L)
        }
        val max = if (heightDp < 170) 3 else if (heightDp < 290) 5 else 6
        val snapshot = WidgetOverviewSnapshot(
            all.sumOf { it.totalCount }, all.sumOf { it.newCount }, 1L, 1_700_000_000_000L, DensityMode.MEDIUM,
            all.take(max), all.drop(max).sumOf { it.totalCount }, all.drop(max).sumOf { it.newCount },
            status, 0L
        )
        val views = Host(snapshot, mode, monochrome).compose(context, size = DpSize(widthDp.dp, heightDp.dp))
        val parent = FrameLayout(context)
        val view = views.apply(context, parent)
        parent.addView(view, FrameLayout.LayoutParams(-1, -1))
        val density = context.resources.displayMetrics.density
        val w = (widthDp * density).toInt()
        val h = (heightDp * density).toInt()
        parent.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        parent.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(0xFF4FA3A5.toInt()); parent.draw(this) }
        File("build/widget-renders").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val texts = mutableListOf<Pair<TextView, Int>>()
        collect(parent, 0, texts)
        assertTrue("no text rendered in $name", texts.isNotEmpty())
        val labels = texts.map { it.first.text.toString() }
        if (status == ListenerStatus.DISCONNECTED) assertTrue("Paused" in labels)
        if (status == ListenerStatus.PERMISSION_MISSING) {
            assertTrue("Notification access is off" in labels)
            assertTrue(lines.none { it in labels })
        } else {
            assertTrue(if (caughtUp) labels.none { it.startsWith("+") } else "+1" in labels)
            val systemDark = context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
            val dark = mode == WidgetThemeMode.OBSIDIAN || (mode == WidgetThemeMode.SYSTEM && systemDark)
            val expectedLabel = widgetPalette(dark, monochrome).label.toArgb()
            val people = texts.first { it.first.text.toString() == "People" }.first
            assertTrue("Incorrect category contrast in $name", people.currentTextColor == expectedLabel)
            if (widthDp == 180 && heightDp == 110) {
                assertTrue("\u2713" in labels)
                assertTrue(lines.first() in labels)
            }
        }
        if (hidden) {
            assertTrue(lines.none { it in labels })
            assertTrue(labels.containsAll(listOf("People", "Work", "Money", "Deliveries", "Updates")))
        }
        texts.forEach { (text, top) ->
            assertTrue(
                "'${text.text}' clipped in $name: height ${text.height}, bottom ${top + text.height} of $h",
                top + text.height <= h && text.height >= (text.layout?.height ?: 0)
            )
        }
    }

    private fun collect(view: View, top: Int, out: MutableList<Pair<TextView, Int>>) {
        if (view.visibility != View.VISIBLE) return
        val y = top + view.top
        if (view is TextView && view.text.isNotEmpty()) out += view to y
        if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i), y, out)
    }

    @Test fun pickerPreview() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layout = io.github.ramenagii.notiglance.R.layout.notiglance_widget_preview
        val view = android.widget.RemoteViews(context.packageName, layout).apply(context, FrameLayout(context))
        val texts = mutableListOf<Pair<TextView, Int>>()
        collect(view, 0, texts)
        val labels = texts.map { it.first.text.toString() }
        assertTrue(labels.containsAll(listOf("7 new", "Caught up", "+4", "+2", "+1")))
    }

    @Test @Config(qualifiers = "+night")
    fun systemNight() = check("system-night", 210, WidgetThemeMode.SYSTEM)

    @Test @Config(qualifiers = "+night")
    fun lightOverrideAtNight() = check("light-at-night", 210, WidgetThemeMode.CERAMIC)

    @Test @Config(qualifiers = "+night")
    fun systemMonoNight() = check("system-mono-night", 210, WidgetThemeMode.SYSTEM, monochrome = true)

    @Test fun privateGrid() = check("private-grid", 210, WidgetThemeMode.CERAMIC, hidden = true)
    @Test fun narrowCompact() = check("narrow-compact", 110, WidgetThemeMode.OBSIDIAN, widthDp = 180)
    @Test fun paused() = check("paused", 210, WidgetThemeMode.CERAMIC, status = ListenerStatus.DISCONNECTED)
    @Test fun noAccess() = check("no-access", 210, WidgetThemeMode.SYSTEM, status = ListenerStatus.PERMISSION_MISSING)
    @Test fun compactDark() = check("compact-dark", 110, WidgetThemeMode.OBSIDIAN)
    @Test fun shortLight() = check("short-light", 210, WidgetThemeMode.CERAMIC)
    @Test fun standardDark() = check("standard-dark", 260, WidgetThemeMode.OBSIDIAN)
    @Test fun tallLight() = check("tall-light", 360, WidgetThemeMode.CERAMIC)
    @Test fun caughtUpAuto() = check("caught-up-auto", 260, WidgetThemeMode.SYSTEM, caughtUp = true)

    @Test fun monochromeLight() = check("mono-light", 260, WidgetThemeMode.CERAMIC, monochrome = true)

    @Test fun monochromeDark() = check("mono-dark", 260, WidgetThemeMode.OBSIDIAN, monochrome = true)
}
