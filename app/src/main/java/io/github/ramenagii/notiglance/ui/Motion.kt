package io.github.ramenagii.notiglance.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** False when the user turned animations off in Android's accessibility or developer settings. */
@Composable
fun rememberMotionEnabled(): Boolean = remember { ValueAnimator.areAnimatorsEnabled() }

private const val STAGGER_MS = 45L
private const val MAX_STAGGERED = 8

/** Lets a page's first items rise into place once. Items scrolled in later appear at rest. */
class Entrance internal constructor(private val played: MutableState<Boolean>, private val motion: Boolean) {
    internal val active get() = motion && !played.value
    internal fun finish() { played.value = true }
}

/** Plays again when [key] changes, but not after rotation or when returning to the page. */
@Composable
fun rememberEntrance(key: Any? = Unit, ready: Boolean = true): Entrance {
    val played = rememberSaveable(key) { mutableStateOf(false) }
    val motion = rememberMotionEnabled()
    val entrance = remember(played, motion) { Entrance(played, motion) }
    LaunchedEffect(entrance, ready) {
        if (ready) {
            delay(STAGGER_MS * MAX_STAGGERED + 200L)
            entrance.finish()
        }
    }
    return entrance
}

@Composable
fun Modifier.entrance(entrance: Entrance, index: Int): Modifier {
    val progress = remember(entrance) { Animatable(if (entrance.active && index < MAX_STAGGERED) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            delay(index * STAGGER_MS)
            progress.animateTo(1f, appleSpring())
        }
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 20.dp.toPx()
    }
}
