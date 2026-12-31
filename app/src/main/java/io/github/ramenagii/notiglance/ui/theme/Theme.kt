package io.github.ramenagii.notiglance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** iOS-style semantic colors. One tint only: color means "new" or "tappable", never decoration. */
@Immutable
data class AppleColors(
    val isDark: Boolean,
    val background: Color,
    val cell: Color,
    val cellPressed: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    val fill: Color,
    val segmentThumb: Color,
    val tint: Color,
    val onTint: Color,
    val green: Color,
    val red: Color,
    val glassFill: Color,
    val glassFallback: Color,
    val glassRimTop: Color,
    val glassRimBottom: Color
)

private val LightApple = AppleColors(
    isDark = false,
    background = Color(0xFFF2F2F7),
    cell = Color(0xFFFFFFFF),
    cellPressed = Color(0xFFE5E5EA),
    label = Color(0xFF000000),
    secondaryLabel = Color(0xFF66666B),
    separator = Color(0x333C3C43),
    fill = Color(0x1F767680),
    segmentThumb = Color(0xFFFFFFFF),
    tint = Color(0xFF0069D9),
    onTint = Color(0xFFFFFFFF),
    green = Color(0xFF34C759),
    red = Color(0xFFD70015),
    glassFill = Color(0x99FFFFFF),
    glassFallback = Color(0xF5FFFFFF),
    glassRimTop = Color(0xE6FFFFFF),
    glassRimBottom = Color(0x243C3C43)
)

private val DarkApple = AppleColors(
    isDark = true,
    background = Color(0xFF000000),
    cell = Color(0xFF1C1C1E),
    cellPressed = Color(0xFF3A3A3C),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0xFF9D9DA5),
    separator = Color(0x99545458),
    fill = Color(0x3D767680),
    segmentThumb = Color(0xFF636366),
    tint = Color(0xFF409CFF),
    onTint = Color(0xFF00172E),
    green = Color(0xFF30D158),
    red = Color(0xFFFF6961),
    glassFill = Color(0x8C2C2C2E),
    glassFallback = Color(0xF52C2C2E),
    glassRimTop = Color(0x4DFFFFFF),
    glassRimBottom = Color(0x14FFFFFF)
)

/** iOS text styles on the system font. Tracking tightens as size grows. */
object AppleType {
    val largeTitle = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp)
    val title = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
    val headline = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp)
    val subhead = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp)
    val footnote = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
}

private val LocalAppleColors = staticCompositionLocalOf { LightApple }

object Apple {
    val colors: AppleColors
        @Composable @ReadOnlyComposable get() = LocalAppleColors.current
}

@Composable
fun NotiGlanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val c = if (darkTheme) DarkApple else LightApple
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.tint, onPrimary = c.onTint, background = c.background, onBackground = c.label,
            surface = c.cell, onSurface = c.label, onSurfaceVariant = c.secondaryLabel, error = c.red
        )
    } else {
        lightColorScheme(
            primary = c.tint, onPrimary = c.onTint, background = c.background, onBackground = c.label,
            surface = c.cell, onSurface = c.label, onSurfaceVariant = c.secondaryLabel, error = c.red
        )
    }
    CompositionLocalProvider(LocalAppleColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
