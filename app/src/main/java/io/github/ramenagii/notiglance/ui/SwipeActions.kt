package io.github.ramenagii.notiglance.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ramenagii.notiglance.AppContainer
import io.github.ramenagii.notiglance.R
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// ---- Undo -----------------------------------------------------------------------------------

/** Quick swipes of the same kind collect into one message, so Undo restores all of them. */
data class UndoMessage(val verb: String, val undos: List<suspend () -> Unit>) {
    val text get() = if (undos.size == 1) verb else "${undos.size} ${verb.lowercase()}"
}

/** Archive and delete for saved items. Runs in the app scope so leaving a page can't cancel the work. */
class ItemActions(private val container: AppContainer) {
    // Looked up on first use: creating this must not open storage during onboarding.
    private val repository get() = container.repository

    var message by mutableStateOf<UndoMessage?>(null)
        private set

    // afterMs lets a swiped row finish closing before the list drops it.
    fun archive(item: NotificationItem, afterMs: Long = 0L) = act(afterMs) {
        if (repository.archiveItem(item)) {
            offerUndo("Archived") { repository.unarchiveItem(item.notificationKey, item.isPinned) }
        }
    }

    fun unarchive(item: NotificationItem, afterMs: Long = 0L) = act(afterMs) {
        if (repository.unarchiveItem(item.notificationKey)) {
            offerUndo("Moved to inbox") { repository.archiveItem(item) }
        }
    }

    fun delete(item: NotificationItem, afterMs: Long = 0L) = act(afterMs) {
        repository.deleteItem(item)?.let { deleted -> offerUndo("Deleted") { repository.undoDelete(deleted) } }
    }

    fun undo() {
        val undos = message?.undos ?: return
        message = null
        act { undos.asReversed().forEach { it() } }
    }

    fun dismiss(shown: UndoMessage) {
        if (message === shown) message = null
    }

    private fun act(afterMs: Long = 0L, block: suspend () -> Unit) {
        container.appScope.launch {
            delay(afterMs)
            block()
            container.widgetRefresher.refreshImmediate()
        }
    }

    @Synchronized
    private fun offerUndo(verb: String, undo: suspend () -> Unit) {
        val earlier = message?.takeIf { it.verb == verb }?.undos.orEmpty()
        message = UndoMessage(verb, earlier + undo)
    }
}

@Composable
fun UndoBar(actions: ItemActions, modifier: Modifier = Modifier) {
    val c = Apple.colors
    val message = actions.message
    // Keeps the text while the bar leaves the screen.
    var shown by remember { mutableStateOf(message) }
    if (message != null) shown = message
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(message) {
        if (message != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5_000L, containsText = true, containsControls = true) ?: 5_000L)
            actions.dismiss(message)
        }
    }
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = fadeIn(tween(160)) + slideInVertically(appleSpring()) { it },
        exit = fadeOut(tween(140)) + slideOutVertically(appleSpring()) { it / 2 }
    ) {
        Row(
            Modifier
                .widthIn(max = 420.dp)
                .shadow(8.dp, CircleShape)
                .background(c.toast, CircleShape)
                .padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                shown?.text.orEmpty(), style = AppleType.subhead, color = Color.White,
                modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite }
            )
            PressableBox(actions::undo, Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp)) {
                Text("Undo", style = AppleType.subhead.copy(fontWeight = FontWeight.Bold), color = c.toastAction)
            }
        }
    }
}

// ---- Swipe ----------------------------------------------------------------------------------

/** How long a row takes to slide away and close up. */
const val SWIPE_EXIT_MS = 300L

class SwipeAction(
    val label: String,
    @param:DrawableRes val icon: Int,
    val color: Color,
    val onColor: Color,
    val onCommit: () -> Unit
)

/**
 * Follows the finger, ticks when letting go would act, then slides the row out and closes the gap.
 * If the row is still listed afterwards (a new message arrived mid-swipe) it opens up again.
 */
