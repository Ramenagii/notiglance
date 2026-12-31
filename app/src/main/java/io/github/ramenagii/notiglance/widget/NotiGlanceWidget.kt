package io.github.ramenagii.notiglance.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ColorFilter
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
import io.github.ramenagii.notiglance.R
import io.github.ramenagii.notiglance.domain.model.CategoryRowModel
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.model.WidgetOverviewSnapshot
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass
import io.github.ramenagii.notiglance.service.NotiGlanceNotificationListenerService
import io.github.ramenagii.notiglance.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotiGlanceWidget : GlanceAppWidget() {

    companion object {
        private val SIZES = listOf(110, 160, 210, 260, 310, 360).map { DpSize(180.dp, it.dp) }.toSet()

        fun sizeClassFor(size: DpSize): WidgetSizeClass = when {
            size.height < 170.dp -> WidgetSizeClass.COMPACT
            size.height < 290.dp -> WidgetSizeClass.STANDARD
            else -> WidgetSizeClass.EXPANDED
        }
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as NotiGlanceApplication
        val settings = app.container.settingsStore.getCurrent()
        val accessGranted = NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context)
        val effectiveStatus = if (!accessGranted) {
            ListenerStatus.PERMISSION_MISSING
        } else {
            app.container.repository.listenerStatus.value
        }

        val compactSnapshot = app.container.repository.buildWidgetSnapshot(
            sizeClass = WidgetSizeClass.COMPACT,
            listenerStatusOverride = effectiveStatus
        )
        val standardSnapshot = app.container.repository.buildWidgetSnapshot(
            sizeClass = WidgetSizeClass.STANDARD,
            listenerStatusOverride = effectiveStatus
        )
        val expandedSnapshot = app.container.repository.buildWidgetSnapshot(
            sizeClass = WidgetSizeClass.EXPANDED,
            listenerStatusOverride = effectiveStatus
        )

        provideContent {
            val size = LocalSize.current
            val sizeClass = sizeClassFor(size)
            val snapshot = when (sizeClass) {
                WidgetSizeClass.COMPACT -> compactSnapshot
                WidgetSizeClass.STANDARD -> standardSnapshot
                WidgetSizeClass.EXPANDED -> expandedSnapshot
            }
            WidgetSurface(
                context = context,
                snapshot = snapshot,
                tokens = resolveWidgetThemeTokens(settings.widgetThemeMode),
                heightDp = size.height.value,
                compact = sizeClass == WidgetSizeClass.COMPACT
            )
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
        modifier = GlanceModifier.fillMaxSize().background(tokens.rim).cornerRadius(24.dp).padding(1.dp)
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(tokens.surface)
                .cornerRadius(23.dp)
                .padding(horizontal = 14.dp, vertical = if (compact) 9.dp else 12.dp)
        ) {
            when {
                snapshot.listenerStatus == ListenerStatus.PERMISSION_MISSING ->
                    Message(context, tokens, "Notification access is off", "Tap to turn it on")

                snapshot.categories.isEmpty() ->
                    Message(context, tokens, "All clear", "No notifications saved")

                else -> {
                    Header(context, snapshot, tokens, compact)
                    Spacer(GlanceModifier.height(if (compact) 2.dp else 6.dp))
                    Rows(context, snapshot, tokens, heightDp, compact)
                }
            }
        }
    }
}

@Composable
private fun Rows(
    context: Context,
    snapshot: WidgetOverviewSnapshot,
    tokens: WidgetThemeTokens,
    heightDp: Float,
    compact: Boolean
) {
    val fit = WidgetRowFit.compute(
        heightDp = heightDp,
        categories = snapshot.categories.size,
        hasHiddenCategories = snapshot.overflowCount > 0,
        compact = compact,
        fontScale = context.resources.configuration.fontScale
    )
    val shown = snapshot.categories.take(fit.rows)
    val hidden = snapshot.categories.drop(fit.rows)
    val withSecondLine = shown.filter { it.previewLines.size > 1 }.take(fit.extraLines).map { it.category }

    shown.forEach { row ->
        CategoryRow(context, row, tokens, compact, row.category in withSecondLine)
    }
    if (fit.showOverflow) {
        val count = snapshot.overflowCount + hidden.sumOf { it.totalCount }
        val newCount = snapshot.overflowNewCount + hidden.sumOf { it.newCount }
        Text(
            text = if (newCount > 0) "$count more, $newCount new" else "$count more",
            style = style(tokens.secondaryLabel, 12),
            maxLines = 1,
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openApp(context)))
                .padding(start = 16.dp)
        )
    }
}

