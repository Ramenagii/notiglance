package io.github.ramenagii.notiglance.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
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
        private val mode: WidgetThemeMode
    ) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Exact
        override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
            val h = LocalSize.current.height.value
            WidgetSurface(context, snapshot, resolveWidgetThemeTokens(mode), h, compact = h < 170f)
        }
    }

    private fun check(name: String, heightDp: Int, mode: WidgetThemeMode, caughtUp: Boolean = false) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val all = CategoryId.FIXED_ORDER.mapIndexed { i, cat ->
            CategoryRowModel(cat, i + 3, if (caughtUp || i == 4) 0 else i + 1, listOf(lines[i]), 0L)
        }
        val max = if (heightDp < 170) 3 else if (heightDp < 290) 5 else 6
        val snapshot = WidgetOverviewSnapshot(
            all.sumOf { it.totalCount }, all.sumOf { it.newCount }, 1L, 1_700_000_000_000L, DensityMode.MEDIUM,
            all.take(max), all.drop(max).sumOf { it.totalCount }, all.drop(max).sumOf { it.newCount },
            ListenerStatus.CONNECTED, 0L
        )
        val views = Host(snapshot, mode).compose(context, size = DpSize(320.dp, heightDp.dp))
        val parent = FrameLayout(context)
        val view = views.apply(context, parent)
        parent.addView(view, FrameLayout.LayoutParams(-1, -1))
        val density = context.resources.displayMetrics.density
        val w = (320 * density).toInt()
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

    @Test fun compactDark() = check("compact-dark", 110, WidgetThemeMode.OBSIDIAN)
    @Test fun shortLight() = check("short-light", 210, WidgetThemeMode.CERAMIC)
    @Test fun standardDark() = check("standard-dark", 260, WidgetThemeMode.OBSIDIAN)
    @Test fun tallLight() = check("tall-light", 360, WidgetThemeMode.CERAMIC)
    @Test fun caughtUpAuto() = check("caught-up-auto", 260, WidgetThemeMode.SYSTEM, caughtUp = true)
}