@Composable
fun SwipeRow(
    right: SwipeAction,
    left: SwipeAction,
    modifier: Modifier = Modifier,
    onHintShown: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val c = Apple.colors
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val flingVelocity = with(LocalDensity.current) { 900.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val openness = remember { Animatable(1f) }
    var width by remember { mutableIntStateOf(0) }
    var committed by remember { mutableStateOf(false) }
    val currentRight by rememberUpdatedState(right)
    val currentLeft by rememberUpdatedState(left)
    val armed by remember { derivedStateOf { width > 0 && abs(offset.value) > width * 0.35f } }
    val revealed by remember { derivedStateOf { offset.value != 0f } }
    val toRight by remember { derivedStateOf { offset.value > 0f } }

    LaunchedEffect(armed) {
        if (armed && !committed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    }

    // Once ever, the first row slides aside to show that something is behind it.
    if (onHintShown != null) {
        val motion = rememberMotionEnabled()
        val reveal = with(LocalDensity.current) { 84.dp.toPx() }
        LaunchedEffect(Unit) {
            delay(900)
            try {
                if (motion) {
                    offset.animateTo(reveal, appleSpring())
                    delay(450)
                    offset.animateTo(0f, appleSpring())
                }
            } finally {
                onHintShown()
            }
        }
    }

    val drag = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-width.toFloat(), width.toFloat())) }
    }
    Box(
        modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height * openness.value).roundToInt()) { placeable.place(0, 0) }
            }
            // Only clip while the row closes up, so the card keeps its soft shadow.
            .graphicsLayer { clip = openness.value < 1f }
            .padding(bottom = 10.dp)
            .card()
            .onSizeChanged { width = it.width }
            .draggable(
                state = drag,
                orientation = Orientation.Horizontal,
                enabled = !committed,
                onDragStopped = { velocity ->
                    scope.launch {
                        val x = offset.value
                        val flung = abs(velocity) > flingVelocity && velocity * x > 0f && abs(x) > width * 0.1f
                        val reversed = abs(velocity) > flingVelocity && velocity * x < 0f
                        if (width == 0 || reversed || !(armed || flung)) {
                            offset.animateTo(0f, appleSpring(), velocity)
                            return@launch
                        }
                        committed = true
                        (if (x > 0f) currentRight else currentLeft).onCommit()
                        offset.animateTo(if (x > 0f) width.toFloat() else -width.toFloat(), tween(150))
                        openness.animateTo(0f, tween(150))
                        delay(900)
                        openness.snapTo(1f)
                        offset.animateTo(0f, appleSpring())
                        committed = false
                    }
                }
            )
    ) {
        if (revealed) {
            val action = if (toRight) right else left
            val background by animateColorAsState(if (armed) action.color else c.fill, tween(140), label = "swipeColor")
            val foreground by animateColorAsState(if (armed) action.onColor else c.secondaryLabel, tween(140), label = "swipeIcon")
            val scale by animateFloatAsState(
                if (armed) 1.12f else 0.85f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 600f), label = "swipeScale"
            )
            Box(
                Modifier.matchParentSize().background(c.background).background(background).padding(horizontal = 24.dp),
                contentAlignment = if (toRight) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
            ) {
                Column(
                    Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(ImageVector.vectorResource(action.icon), null, tint = foreground, modifier = Modifier.size(24.dp))
                    Text(action.label, style = AppleType.footnote.copy(fontWeight = FontWeight.SemiBold), color = foreground)
                }
            }
        }
        Box(Modifier.graphicsLayer { translationX = offset.value; shape = CardShape; clip = true }.background(c.cell)) { content() }
    }
}

@Composable
fun archiveAction(onCommit: () -> Unit) =
    SwipeAction("Archive", R.drawable.ic_archive, Apple.colors.tint, Apple.colors.onTint, onCommit)

@Composable
fun unarchiveAction(onCommit: () -> Unit) =
    SwipeAction("Inbox", R.drawable.ic_unarchive, Apple.colors.tint, Apple.colors.onTint, onCommit)

@Composable
fun deleteAction(onCommit: () -> Unit) =
    SwipeAction("Delete", R.drawable.ic_trash, Apple.colors.red, if (Apple.colors.isDark) Color.Black else Color.White, onCommit)
