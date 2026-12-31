package io.github.ramenagii.notiglance.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.ramenagii.notiglance.widget.NotiGlanceWidgetReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import io.github.ramenagii.notiglance.R
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType
import io.github.ramenagii.notiglance.widget.widgetIconRes

private const val LAST_STEP = 2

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

    val fontScale = LocalDensity.current.fontScale
    val compact = LocalConfiguration.current.screenHeightDp < 520 || fontScale > 1.35f
    val placement = if (step == LAST_STEP) rememberPlacement() else null
    val canPin = placement == Placement.AVAILABLE
    val hasWidget = placement == Placement.ADDED

    BackHandler(enabled = step > 0 || expanded != null) {
        if (step > 0) step-- else expanded = null
    }
    Box(
        Modifier.fillMaxSize().background(c.background).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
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
                    PressableBox({ if (step > 0) step-- }, Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = c.tint)
                    }
                } else {
                    Box(
                        Modifier.size(32.dp).background(c.tint, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Notifications, null, Modifier.size(22.dp), tint = c.onTint)
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    when (step) {
                        0 -> "NotiGlance"
                        1 -> "Privacy"
                        else -> "Widget"
                    },
                    Modifier.weight(1f),
                    style = AppleType.headline,
                    color = c.label
                )
                Row(
                    Modifier.clearAndSetSemantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "Step ${step + 1} of ${LAST_STEP + 1}"
                    },
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(LAST_STEP + 1) {
                        Box(Modifier.size(22.dp, 5.dp).background(if (it <= step) c.tint else c.fill, CircleShape))
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(appleSpring()) { it * dir / 5 } + fadeIn(appleSpring())) togetherWith
                        (slideOutHorizontally(appleSpring()) { -it * dir / 5 } + fadeOut(appleSpring()))
                },
                modifier = Modifier.fillMaxWidth()
                    .then(if (compact) Modifier else Modifier.weight(1f))
                    .padding(bottom = 12.dp),
                label = "onboardingStep"
            ) { current ->
                Column(
                    Modifier.fillMaxWidth()
                        .then(if (compact) Modifier else Modifier.fillMaxHeight().verticalScroll(rememberScrollState()))
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    when (current) {
                        0 -> {
                            StepTitle(
                                "See what’s new",
                                "NotiGlance groups alerts on your home screen. Tap a category in this sample to look inside."
                            )
                            DemoInbox(
                                demoCaughtUp, expanded,
                                onExpand = { expanded = if (expanded == it) null else it },
                                onToggle = { demoCaughtUp = !demoCaughtUp }
                            )
                            Feature(
                                if (demoCaughtUp) Icons.Outlined.CheckCircle else ImageVector.vectorResource(R.drawable.ic_touch),
                                if (demoCaughtUp) "Everything is still here" else "Try Caught up",
                                if (demoCaughtUp) "Tap Replay to bring back the new markers. Your sample alerts stay saved."
                                else "Clear the new markers in one tap. Your saved alerts stay in the inbox."
                            )
                        }
                        1 -> {
                            StepTitle(
                                if (accessGranted) "Access is on" else "Connect your notifications",
                                "With access, NotiGlance reads and saves app names, senders, titles, previews and times for your inbox and widget, even in the background."
                            )
                            InsetGroup {
                                Feature(Icons.Outlined.Lock, "On this phone only",
                                    "No internet permission or account. People who see your home screen can read widget previews.")
                                Separator()
                                Feature(ImageVector.vectorResource(R.drawable.ic_password), "Verification codes",
                                    "Detected codes, hidden apps and recognized redactions are skipped by default. Detection can miss some codes.")
                                Separator()
                                Feature(Icons.Outlined.Notifications, "Dismissal is optional",
                                    "Alerts stay in Android by default. Dismiss after saving removes quick replies and may happen after a sound or banner.")
                            }
                            if (accessGranted) {
                                SectionFooter("You can turn access off anytime in Android settings and clear saved history in NotiGlance.")
                            } else {
                                SectionFooter("Choose NotiGlance in Android settings, turn access on, then return here. You can revoke access anytime.")
                                var showHelp by rememberSaveable { mutableStateOf(false) }
                                PlainButton(if (showHelp) "Hide help" else "Can’t enable access?", { showHelp = !showHelp })
                                if (showHelp) {
                                    SectionFooter("Only if you trust this installation, check App info › More › Allow restricted settings. You can also choose Not now.")
                                }
                            }
                        }
                        else -> {
                            val selectedThemeMode = themeMode()
                            StepTitle(
                                if (hasWidget) "Widget added" else "Make it yours",
                                if (accessGranted) "Preview a style with sample alerts. Auto follows your phone’s theme."
                                else "These alerts are samples. Your widget will ask for notification access until you enable it in Settings."
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                WidgetPreviewCard(
                                    themeMode = selectedThemeMode,
                                    isCaughtUp = demoCaughtUp,
                                    onCaughtUpClick = { demoCaughtUp = true }
                                )
                                ThemePicker(selectedThemeMode, onSelectThemeMode)
                            }
                            if (hasWidget) {
                                Feature(Icons.Outlined.CheckCircle, "Ready on your home screen",
                                    "Touch and hold the widget to resize it. Change its style anytime in Settings.")
                            } else {
                                Feature(ImageVector.vectorResource(R.drawable.ic_widgets),
                                    if (canPin) "Prefer to place it yourself?" else "Add it manually",
                                    "Touch and hold an empty area on your home screen, open Widgets and drag NotiGlance into place.")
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
private fun StepTitle(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(
            title, style = AppleType.largeTitle.copy(lineBreak = LineBreak.Heading),
            color = Apple.colors.label, modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(10.dp))
        Text(subtitle, style = AppleType.body, color = Apple.colors.secondaryLabel)
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    val c = Apple.colors
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(24.dp), tint = c.tint)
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
private fun ThemePicker(selected: WidgetThemeMode, select: (WidgetThemeMode) -> Unit) {
    val c = Apple.colors
    val stacked = LocalDensity.current.fontScale > 1.35f
    val choice: @Composable (WidgetThemeMode, Modifier) -> Unit = { mode, modifier ->
        val active = mode == selected
        Box(
            modifier.heightIn(min = 48.dp)
                .background(if (active) c.tint else c.cell, CircleShape)
                .selectable(active, role = Role.RadioButton, onClick = { select(mode) })
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(mode.displayName, style = AppleType.subhead,
                color = if (active) c.onTint else c.label, textAlign = TextAlign.Center)
        }
    }
    if (stacked) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WidgetThemeMode.entries.forEach { choice(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WidgetThemeMode.entries.forEach { choice(it, Modifier.weight(1f)) }
        }
    }
}

// Demo content never enters Room, changes the real acknowledgment sequence or requests access.

@Composable
private fun DemoInbox(
    caughtUp: Boolean,
    expanded: CategoryId?,
    onExpand: (CategoryId) -> Unit,
    onToggle: () -> Unit
) {
    val c = Apple.colors
    val count = demoAlerts.values.sumOf { it.size }
    InsetGroup {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(if (caughtUp) "Caught up" else "$count new", style = AppleType.title, color = c.label)
                Text("$count saved", style = AppleType.footnote, color = c.secondaryLabel)
            }
            PressableBox(onToggle, Modifier.heightIn(min = 48.dp)) {
                Text(
                    if (caughtUp) "Replay" else "Caught up",
                    Modifier.background(if (caughtUp) c.fill else c.tint, CircleShape)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    style = AppleType.subhead.copy(fontWeight = FontWeight.SemiBold),
                    color = if (caughtUp) c.tint else c.onTint,
                    textAlign = TextAlign.Center
                )
            }
        }
        demoAlerts.forEach { (category, messages) ->
            val open = expanded == category
            Separator()
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (open) "Collapse" else "Expand") { onExpand(category) }
                    .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(painterResource(category.widgetIconRes), null, Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(category.displayName, style = AppleType.headline, color = c.label)
                    if (!open) {
                        Text(messages.first(), style = AppleType.subhead, color = c.secondaryLabel,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    if (caughtUp) messages.size.toString() else "+${messages.size}",
                    Modifier.background(if (caughtUp) c.fill else c.tint, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    style = AppleType.footnote.copy(fontWeight = FontWeight.Bold),
                    color = if (caughtUp) c.secondaryLabel else c.onTint
                )
                Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.rotate(if (open) 180f else 0f), tint = c.secondaryLabel)
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(start = 62.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    messages.forEach { Text(it, style = AppleType.subhead, color = c.label) }
                }
            }
        }
    }
}
