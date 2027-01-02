package io.github.ramenagii.notiglance.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import io.github.ramenagii.notiglance.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.ramenagii.notiglance.NotiGlanceApplication
import io.github.ramenagii.notiglance.domain.model.CategoryRowModel
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.model.WidgetOverviewSnapshot
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass
import io.github.ramenagii.notiglance.service.NotiGlanceNotificationListenerService
import io.github.ramenagii.notiglance.ui.MainActivity
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Date


class NotiGlanceWidget : GlanceAppWidget() {

    companion object {
        private val SIZES = listOf(180, 280).flatMap { width ->
            listOf(110, 160, 210, 260, 310, 360).map { DpSize(width.dp, it.dp) }
        }.toSet()

        fun sizeClassFor(size: DpSize): WidgetSizeClass = when {
            size.height < 170.dp -> WidgetSizeClass.COMPACT
            size.height < 290.dp -> WidgetSizeClass.STANDARD
            else -> WidgetSizeClass.EXPANDED
        }
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as NotiGlanceApplication).container
        coroutineScope {
            // Observe refreshes even while Glance holds an active composition.
            val state = container.widgetRevision.map {
                val settings = container.settingsStore.getCurrent()
                val status = if (NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context)) {
                    container.repository.listenerStatus.value
                } else ListenerStatus.PERMISSION_MISSING
                resolveWidgetThemeTokens(settings.widgetThemeMode, settings.monochrome) to container.repository.buildWidgetSnapshots(settings, status)
            }.flowOn(Dispatchers.IO).stateIn(this)

            provideContent {
                val (tokens, snapshots) = state.collectAsState().value
                val size = LocalSize.current
                val sizeClass = sizeClassFor(size)
                WidgetSurface(context, snapshots.getValue(sizeClass), tokens,
                    size.height.value, sizeClass == WidgetSizeClass.COMPACT)
            }
        }
    }
}

private fun style(color: ColorProvider, size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = weight)

private fun openApp(context: Context, category: CategoryRowModel? = null): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (category != null) putExtra(MainActivity.EXTRA_CATEGORY_ID, category.category.name)
    }

