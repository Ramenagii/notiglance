package io.github.ramenagii.notiglance.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import io.github.ramenagii.notiglance.widget.widgetIconRes
import io.github.ramenagii.notiglance.widget.DarkWidgetPalette
import io.github.ramenagii.notiglance.widget.LightWidgetPalette

data class WidgetPreviewRow(
    val category: CategoryId,
    val totalCount: Int,
    val newCount: Int,
    val previewLine: String
)

internal val demoAlerts = linkedMapOf(
    CategoryId.PEOPLE to listOf("Anna · Dinner at 7?", "Josh · I’ll book a table", "Sam · Sent a photo", "Lea · See you there"),
    CategoryId.WORK to listOf("Slack · Meeting moved to 3 PM", "Gmail · Project notes", "Teams · New invitation"),
    CategoryId.MONEY to listOf("GCash · +₱2,500 from Josh", "Maya · Payment received"),
    CategoryId.DELIVERIES to listOf("Shopee · Arriving nearby", "Grab · Order confirmed", "Lazada · Parcel shipped")
)

val DefaultDemoPreviewRows = demoAlerts.map { (category, messages) ->
    WidgetPreviewRow(category, messages.size, messages.size, messages.first())
}

/** The home screen widget drawn over a sample wallpaper, so its translucency is visible. */
@Composable
fun WidgetPreviewCard(
    themeMode: WidgetThemeMode,
    modifier: Modifier = Modifier,
    rows: List<WidgetPreviewRow> = DefaultDemoPreviewRows,
    isCaughtUp: Boolean = false,
    compact: Boolean = false,
    hidePreviews: Boolean = false,
    onCaughtUpClick: (() -> Unit)? = null
) {
    val dark = when (themeMode) {
        WidgetThemeMode.OBSIDIAN -> true
        WidgetThemeMode.CERAMIC -> false
        WidgetThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (dark) DarkWidgetPalette else LightWidgetPalette
    val surface by animateColorAsState(palette.surface, appleSpring(), label = "surface")
    val label by animateColorAsState(palette.label, appleSpring(), label = "label")
    val secondary by animateColorAsState(palette.secondaryLabel, appleSpring(), label = "secondary")
    val visibleRows = if (compact) rows.take(2) else rows
    val totalNew = if (isCaughtUp) 0 else visibleRows.sumOf { it.newCount }
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF1F6F8B), Color(0xFF4FA3A5), Color(0xFFE3B587)))
            )
            .padding(16.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(surface)
                .border(1.dp, palette.rim, shape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isCaughtUp) "Caught up" else "$totalNew new",
                        style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        color = label
                    )
                    Text(
                        "${visibleRows.sumOf { it.totalCount }} saved",
                        style = TextStyle(fontSize = 12.sp),
                        color = secondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (!isCaughtUp) {
                    val pill = Modifier
                        .clip(CircleShape)
                        .background(palette.tint)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                    val pillText: @Composable () -> Unit = {
                        Text(
                            "Caught up",
                            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = palette.onTint
                        )
                    }
                    if (onCaughtUpClick != null) {
                        PressableBox(onClick = onCaughtUpClick, modifier = Modifier.heightIn(min = 48.dp)) {
                            Box(pill) { pillText() }
                        }
                    } else {
                        Box(pill) { pillText() }
                    }
                }
            }
            visibleRows.forEach { row ->
                val hasNew = !isCaughtUp && row.newCount > 0
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(row.category.widgetIconRes),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            row.category.displayName,
                            style = TextStyle(
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = if (hasNew) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = label
                        )
                        if (!hidePreviews) Text(
                            row.previewLine,
                            style = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
                            color = secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (hasNew) "+${row.newCount}" else row.totalCount.toString(),
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (hasNew) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (hasNew) palette.onTint else secondary,
                        modifier = if (hasNew) Modifier
                            .background(palette.tint, CircleShape)
                            .padding(horizontal = 6.dp) else Modifier
                    )
                }
            }
        }
    }
}