@Composable
private fun Header(context: Context, snapshot: WidgetOverviewSnapshot, tokens: WidgetThemeTokens, compact: Boolean) {
    val height = if (compact) 28.dp else 32.dp
    val hasNew = snapshot.totalNewCount > 0
    val ackTime = snapshot.globalAckWallTimeMs.takeIf { it > 0L }?.let(::formatTime)
    val meta = when {
        hasNew && ackTime != null -> "since $ackTime"
        hasNew -> ""
        else -> "${formatCount(snapshot.totalCount)} saved"
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(height),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openApp(context))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (hasNew) "${formatCount(snapshot.totalNewCount)} new" else "Caught up",
                style = style(tokens.label, 18, FontWeight.Bold),
                maxLines = 1
            )
            if (meta.isNotEmpty()) {
                Spacer(GlanceModifier.width(8.dp))
                Text(text = meta, style = style(tokens.secondaryLabel, 12), maxLines = 1)
            }
        }
        if (hasNew) {
            Box(
                modifier = GlanceModifier
                    .height(height)
                    // A drawable, because cornerRadius() is ignored before Android 12
                    .background(ImageProvider(R.drawable.widget_pill), colorFilter = ColorFilter.tint(tokens.tint))
                    .semantics {
                        contentDescription = "Caught up. Clears ${snapshot.totalNewCount} new markers, keeps notifications"
                    }
                    .clickable(actionRunCallback<CaughtUpActionCallback>())
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "Caught up", style = style(tokens.onTint, 13, FontWeight.Medium), maxLines = 1)
            }
        }
    }
}

@Composable
private fun CategoryRow(
    context: Context,
    row: CategoryRowModel,
    tokens: WidgetThemeTokens,
    compact: Boolean,
    showSecondLine: Boolean
) {
    val summary = row.previewLines.firstOrNull().orEmpty()
    val spoken = buildString {
        append("${row.category.displayName}: ${row.totalCount} saved")
        if (row.hasNew) append(", ${row.newCount} new")
        if (summary.isNotBlank()) append(". $summary")
    }
    val nameStyle = style(tokens.label, if (compact) 13 else 14, if (row.hasNew) FontWeight.Bold else FontWeight.Medium)

    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .semantics { contentDescription = spoken }
            .clickable(actionStartActivity(openApp(context, row)))
            .padding(vertical = if (compact) 1.dp else 2.dp)
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (row.hasNew) {
                Image(
                    provider = ImageProvider(R.drawable.widget_unread_dot),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(tokens.tint),
                    modifier = GlanceModifier.size(8.dp)
                )
            } else {
                Spacer(GlanceModifier.width(8.dp))
            }
            Spacer(GlanceModifier.width(8.dp))
            if (compact) {
                Text(text = row.category.displayName, style = nameStyle, maxLines = 1)
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = summary,
                    style = style(tokens.secondaryLabel, 13),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
            } else {
                Text(
                    text = row.category.displayName,
                    style = nameStyle,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = if (row.hasNew) "${formatCount(row.newCount)} new" else formatCount(row.totalCount),
                style = style(tokens.secondaryLabel, 12),
                maxLines = 1
            )
        }
        if (!compact) {
            row.previewLines.take(if (showSecondLine) 2 else 1).forEach { line ->
                Text(
                    text = line,
                    style = style(tokens.secondaryLabel, 13),
                    maxLines = 1,
                    modifier = GlanceModifier.fillMaxWidth().padding(start = 16.dp)
                )
            }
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
        Text(text = title, style = style(tokens.label, 16, FontWeight.Bold), maxLines = 1)
        Text(text = body, style = style(tokens.secondaryLabel, 13), maxLines = 1)
    }
}

private fun formatCount(count: Int): String = if (count > 999) "999+" else count.toString()

private fun formatTime(epochMs: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))
