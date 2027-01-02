package io.github.ramenagii.notiglance.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType

private val OwlWhite = Color(0xFFF9FAFE)
private val OwlNavy = Color(0xFF374163)
private val OwlSky = Color(0xFFD1E0FD)
private val OwlAmber = Color(0xFFFFDB85)

/** Headline count with the owl from the logo: awake while something is new, asleep once caught up. */
@Composable
fun InboxHero(newCount: Int, detail: String, modifier: Modifier = Modifier) {
    val c = Apple.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(c.heroTop, c.heroBottom)), RoundedCornerShape(34.dp))
            .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            AnimatedContent(
                targetState = newCount,
                transitionSpec = {
                    val up = if (targetState >= initialState) 1 else -1
                    (fadeIn(tween(200)) + slideInVertically(appleSpring()) { it * up / 2 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically(appleSpring()) { -it * up / 2 })
                },
                label = "heroCount"
            ) { count ->
                Text(if (count > 0) "$count new" else "All caught up", style = AppleType.largeTitle, color = Color.White)
            }
            Text(detail, style = AppleType.subhead, color = Color.White)
        }
        val owlSize = if (LocalDensity.current.fontScale > 1.2f) 56.dp else 80.dp
        Owl(awake = newCount > 0, blinkKey = newCount, modifier = Modifier.padding(start = 12.dp).size(owlSize))
    }
}

/** Same shape as glance_mark.png, drawn here so the eyes can close. */
@Composable
private fun Owl(awake: Boolean, blinkKey: Any, modifier: Modifier = Modifier) {
    val head = remember { PathParser().parsePathString("M197,468C190,420 190,360 197,330C205,285 240,270 275,285C315,298 350,332 384,334Q525,302 669,334C700,332 745,290 790,283C835,280 850,320 855,360C857,400 855,430 852,468C870,505 876,545 876,585C876,755 720,888 526,888C330,888 175,755 175,585C175,545 182,505 197,468Z").toPath() }
    val chest = remember { PathParser().parsePathString("M181,560C205,655 290,715 385,724C440,726 490,742 526,766C562,742 612,726 668,724C760,715 850,655 869,560Q876,565 876,585C876,755 720,888 526,888C330,888 175,755 175,585Q176,565 181,560Z").toPath() }
    val beak = remember { PathParser().parsePathString("M511,598Q526,587 541,598L572,630Q584,644 573,660L543,696Q526,710 509,696L479,660Q468,644 480,630Z").toPath() }
    val eyes = remember { Animatable(if (awake) 1f else 0f) }
    LaunchedEffect(awake, blinkKey) {
        if (awake) {
            // One blink whenever the count changes
            eyes.animateTo(0f, tween(90))
            eyes.animateTo(1f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = 500f))
        } else {
            eyes.animateTo(0f, tween(260))
        }
    }
    val mono = Apple.colors.isMono
    val navy = if (mono) Color(0xFF1A1A1A) else OwlNavy
    val sky = if (mono) Color(0xFFD0D0D0) else OwlSky
    val amber = if (mono) Color(0xFF8C8C8C) else OwlAmber
    Canvas(modifier) {
        val unit = size.width / 800f
        withTransform({
            scale(unit, unit, Offset.Zero)
            translate(-165f, -110f)
        }) {
            val open = eyes.value
            // The rays from the logo appear while something is new.
            if (open > 0.15f) {
                val rays = sky.copy(alpha = open.coerceIn(0f, 1f))
                drawLine(rays, Offset(815f, 160f), Offset(799f, 218f), 54f, StrokeCap.Round)
                drawLine(rays, Offset(911f, 220f), Offset(871f, 256f), 54f, StrokeCap.Round)
            }
            drawPath(head, OwlWhite)
            drawPath(chest, sky)
            for (x in floatArrayOf(383f, 672f)) {
                if (open > 0.15f) {
                    drawOval(navy, Offset(x - 85f, 538f - 85f * open), Size(170f, 170f * open))
                    if (open > 0.8f) drawCircle(Color.White, 25f, Offset(x + 6f, 510f))
                } else {
                    drawArc(navy, 20f, 140f, false, Offset(x - 75f, 470f), Size(150f, 110f), style = Stroke(32f, cap = StrokeCap.Round))
                }
            }
            drawPath(beak, amber)
        }
    }
}
