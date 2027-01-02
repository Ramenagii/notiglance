package io.github.ramenagii.notiglance.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.ramenagii.notiglance.R
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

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
    val tile: Color,
    val segmentThumb: Color,
    val tint: Color,
    val onTint: Color,
    val buttonTop: Color,
    val buttonBottom: Color,
    val cardShadow: Color,
    val heroTop: Color,
    val heroBottom: Color,
    val toast: Color,
    val toastAction: Color,
    val red: Color,
    val glassFill: Color,
    val glassFallback: Color,
    val glassRimTop: Color,
    val glassRimBottom: Color,
    val isMono: Boolean = false
)

private val LightApple = AppleColors(
    isDark = false,
    background = Color(0xFFF3F7FF),
    cell = Color(0xFFFFFFFF),
    cellPressed = Color(0xFFEAF0FF),
    label = Color(0xFF2E3857),
    secondaryLabel = Color(0xFF606784),
    separator = Color(0x144A74EE),
    fill = Color(0xFFE6EDFE),
    tile = Color(0xFFE4EDFF),
    segmentThumb = Color(0xFFFFFFFF),
    tint = Color(0xFF315BDD),
    onTint = Color(0xFFFFFFFF),
    buttonTop = Color(0xFF4067DF),
    buttonBottom = Color(0xFF3053CD),
    cardShadow = Color(0x524A74EE),
    heroTop = Color(0xFF4067DF),
    heroBottom = Color(0xFF304FC2),
    toast = Color(0xFF2E3857),
    toastAction = Color(0xFFA9C3FD),
    red = Color(0xFFB71D34),
    glassFill = Color(0xE8FFFFFF),
    glassFallback = Color(0xF5FFFFFF),
    glassRimTop = Color(0xE6FFFFFF),
    glassRimBottom = Color(0x243C3C43)
)

private val DarkApple = AppleColors(
    isDark = true,
    background = Color(0xFF0F1326),
    cell = Color(0xFF1B2140),
    cellPressed = Color(0xFF2A3360),
    label = Color(0xFFF4F6FF),
    secondaryLabel = Color(0xFFA3ABC9),
    separator = Color(0x33A9C3FD),
    fill = Color(0xFF28305A),
    tile = Color(0xFF222A50),
    segmentThumb = Color(0xFF1B2140),
    tint = Color(0xFF8DACFE),
    onTint = Color(0xFF121A38),
    buttonTop = Color(0xFF9DB8FF),
    buttonBottom = Color(0xFF7FA2FC),
    cardShadow = Color.Transparent,
    heroTop = Color(0xFF344FAB),
    heroBottom = Color(0xFF23367F),
    toast = Color(0xFF3A4472),
    toastAction = Color(0xFFA9C3FD),
    red = Color(0xFFFF827A),
    glassFill = Color(0xED252C50),
    glassFallback = Color(0xF5252C50),
    glassRimTop = Color(0x4DFFFFFF),
    glassRimBottom = Color(0x14FFFFFF)
)

/** Black and white. Red stays, but only on Delete and other actions that lose data. */
private val LightMono = LightApple.copy(
    background = Color(0xFFF4F4F4),
    cellPressed = Color(0xFFEDEDED),
    label = Color(0xFF0A0A0A),
    secondaryLabel = Color(0xFF5E5E5E),
    separator = Color(0x14000000),
    fill = Color(0xFFDADADA),
    tile = Color(0xFFE7E7E7),
    tint = Color(0xFF0A0A0A),
    buttonTop = Color(0xFF2B2B2B),
    buttonBottom = Color(0xFF0A0A0A),
    cardShadow = Color(0x33000000),
    heroTop = Color(0xFF2B2B2B),
    heroBottom = Color(0xFF0A0A0A),
    toast = Color(0xFF1C1C1C),
    toastAction = Color.White,
    isMono = true
)

private val DarkMono = DarkApple.copy(
    background = Color.Black,
    cell = Color(0xFF161616),
    cellPressed = Color(0xFF262626),
    label = Color.White,
    secondaryLabel = Color(0xFFA6A6A6),
    separator = Color(0x29FFFFFF),
    fill = Color(0xFF3A3A3A),
    tile = Color(0xFF242424),
    segmentThumb = Color(0xFF161616),
    tint = Color.White,
    onTint = Color.Black,
    buttonTop = Color.White,
    buttonBottom = Color(0xFFE2E2E2),
    heroTop = Color(0xFF2E2E2E),
    heroBottom = Color(0xFF1A1A1A),
    toast = Color(0xFF333333),
    toastAction = Color.White,
    glassFill = Color(0xED242424),
    glassFallback = Color(0xF5242424),
    isMono = true
)

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Nunito, bundled so the app stays offline. Its round strokes match the NotiGlance wordmark. */
@OptIn(ExperimentalTextApi::class)
private val Rounded = FontFamily(
    listOf(400, 500, 600, 700, 800).map {
        Font(R.font.nunito, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)


object AppleType {
    private fun style(size: Int, line: Int, weight: Int, tracking: Float = 0f) = TextStyle(
        fontFamily = Rounded, fontSize = size.sp, lineHeight = line.sp,
        fontWeight = FontWeight(weight), letterSpacing = tracking.sp
    )

    val largeTitle = style(34, 41, 800, -0.4f)
    val title = style(23, 29, 800, -0.2f)
    val headline = style(17, 22, 700)
    val body = style(17, 23, 500)
    val subhead = style(15, 20, 500)
    val footnote = style(13, 18, 500)
}

/**
 * Replaces the Material ripple, whose RenderThread animation crashes with "Cannot start this animator
 * on a detached view" when MainActivity uses software rendering on low-RAM phones.
 */
private object PressTint : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressTintNode(interactionSource)
    override fun hashCode() = 1
    override fun equals(other: Any?) = other === this
}

private class PressTintNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var pressed = false

    override fun onDetach() {
        pressed = false
    }

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    else -> return@collect
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed) drawRect(Color(0x1F808890))
    }
}

private val LocalAppleColors = staticCompositionLocalOf { LightApple }

object Apple {
    val colors: AppleColors
        @Composable @ReadOnlyComposable get() = LocalAppleColors.current

    /** Drains the color from artwork and app icons in black and white. */
    val artFilter: ColorFilter?
        @Composable @ReadOnlyComposable get() = if (colors.isMono) Grayscale else null
}

internal fun appColors(darkTheme: Boolean, monochrome: Boolean): AppleColors = when {
    monochrome -> if (darkTheme) DarkMono else LightMono
    else -> if (darkTheme) DarkApple else LightApple
}

@Composable
fun NotiGlanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    monochrome: Boolean = false,
    content: @Composable () -> Unit
) {
    val c = appColors(darkTheme, monochrome)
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
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalIndication provides PressTint, content = content)
        }
    }
}
