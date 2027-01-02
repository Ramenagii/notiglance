package io.github.ramenagii.notiglance.widget

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider as DayNightColor
import androidx.glance.unit.ColorProvider
import io.github.ramenagii.notiglance.R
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
    surface = Color(0xE61B2140),
    label = Color(0xFFF4F6FF),
    secondaryLabel = Color(0xFFB4BBD6),
    tint = Color(0xFF8DACFE),
    onTint = Color(0xFF121A38)
)

val LightWidgetPalette = WidgetPalette(
    rim = Color(0x80FFFFFF),
    surface = Color(0xF2F9FAFE),
    label = Color(0xFF2E3857),
    secondaryLabel = Color(0xFF5C6482),
    tint = Color(0xFF345ACD),
    onTint = Color(0xFFFFFFFF)
)

val DarkMonoWidgetPalette = WidgetPalette(
    rim = Color(0x33FFFFFF),
    surface = Color(0xEB121212),
    label = Color.White,
    secondaryLabel = Color(0xFFB0B0B0),
    tint = Color.White,
    onTint = Color.Black
)

val LightMonoWidgetPalette = WidgetPalette(
    rim = Color(0x1A000000),
    surface = Color(0xF2FFFFFF),
    label = Color(0xFF0A0A0A),
    secondaryLabel = Color(0xFF555555),
    tint = Color(0xFF0A0A0A),
    onTint = Color.White
)

fun widgetPalette(dark: Boolean, monochrome: Boolean): WidgetPalette = when {
    monochrome -> if (dark) DarkMonoWidgetPalette else LightMonoWidgetPalette
    else -> if (dark) DarkWidgetPalette else LightWidgetPalette
}

data class WidgetThemeTokens(
    val monochrome: Boolean,
    @param:DrawableRes val surface: Int,
    @param:DrawableRes val pill: Int,
    val label: ColorProvider,
    val secondaryLabel: ColorProvider,
    val onTint: ColorProvider
)

fun resolveWidgetThemeTokens(mode: WidgetThemeMode, monochrome: Boolean = false): WidgetThemeTokens {
    val day = widgetPalette(dark = mode == WidgetThemeMode.OBSIDIAN, monochrome)
    val night = widgetPalette(dark = mode != WidgetThemeMode.CERAMIC, monochrome)
    fun pick(select: (WidgetPalette) -> Color) = DayNightColor(day = select(day), night = select(night))
    return WidgetThemeTokens(
        monochrome = monochrome,
        // Drawables, because Glance's cornerRadius leaves square corners before Android 12.
        surface = when (mode) {
            WidgetThemeMode.OBSIDIAN -> if (monochrome) R.drawable.mono_surface_dark else R.drawable.widget_surface_dark
            WidgetThemeMode.CERAMIC -> if (monochrome) R.drawable.mono_surface_light else R.drawable.widget_surface_light
            WidgetThemeMode.SYSTEM -> if (monochrome) R.drawable.mono_surface_auto else R.drawable.widget_preview_surface
        },
        pill = when (mode) {
            WidgetThemeMode.OBSIDIAN -> if (monochrome) R.drawable.mono_pill_dark else R.drawable.widget_pill_dark
            WidgetThemeMode.CERAMIC -> if (monochrome) R.drawable.mono_pill_light else R.drawable.widget_pill_light
            WidgetThemeMode.SYSTEM -> if (monochrome) R.drawable.mono_pill_auto else R.drawable.widget_pill
        },
        label = pick { it.label },
        secondaryLabel = pick { it.secondaryLabel },
        onTint = pick { it.onTint }
    )
}

internal fun widgetOwl(monochrome: Boolean, resting: Boolean) = when {
    monochrome && resting -> R.drawable.widget_owl_rest_mono
    monochrome -> R.drawable.widget_owl_mono
    resting -> R.drawable.widget_owl_rest
    else -> R.drawable.widget_owl
}

internal fun widgetAccent(monochrome: Boolean) =
    if (monochrome) Color(0xFF303030) else LightWidgetPalette.tint
