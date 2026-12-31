package io.github.ramenagii.notiglance.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import io.github.ramenagii.notiglance.service.NotiGlanceNotificationListenerService
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType

private const val LAST_STEP = 2

@Composable
fun OnboardingScreen(
    initialAccessGranted: Boolean,
    selectedThemeMode: WidgetThemeMode,
    onSelectThemeMode: (WidgetThemeMode) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onPinWidget: () -> Unit,
    onFinish: () -> Unit
) {
    val c = Apple.colors
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var accessGranted by remember { mutableStateOf(initialAccessGranted) }
    var demoCaughtUp by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessGranted = NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context)
    }
    BackHandler(enabled = step > 0) { step -= 1 }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(appleSpring()) { it * dir } + fadeIn(appleSpring())) togetherWith
                    (slideOutHorizontally(appleSpring()) { -it * dir } + fadeOut(appleSpring()))
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "onboardingStep"
        ) { current ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 40.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (current) {
                    0 -> {
                        StepTitle(
                            "Your notifications, at a glance",
                            if (demoCaughtUp) "Nothing was deleted. Only the new markers cleared."
                            else "NotiGlance sorts and shortens them into one widget. Tap Caught up to try it."
                        )
                        WidgetPreviewCard(
                            themeMode = selectedThemeMode,
                            isCaughtUp = demoCaughtUp,
                            onCaughtUpClick = { demoCaughtUp = true }
                        )
                    }

                    1 -> {
                        StepTitle("Allow notification access", null)
                        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            Feature(
                                Icons.Outlined.Notifications,
                                "What NotiGlance reads",
                                "Notification titles, previews, app names and times, to build your widget and local history."
                            )
                            Feature(
                                Icons.Outlined.Lock,
                                "Stays on this phone",
                                "NotiGlance has no internet permission, so it can't send your notifications anywhere."
                            )
                            Feature(
                                Icons.Outlined.Password,
                                "Skips verification codes",
                                "Detected one-time codes aren't saved. You can change this in Settings."
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                        if (!accessGranted) {
                            Text(
                                "Switch greyed out? Open App info, tap the menu, then Allow restricted settings.",
                                style = AppleType.footnote,
                                color = c.secondaryLabel,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        StepTitle("Choose a look", "Auto follows your phone's light or dark mode.")
                        WidgetPreviewCard(themeMode = selectedThemeMode, compact = true)
                        Spacer(Modifier.height(16.dp))
                        SegmentedControl(
                            options = WidgetThemeMode.entries,
                            selected = selectedThemeMode,
                            label = { it.displayName },
                            onSelect = onSelectThemeMode
                        )
                    }
                }
            }
        }

        Row(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 12.dp)
                .clearAndSetSemantics { contentDescription = "Step ${step + 1} of ${LAST_STEP + 1}" },
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(LAST_STEP + 1) { i ->
                Box(
                    Modifier.size(8.dp).background(
                        if (i == step) c.label else c.secondaryLabel.copy(alpha = 0.35f),
                        CircleShape
                    )
                )
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            val askAccess = step == 1 && !accessGranted
            PrimaryButton(
                label = when {
                    askAccess -> "Allow access"
                    step == LAST_STEP -> "Add widget"
                    else -> "Continue"
                },
                onClick = {
                    when {
                        askAccess -> onOpenNotificationAccess()
                        step == LAST_STEP -> onPinWidget()
                        else -> step += 1
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            // Fixed height so the primary button never jumps between steps
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                when {
                    step == 0 && demoCaughtUp -> PlainButton("Reset example", { demoCaughtUp = false })
                    askAccess -> PlainButton("Not now", { step += 1 })
                    step == 1 -> Text("Access is on", style = AppleType.subhead, color = c.secondaryLabel)
                    step == LAST_STEP -> PlainButton("Open NotiGlance", onFinish)
                }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String?) {
    Text(
        title,
        style = AppleType.largeTitle.copy(lineBreak = LineBreak.Heading),
        color = Apple.colors.label,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() }
    )
    if (subtitle != null) {
        Spacer(Modifier.height(12.dp))
        Text(subtitle, minLines = 2, style = AppleType.body, color = Apple.colors.secondaryLabel, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(32.dp))
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Apple.colors.tint, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppleType.headline, color = Apple.colors.label)
            Text(body, style = AppleType.subhead, color = Apple.colors.secondaryLabel)
        }
    }
}
