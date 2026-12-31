package io.github.ramenagii.notiglance.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import io.github.ramenagii.notiglance.widget.DarkWidgetPalette
import io.github.ramenagii.notiglance.widget.LightWidgetPalette

data class WidgetPreviewRow(
    val category: CategoryId,
    val totalCount: Int,
    val newCount: Int,
    val previewLine: String
)

val DefaultDemoPreviewRows: List<WidgetPreviewRow> = listOf(
    WidgetPreviewRow(CategoryId.PEOPLE, 6, 5, "Anna, Josh · \"Dinner at 7?\""),
    WidgetPreviewRow(CategoryId.WORK, 4, 4, "Slack · Meeting moved to 3 PM"),
    WidgetPreviewRow(CategoryId.MONEY, 2, 2, "GCash · +₱2,500 from Josh"),
    WidgetPreviewRow(CategoryId.DELIVERIES, 3, 3, "Shopee · Arriving nearby")
)

/** The home screen widget drawn over a sample wallpaper, so its translucency is visible. */
@Composable
fun WidgetPreviewCard(
    themeMode: WidgetThemeMode,
    modifier: Modifier = Modifier,
    rows: List<WidgetPreviewRow> = DefaultDemoPreviewRows,
    isCaughtUp: Boolean = false,
    compact: Boolean = false,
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
    val totalNew = if (isCaughtUp) 0 else rows.sumOf { it.newCount }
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
                Modifier.fillMaxWidth().heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isCaughtUp) "Caught up" else "$totalNew new",
                    style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
                    color = label
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isCaughtUp) "${rows.sumOf { it.totalCount }} saved" else "since 9:15 AM",
                    style = TextStyle(fontSize = 12.sp),
                    color = secondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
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
                        PressableBox(onClick = onCaughtUpClick, modifier = pill) { pillText() }
                    } else {
                        Box(pill) { pillText() }
                    }
                }
            }
            (if (compact) rows.take(2) else rows).forEach { row ->
                val hasNew = !isCaughtUp && row.newCount > 0
                Row(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(8.dp)
                            .background(if (hasNew) palette.tint else Color.Transparent, CircleShape)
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
                        Text(
                            row.previewLine,
                            style = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
                            color = secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        if (hasNew) "${row.newCount} new" else "${row.totalCount}",
                        style = TextStyle(fontSize = 12.sp, lineHeight = 19.sp),
                        color = secondary
                    )
                }
            }
        }
    }
}
