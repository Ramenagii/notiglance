package io.github.ramenagii.notiglance.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentResolver
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.ramenagii.notiglance.widget.NotiGlanceWidgetReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import io.github.ramenagii.notiglance.R
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType
import io.github.ramenagii.notiglance.widget.iconRes

private const val LAST_STEP = 2

private const val BLOCK_STAGGER_MS = 50
private const val BLOCK_RISE_MS = 260
private const val ENTRANCE_MS = 460 // room for five staggered blocks

@Composable
fun OnboardingScreen(
    accessGranted: Boolean,
    themeMode: @Composable () -> WidgetThemeMode,
    onSelectThemeMode: (WidgetThemeMode) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onPinWidget: () -> Unit,
    onFinish: () -> Unit
) {
    val c = Apple.colors
    var step by rememberSaveable { mutableIntStateOf(0) }
    var demoCaughtUp by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<CategoryId?>(null) }
    // Bit per step. Saved as soon as an entrance starts, so rotation and going back never replay it.
    var enteredSteps by rememberSaveable { mutableIntStateOf(0) }
    val motion = rememberOnboardingMotionEnabled()

    val fontScale = LocalDensity.current.fontScale
    val placement = if (step == LAST_STEP) rememberPlacement() else null
    val canPin = placement == Placement.AVAILABLE
    val hasWidget = placement == Placement.ADDED

    BackHandler(enabled = step > 0 || expanded != null) {
        if (step > 0) step-- else expanded = null
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(c.background).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Use the available viewport after system insets. On short screens scroll
        // the buttons with the examples so the final card remains unobstructed.
        val compact = maxHeight < 700.dp || fontScale > 1.35f
        val narrow = maxWidth < 360.dp || fontScale > 1.2f
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxSize()
                .then(if (compact) Modifier.verticalScroll(key(step) { rememberScrollState() }) else Modifier)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    TileIconButton(ImageVector.vectorResource(R.drawable.ic_back), "Back") { if (step > 0) step-- }
                    Spacer(Modifier.width(10.dp))
                } else {
                    val pop = rememberPop(motion && enteredSteps and 1 == 0)
                    Image(painterResource(R.drawable.glance_mark), null, colorFilter = Apple.artFilter, modifier = Modifier.size(40.dp).pop(pop))
                    Spacer(Modifier.width(10.dp))
                }
                if (step == 0) Box(Modifier.weight(1f)) {
                    Image(painterResource(R.drawable.glance_wordmark), "NotiGlance", colorFilter = Apple.artFilter, modifier = Modifier.height(32.dp))
                } else Text(
                    if (step == 1) "Privacy" else "Widget",
                    Modifier.weight(1f),
                    style = AppleType.headline,
                    color = c.label
                )
                StepProgress(step, motion)
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    when {
                        !motion -> EnterTransition.None togetherWith ExitTransition.None
                        // A first visit enters through its own staggered blocks.
                        enteredSteps and (1 shl targetState) == 0 -> EnterTransition.None togetherWith
                            (slideOutHorizontally(appleSpring()) { -it * dir / 5 } + fadeOut(tween(120)))
                        else -> (slideInHorizontally(appleSpring()) { it * dir / 5 } + fadeIn(appleSpring())) togetherWith
                            (slideOutHorizontally(appleSpring()) { -it * dir / 5 } + fadeOut(tween(160)))
                    }
                },
                modifier = Modifier.fillMaxWidth()
                    .then(if (compact) Modifier else Modifier.weight(1f).drawWithContent {
                        drawContent()
                        // Cards fade out above the button instead of being sliced off.
                        val fade = 32.dp.toPx()
                        drawRect(
                            Brush.verticalGradient(listOf(c.background.copy(alpha = 0f), c.background), size.height - fade, size.height),
                            topLeft = Offset(0f, size.height - fade)
                        )
                    }),
                label = "onboardingStep"
            ) { current ->
                val entrance = rememberStepEntrance(motion && enteredSteps and (1 shl current) == 0) {
                    enteredSteps = enteredSteps or (1 shl current)
                }
                Column(
                    Modifier.fillMaxWidth()
                        .then(if (compact) Modifier else Modifier.fillMaxHeight().verticalScroll(rememberScrollState()))
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    when (current) {
                        0 -> {
                            Row(Modifier.stepEntrance(entrance, 0), verticalAlignment = Alignment.CenterVertically) {
                                StepTitle("See what’s new", "Your alerts, grouped and shortened.", Modifier.weight(1f))
                                // Peeks in from the screen edge, past the page padding
                                Image(painterResource(R.drawable.glance_peek), null, colorFilter = Apple.artFilter, modifier =
                                    Modifier.offset(x = 20.dp).size(if (narrow) 68.dp else 97.dp, if (narrow) 80.dp else 110.dp))
                            }
                            DemoInbox(
                                demoCaughtUp, expanded, motion,
                                onExpand = { expanded = if (expanded == it) null else it },
                                onToggle = { demoCaughtUp = !demoCaughtUp },
                                modifier = Modifier.stepEntrance(entrance, 1)
                            )
                            Swap(demoCaughtUp, motion, Modifier.stepEntrance(entrance, 2)) { done ->
                                Feature(
                                    if (done) ImageVector.vectorResource(R.drawable.ic_check) else ImageVector.vectorResource(R.drawable.ic_touch),
                                    if (done) "Nothing deleted" else "Tap Caught up",
                                    if (done) "Your alerts stay saved. Tap Replay to reset."
                                    else "Clears new badges without deleting alerts."
                                )
                            }
                            Feature(
                                ImageVector.vectorResource(R.drawable.ic_archive), "Swipe in your inbox",
                                "Right to archive, left to delete. You can undo both.",
                                Modifier.stepEntrance(entrance, 3)
                            )
                        }
                        1 -> {
                            val pop = rememberPop(entrance.playing)
                            Image(
                                painterResource(R.drawable.glance_owl_shield),
                                contentDescription = null,
                                colorFilter = Apple.artFilter,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .height(76.dp)
                                    .pop(pop)
                            )
                            StepTitle(
                                if (accessGranted) "Access is on" else "Allow notification access",
                                "NotiGlance reads and saves each notification’s app, sender, text and time, even in the background.",
                                Modifier.stepEntrance(entrance, 1)
                            )
                            InsetGroup(Modifier.stepEntrance(entrance, 2)) {
                                Feature(ImageVector.vectorResource(R.drawable.ic_lock), "Stays on this phone",
                                    "No internet permission. No account.")
                                Separator()
                                Feature(ImageVector.vectorResource(R.drawable.ic_password), "Codes skipped",
                                    "Verification codes aren’t saved by default. Detection can miss some.")
                                Separator()
                                Feature(ImageVector.vectorResource(R.drawable.ic_bell), "Turn it off anytime",
                                    "Remove access in Android settings. Clear history in the app.")
                            }
                            if (!accessGranted) {
                                var showHelp by rememberSaveable { mutableStateOf(false) }
                                Column(Modifier.fillMaxWidth().stepEntrance(entrance, 3)) {
                                    SectionFooter("Turn on NotiGlance in settings, then come back.")
                                    PlainButton(
                                        if (showHelp) "Hide help" else "Can’t turn it on?",
                                        { showHelp = !showHelp }
                                    )
                                    AnimatedVisibility(showHelp, enter = expandIn(motion), exit = collapseOut(motion)) {
                                        SectionFooter("If you trust where you got this app, open App info › More › Allow restricted settings.")
                                    }
                                }
                            }
                        }
                        else -> {
                            val selectedThemeMode = themeMode()
                            StepTitle(
                                if (hasWidget) "Widget added" else "Pick a style",
                                if (accessGranted) "These alerts are samples. Auto follows your phone’s theme."
                                else "These alerts are samples. Yours appear once access is on.",
                                Modifier.stepEntrance(entrance, 0)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                WidgetPreviewCard(
                                    themeMode = selectedThemeMode,
                                    modifier = Modifier.stepEntrance(entrance, 1),
                                    isCaughtUp = demoCaughtUp,
                                    onCaughtUpClick = { demoCaughtUp = true }
                                )
                                ThemePicker(selectedThemeMode, motion, onSelectThemeMode, Modifier.stepEntrance(entrance, 2))
                            }
                            if (hasWidget) {
                                Feature(ImageVector.vectorResource(R.drawable.ic_check), "On your home screen",
                                    "Touch and hold it to resize. Change the style in Settings.",
                                    Modifier.stepEntrance(entrance, 3))
                            } else {
                                Feature(ImageVector.vectorResource(R.drawable.ic_widgets), "Add it yourself",
                                    "Touch and hold your home screen, tap Widgets, then drag NotiGlance into place.",
                                    Modifier.stepEntrance(entrance, 3))
                            }
                        }
                    }
                }
            }
            val askAccess = step == 1 && !accessGranted
            PrimaryButton(
                label = when {
                    askAccess -> "Open Android settings"
                    step == LAST_STEP && canPin -> "Add widget"
                    step == LAST_STEP -> "Open inbox"
                    else -> "Continue"
                },
                onClick = {
                    when {
                        askAccess -> onOpenNotificationAccess()
                        step == LAST_STEP && canPin -> onPinWidget()
                        step == LAST_STEP -> onFinish()
                        step < LAST_STEP -> step++
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    askAccess -> PlainButton("Not now", { step = LAST_STEP })
                    step == 1 -> PlainButton("Manage access", onOpenNotificationAccess)
                    step == LAST_STEP && canPin -> PlainButton("Open inbox", onFinish)
                    step == 0 -> PlainButton("Skip setup", onFinish)
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(
            title, style = AppleType.largeTitle.copy(fontSize = 30.sp, lineHeight = 36.sp, lineBreak = LineBreak.Heading),
            color = Apple.colors.label, modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(10.dp))
        Text(subtitle, style = AppleType.body, color = Apple.colors.secondaryLabel)
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    val c = Apple.colors
    Row(modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
        IconTile(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppleType.headline, color = c.label)
            Spacer(Modifier.height(4.dp))
            Text(body, style = AppleType.subhead, color = c.secondaryLabel)
        }
    }
}

private enum class Placement { AVAILABLE, MANUAL, ADDED }

// Read Android’s actual bindings after returning from the launcher. Request acceptance
// alone does not indicate that the user confirmed widget placement.
@Composable
private fun rememberPlacement(): Placement? {
    val context = LocalContext.current.applicationContext
    var generation by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { generation++ }
    val result by produceState<Placement?>(initialValue = null, key1 = generation) {
        value = withContext(Dispatchers.IO) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val receiver = ComponentName(context, NotiGlanceWidgetReceiver::class.java)
                when {
                    manager == null -> Placement.MANUAL
                    manager.getAppWidgetIds(receiver).isNotEmpty() -> Placement.ADDED
                    manager.isRequestPinAppWidgetSupported -> Placement.AVAILABLE
                    else -> Placement.MANUAL
                }
            } catch (_: RuntimeException) {
                Placement.MANUAL
            }
        }
    }
    return result
}

