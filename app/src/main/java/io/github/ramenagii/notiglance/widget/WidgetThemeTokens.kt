package io.github.ramenagii.notiglance.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider as DayNightColor
import androidx.glance.unit.ColorProvider
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode

/** Shared by the real widget and the in-app preview so the two can't drift apart. */
data class WidgetPalette(
    val rim: Color,
    val surface: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tint: Color,
    val onTint: Color
)

// Android can't blur the wallpaper behind a widget, so these stay fairly opaque to keep text readable.
val DarkWidgetPalette = WidgetPalette(
    rim = Color(0x33FFFFFF),
    surface = Color(0xD91C1C1E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0xFFC2C2C9),
    tint = Color(0xFF409CFF),
    onTint = Color(0xFF00172E)
)

val LightWidgetPalette = WidgetPalette(
    rim = Color(0x80FFFFFF),
    surface = Color(0xE6F7F7FA),
    label = Color(0xFF000000),
    secondaryLabel = Color(0xFF55555B),
    tint = Color(0xFF0069D9),
    onTint = Color(0xFFFFFFFF)
)

data class WidgetThemeTokens(
    val rim: ColorProvider,
    val surface: ColorProvider,
    val label: ColorProvider,
    val secondaryLabel: ColorProvider,
    val tint: ColorProvider,
    val onTint: ColorProvider
)

fun resolveWidgetThemeTokens(mode: WidgetThemeMode): WidgetThemeTokens {
    val day = if (mode == WidgetThemeMode.OBSIDIAN) DarkWidgetPalette else LightWidgetPalette
    val night = if (mode == WidgetThemeMode.CERAMIC) LightWidgetPalette else DarkWidgetPalette
    fun pick(select: (WidgetPalette) -> Color) = DayNightColor(day = select(day), night = select(night))
    return WidgetThemeTokens(
        rim = pick { it.rim },
        surface = pick { it.surface },
        label = pick { it.label },
        secondaryLabel = pick { it.secondaryLabel },
        tint = pick { it.tint },
        onTint = pick { it.onTint }
    )
}