@Composable
internal fun WidgetSurface(
    context: Context,
    snapshot: WidgetOverviewSnapshot,
    tokens: WidgetThemeTokens,
    heightDp: Float,
    compact: Boolean
) {
    Box(
        modifier = GlanceModifier.fillMaxSize().background(ImageProvider(tokens.surface)).cornerRadius(28.dp)
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(WidgetRowFit.VERTICAL_INSET.dp)
        ) {
            when {
                snapshot.listenerStatus == ListenerStatus.PERMISSION_MISSING ->
                    Message(context, tokens, "Notification access is off", "Tap to turn it on")

                snapshot.categories.isEmpty() && snapshot.listenerStatus == ListenerStatus.DISCONNECTED ->
                    Message(context, tokens, "Updates paused", "Tap to check access")

                snapshot.categories.isEmpty() ->
                    Message(context, tokens, "All clear", "No notifications saved")

                else -> {
                    val fit = WidgetRowFit.compute(
                        LocalSize.current.width.value, heightDp, snapshot.categories.size,
                        snapshot.categories.any { it.previewLines.isNotEmpty() },
                        context.resources.configuration.fontScale
                    )
                    val shown = snapshot.categories.take(fit.rows)
                    Header(context, snapshot, tokens,
                        snapshot.totalCount - shown.sumOf { it.totalCount },
                        snapshot.totalNewCount - shown.sumOf { it.newCount })
                    val rowInset = if (compact) 8.dp else 10.dp
                    if (fit.columns == 2) {
                        shown.chunked(2).forEach { pair ->
                            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 5.dp)) {
                                pair.forEach { row ->
                                    CategoryRow(context, row, tokens, fit, GlanceModifier.defaultWeight().padding(horizontal = 3.dp))
                                }
                                // Keep the last badge aligned when the grid has an odd row.
                                if (pair.size == 1) Spacer(GlanceModifier.defaultWeight())
                            }
                        }
                    } else {
                        shown.forEach { row ->
                            CategoryRow(context, row, tokens, fit, GlanceModifier.fillMaxWidth().padding(horizontal = rowInset))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    context: Context,
    snapshot: WidgetOverviewSnapshot,
    tokens: WidgetThemeTokens,
    more: Int,
    newMore: Int
) {
    val scale = context.resources.configuration.fontScale
    val narrow = LocalSize.current.width < 280.dp || scale > 1.25f
    val paused = snapshot.listenerStatus == ListenerStatus.DISCONNECTED
    val hasNew = snapshot.totalNewCount > 0
    val title = when {
        paused -> "Paused"
        hasNew -> "${formatCount(snapshot.totalNewCount)} new"
        else -> "Caught up"
    }
    val subtitle = when {
        paused -> "Check access"
        more > 0 && newMore > 0 && !narrow -> "$more more · $newMore new"
        more > 0 -> "$more more"
        hasNew && snapshot.globalAckWallTimeMs > 0L -> "Since ${formatTime(context, snapshot.globalAckWallTimeMs)}"
        else -> "${snapshot.totalCount} saved"
    }
    val spoken = buildString {
        append("Open inbox. $title. ${snapshot.totalCount} saved.")
        if (more > 0) append(" $more more notifications, $newMore new.")
        if (paused) append(" Updates paused. Check notification access.")
    }
    val white = ColorProvider(Color.White)
    val accent = ColorProvider(widgetAccent(tokens.monochrome))
    val header = if (tokens.monochrome) R.drawable.widget_header_mono else R.drawable.widget_header
    Row(
        GlanceModifier.fillMaxWidth().background(ImageProvider(header)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.defaultWeight().height(WidgetRowFit.TARGET.dp)
                .semantics { contentDescription = spoken }
                .clickable(actionStartActivity(openApp(context)))
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!narrow) {
                Image(ImageProvider(widgetOwl(tokens.monochrome, !hasNew)), null, GlanceModifier.size(32.dp))
                Spacer(GlanceModifier.width(8.dp))
            }
            Column(GlanceModifier.defaultWeight()) {
                Text(title, style = style(white, if (narrow) 16 else 18, FontWeight.Bold), maxLines = 1)
                if (scale <= 1.1f) Text(subtitle, style = style(white, 12), maxLines = 1)
            }
        }
        if (hasNew) {
            val target = GlanceModifier.height(WidgetRowFit.TARGET.dp).padding(end = 6.dp)
            Box(
                modifier = (if (narrow) target.width(54.dp) else target)
                    .semantics {
                        contentDescription = "Caught up. Clears ${snapshot.totalNewCount} new markers, keeps notifications"
                    }
                    .clickable(actionRunCallback<CaughtUpActionCallback>()),
                contentAlignment = Alignment.Center
            ) {
                val pill = GlanceModifier
                    .height(if (scale > 1.25f) 44.dp else 34.dp)
                    .background(ImageProvider(R.drawable.widget_action))
                Box(
                    modifier = if (narrow) pill.width(40.dp) else pill.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (narrow) "✓" else "Caught up",
                        style = style(accent, if (narrow) 16 else 13, FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    context: Context,
    row: CategoryRowModel,
    tokens: WidgetThemeTokens,
    fit: WidgetRowFit,
    modifier: GlanceModifier
) {
    val scale = context.resources.configuration.fontScale
    val narrow = LocalSize.current.width < 280.dp
    val previews = if (fit.showPreview) row.previewLines.take(if (fit.extraLines > 0) 2 else 1) else emptyList()
    val spoken = buildString {
        append("${row.category.displayName}. ${row.totalCount} saved")
        if (row.hasNew) append(", ${row.newCount} new")
        previews.filter { it.isNotBlank() }.forEach { append(". $it") }
    }
    val grid = fit.columns == 2
    val showIcon = if (grid) row.totalCount < 100 else !narrow || scale <= 1f
    Row(
        modifier = modifier.height(fit.height.dp)
            .semantics { contentDescription = spoken }
            .clickable(actionStartActivity(openApp(context, row))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showIcon) {
            Image(
                provider = ImageProvider(row.category.iconRes(tokens.monochrome)),
                contentDescription = null,
                modifier = GlanceModifier.size(if (grid) 18.dp else if (narrow) 22.dp else 30.dp)
            )
            Spacer(GlanceModifier.width(if (grid) 5.dp else 8.dp))
        }
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = row.category.displayName,
                style = style(tokens.label, if (grid) 12 else 14, if (row.hasNew) FontWeight.Bold else FontWeight.Medium),
                maxLines = 1
            )
            previews.forEach { line ->
                Text(line, style = style(tokens.secondaryLabel, 13), maxLines = 1, modifier = GlanceModifier.fillMaxWidth())
            }
        }
        Spacer(GlanceModifier.width(if (grid) 3.dp else 6.dp))
        if (row.hasNew) {
            Box(
                modifier = GlanceModifier
                    .background(ImageProvider(tokens.pill))
                    .padding(horizontal = if (grid) 6.dp else 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+${formatCount(row.newCount)}", style = style(tokens.onTint, 12, FontWeight.Bold), maxLines = 1)
            }
        } else {
            Text(formatCount(row.totalCount), style = style(tokens.secondaryLabel, 13), maxLines = 1)
        }
    }
}

@Composable
private fun Message(context: Context, tokens: WidgetThemeTokens, title: String, body: String) {
    Column(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(openApp(context))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, style = style(tokens.label, 16, FontWeight.Bold), maxLines = 2)
        Text(text = body, style = style(tokens.secondaryLabel, 13), maxLines = 1)
    }
}

private fun formatCount(count: Int): String = if (count > 999) "${count / 1000}k" else count.toString()

private fun formatTime(context: Context, epochMs: Long): String {
    val formatter = if (DateUtils.isToday(epochMs)) DateFormat.getTimeFormat(context) else DateFormat.getDateFormat(context)
    return formatter.format(Date(epochMs))
}