@Composable
private fun ThemePicker(
    selected: WidgetThemeMode,
    motion: Boolean,
    select: (WidgetThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Apple.colors
    val stacked = LocalDensity.current.fontScale > 1.35f
    val choice: @Composable (WidgetThemeMode, Modifier) -> Unit = { mode, choiceModifier ->
        val active = mode == selected
        val fill by animateColorAsState(if (active) c.tint else c.tile, settle(motion), label = "themeFill")
        val text by animateColorAsState(if (active) c.onTint else c.label, settle(motion), label = "themeText")
        Box(
            choiceModifier.heightIn(min = 48.dp)
                .clip(CircleShape).background(fill)
                .selectable(active, role = Role.RadioButton, onClick = { select(mode) })
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(mode.displayName, style = AppleType.subhead,
                color = text, textAlign = TextAlign.Center)
        }
    }
    if (stacked) {
        Column(modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WidgetThemeMode.entries.forEach { choice(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WidgetThemeMode.entries.forEach { choice(it, Modifier.weight(1f)) }
        }
    }
}

// Demo content never enters Room, changes the real acknowledgment sequence or requests access.

@Composable
private fun DemoInbox(
    caughtUp: Boolean,
    expanded: CategoryId?,
    motion: Boolean,
    onExpand: (CategoryId) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Apple.colors
    val count = demoAlerts.values.sumOf { it.size }
    val accent = animateColorAsState(if (caughtUp) c.fill else c.tint, settle(motion), label = "demoAccent")
    InsetGroup(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // One stable node, so a screen reader never hears the outgoing and incoming text together.
            Column(Modifier.weight(1f).clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                text = AnnotatedString(if (caughtUp) "Caught up, $count saved" else "$count new, $count saved")
            }) {
                Swap(caughtUp, motion) { done ->
                    Text(if (done) "Caught up" else "$count new", style = AppleType.title, color = c.label)
                }
                Text("$count saved", style = AppleType.footnote, color = c.secondaryLabel)
            }
            PressableBox(onToggle, Modifier.widthIn(max = 144.dp).heightIn(min = 48.dp)) {
                Swap(
                    caughtUp, motion,
                    Modifier
                        .clearAndSetSemantics { text = AnnotatedString(if (caughtUp) "Replay" else "Caught up") }
                        .pill(accent)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    Alignment.Center
                ) { done ->
                    Text(
                        if (done) "Replay" else "Caught up",
                        style = AppleType.subhead.copy(fontWeight = FontWeight.SemiBold),
                        color = if (done) c.tint else c.onTint,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        demoAlerts.forEach { (category, messages) ->
            val open = expanded == category
            val turn = animateFloatAsState(if (open) 180f else 0f, settle(motion), label = "demoChevron")
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (open) "Collapse" else "Expand") { onExpand(category) }
                    .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(painterResource(category.iconRes(Apple.colors.isMono)), null, Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(category.displayName, style = AppleType.headline, color = c.label)
                    AnimatedVisibility(!open, enter = expandIn(motion), exit = collapseOut(motion)) {
                        Text(messages.first(), style = AppleType.subhead, color = c.secondaryLabel,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(6.dp))
                Swap(
                    caughtUp, motion,
                    Modifier
                        .clearAndSetSemantics {
                            text = AnnotatedString(if (caughtUp) "${messages.size} saved" else "${messages.size} new")
                        }
                        .pill(accent)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    Alignment.Center
                ) { done ->
                    Text(
                        if (done) messages.size.toString() else "+${messages.size}",
                        style = AppleType.footnote.copy(fontWeight = FontWeight.Bold),
                        color = if (done) c.secondaryLabel else c.onTint
                    )
                }
                Icon(ImageVector.vectorResource(R.drawable.ic_chevron_down), null,
                    Modifier.graphicsLayer { rotationZ = turn.value }, tint = c.secondaryLabel)
            }
            AnimatedVisibility(open, enter = expandIn(motion), exit = collapseOut(motion)) {
                Column(Modifier.padding(start = 62.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    messages.forEach { Text(it, style = AppleType.subhead, color = c.label) }
                }
            }
        }
    }
}

// ---- Motion ---------------------------------------------------------------------------------
// Every animation here runs once and stops. With Android's animations off, content starts in its final state.

@Composable
private fun rememberOnboardingMotionEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember(resolver) { mutableStateOf(animatorsEnabled(resolver)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { enabled = animatorsEnabled(resolver) }
    return enabled
}

private fun animatorsEnabled(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

private fun <T> settle(motion: Boolean): FiniteAnimationSpec<T> = if (motion) appleSpring() else snap()

private fun expandIn(motion: Boolean): EnterTransition =
    if (motion) expandVertically(tween(220)) + fadeIn(tween(180)) else EnterTransition.None

private fun collapseOut(motion: Boolean): ExitTransition =
    if (motion) shrinkVertically(tween(200)) + fadeOut(tween(120)) else ExitTransition.None

/** One linear clock per step. Blocks read it while drawing, so an entrance never recomposes or relayouts. */
private class StepEntrance(val playing: Boolean) {
    val clock: Animatable<Float, AnimationVector1D> = Animatable(if (playing) 0f else ENTRANCE_MS.toFloat())
}

@Composable
private fun rememberStepEntrance(play: Boolean, onStart: () -> Unit): StepEntrance {
    val entrance = remember { StepEntrance(play) }
    LaunchedEffect(entrance) {
        onStart()
        if (entrance.playing) {
            entrance.clock.animateTo(ENTRANCE_MS.toFloat(), tween(ENTRANCE_MS, easing = LinearEasing))
        }
    }
    return entrance
}

private fun Modifier.stepEntrance(entrance: StepEntrance, index: Int): Modifier = graphicsLayer {
    val elapsed = entrance.clock.value - index * BLOCK_STAGGER_MS
    val shown = LinearOutSlowInEasing.transform((elapsed / BLOCK_RISE_MS).coerceIn(0f, 1f))
    alpha = shown
    translationY = (1f - shown) * 16.dp.toPx()
}

@Composable
private fun rememberPop(play: Boolean): Animatable<Float, AnimationVector1D> {
    val playing = remember { play }
    val progress = remember { Animatable(if (playing) 0f else 1f) }
    LaunchedEffect(progress) {
        if (playing) progress.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 300f))
    }
    return progress
}

private fun Modifier.pop(progress: Animatable<Float, AnimationVector1D>): Modifier = graphicsLayer {
    val p = progress.value
    alpha = p.coerceIn(0f, 1f)
    scaleX = 0.7f + 0.3f * p
    scaleY = scaleX
    rotationZ = (1f - p) * -8f
}

/** Old text lifts away as the new text rises in, and the reverse on replay. */
@Composable
private fun Swap(
    caughtUp: Boolean,
    motion: Boolean,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    content: @Composable (Boolean) -> Unit
) {
    AnimatedContent(
        targetState = caughtUp,
        modifier = modifier,
        transitionSpec = {
            if (motion) {
                val dir = if (targetState) 1 else -1
                ((slideInVertically(tween(220)) { it * dir / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(tween(180)) { -it * dir / 2 } + fadeOut(tween(120)))) using
                    SizeTransform(clip = false)
            } else {
                EnterTransition.None togetherWith ExitTransition.None using null
            }
        },
        contentAlignment = alignment,
        label = "caughtUpSwap"
    ) { content(it) }
}

private fun Modifier.pill(color: State<Color>): Modifier = drawBehind {
    drawRoundRect(color.value, cornerRadius = CornerRadius(size.minDimension / 2f))
}

@Composable
private fun StepProgress(step: Int, motion: Boolean) {
    val c = Apple.colors
    val position = animateFloatAsState(step.toFloat(), settle(motion), label = "stepProgress")
    Box(
        Modifier
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Step ${step + 1} of ${LAST_STEP + 1}"
            }
            // Widths always add up to the same total, so the pills can be drawn without relayout.
            .size(58.dp, 6.dp)
            .drawBehind {
                val gap = 5.dp.toPx()
                val dot = 10.dp.toPx()
                val extra = size.width - dot * (LAST_STEP + 1) - gap * LAST_STEP
                var x = 0f
                repeat(LAST_STEP + 1) { index ->
                    val reached = (position.value - index + 1f).coerceIn(0f, 1f)
                    val passed = (position.value - index).coerceIn(0f, 1f)
                    val width = dot + extra * (reached - passed)
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x
                    drawRoundRect(
                        lerp(c.fill, c.tint, reached),
                        topLeft = Offset(left, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                    x += width + gap
                }
            }
    )
}
