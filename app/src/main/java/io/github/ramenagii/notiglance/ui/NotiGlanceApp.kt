package io.github.ramenagii.notiglance.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PeopleAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.ramenagii.notiglance.AppContainer
import io.github.ramenagii.notiglance.BuildConfig
import io.github.ramenagii.notiglance.data.db.AckStateEntity
import io.github.ramenagii.notiglance.debug.SyntheticNotificationGenerator
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.CategoryRowModel
import io.github.ramenagii.notiglance.domain.model.ListenerStatus
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import io.github.ramenagii.notiglance.domain.model.UserSettings
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import io.github.ramenagii.notiglance.service.NotiGlanceNotificationListenerService
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType
import io.github.ramenagii.notiglance.widget.NotiGlanceWidgetReceiver
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Screen {
    val depth: Int

    data object Onboarding : Screen { override val depth = 2 }
    data object Overview : Screen { override val depth = 0 }
    data class CategoryDetail(val category: CategoryId) : Screen { override val depth = 1 }
    data object Settings : Screen { override val depth = 1 }
}

@Composable
fun NotiGlanceApp(
    container: AppContainer,
    initialCategory: CategoryId?,
    onConsumeInitialCategory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsStore.settingsFlow.collectAsState(initial = UserSettings())
    var accessGranted by remember {
        mutableStateOf(NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessGranted = NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context)
    }

    var currentScreen by remember {
        mutableStateOf<Screen>(
            when {
                initialCategory != null -> Screen.CategoryDetail(initialCategory)
                !accessGranted -> Screen.Onboarding
                else -> Screen.Overview
            }
        )
    }

    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            currentScreen = Screen.CategoryDetail(initialCategory)
            onConsumeInitialCategory()
        }
    }

    val goHome = { currentScreen = Screen.Overview }
    val selectTheme: (WidgetThemeMode) -> Unit = { mode ->
        scope.launch {
            container.settingsStore.setWidgetThemeMode(mode)
            container.widgetRefresher.refreshImmediate()
        }
    }
    BackHandler(enabled = currentScreen.depth == 1) { goHome() }

    val stateHolder = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = {
            // Smooth fade + subtle horizontal slide between screens
            val transform = if (targetState.depth >= initialState.depth) {
                (fadeIn(tween(260)) + slideInHorizontally(appleSpring()) { it / 4 }) togetherWith
                    (fadeOut(tween(200)) + slideOutHorizontally(appleSpring()) { -it / 6 })
            } else {
                (fadeIn(tween(260)) + slideInHorizontally(appleSpring()) { -it / 6 }) togetherWith
                    (fadeOut(tween(200)) + slideOutHorizontally(appleSpring()) { it / 4 })
            }
            transform.apply { targetContentZIndex = targetState.depth.toFloat() }
        },
        modifier = Modifier.background(Apple.colors.background),
        label = "screen"
    ) { screen ->
        stateHolder.SaveableStateProvider(screen.toString()) {
            when (screen) {
                Screen.Onboarding -> OnboardingScreen(
                    initialAccessGranted = accessGranted,
                    selectedThemeMode = settings.widgetThemeMode,
                    onSelectThemeMode = selectTheme,
                    onOpenNotificationAccess = { openNotificationAccessSettings(context) },
                    onPinWidget = { requestPinWidget(context) },
                    onFinish = {
                        scope.launch {
                            container.settingsStore.setOnboardingCompleted(true)
                            container.widgetRefresher.refreshImmediate()
                        }
                        stateHolder.removeState(Screen.Onboarding.toString())
                        goHome()
                    }
                )

                Screen.Overview -> OverviewScreen(
                    container = container,
                    accessGranted = accessGranted,
                    onOpenCategory = { currentScreen = Screen.CategoryDetail(it) },
                    onOpenSettings = { currentScreen = Screen.Settings },
                    onEnableAccess = { currentScreen = Screen.Onboarding }
                )

                is Screen.CategoryDetail -> CategoryDetailScreen(container, screen.category, goHome)

                Screen.Settings -> SettingsScreen(
                    container = container,
                    settings = settings,
                    accessGranted = accessGranted,
                    onSelectTheme = selectTheme,
                    onBack = goHome,
                    onReplayOnboarding = { currentScreen = Screen.Onboarding }
                )
            }
        }
    }
}

// ---- Overview -------------------------------------------------------------------------------

@Composable
private fun OverviewScreen(
    container: AppContainer,
    accessGranted: Boolean,
    onOpenCategory: (CategoryId) -> Unit,
    onOpenSettings: () -> Unit,
    onEnableAccess: () -> Unit
) {
    val c = Apple.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshotFlow = remember { container.repository.observeOverviewSnapshot() }
    val snapshot by snapshotFlow.collectAsState(initial = null)
    var query by rememberSaveable { mutableStateOf("") }
    var hidePreviews by rememberSaveable { mutableStateOf(false) }
    val results by remember(query) {
        if (query.isBlank()) flowOf(null) else container.repository.searchItems(query)
    }.collectAsState(initial = null)
    var menuTarget by remember { mutableStateOf<NotificationItem?>(null) }

    val current = snapshot
    val newCount = current?.totalNewCount ?: 0
    val subtitle = when {
        current == null -> " "
        newCount > 0 && current.globalAckWallTimeMs > 0L ->
            "$newCount new since ${formatTime(current.globalAckWallTimeMs)}"
        newCount > 0 -> "$newCount new"
        current.totalCount > 0 -> "Caught up · ${current.totalCount} saved"
        else -> "No notifications yet"
    }

    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    AppleScreen(
        title = "NotiGlance",
        subtitle = subtitle,
        actions = { backdrop ->
            GlassIconButton(
                backdrop,
                if (hidePreviews) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                if (hidePreviews) "Show previews" else "Hide previews"
            ) { hidePreviews = !hidePreviews }
            GlassIconButton(backdrop, Icons.Outlined.Widgets, "Add widget") { requestPinWidget(context) }
            GlassIconButton(backdrop, Icons.Outlined.Settings, "Settings", onOpenSettings)
        },
        bottomBar = { backdrop ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchField(query, { query = it }, backdrop, Modifier.weight(1f))
                AnimatedVisibility(
                    visible = newCount > 0 && query.isEmpty(),
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(180))
                ) {
                    PrimaryButton("Caught up", onClick = {
                        scope.launch {
                            container.repository.acknowledgeAll()
                            container.widgetRefresher.refreshImmediate()
                        }
                    })
                }
            }
        }
    ) {
        if (query.isNotBlank()) {
            val found = results
            if (found != null && found.isEmpty()) {
                item { EmptyMessage("No results", "Nothing saved matches \"$query\".") }
            } else if (found != null) {
                notificationRows(found, { false }, { openItem(container, context, it) }, { menuTarget = it })
            }
            return@AppleScreen
        }
        if (!accessGranted) {
            item {
                InsetGroup(Modifier.padding(bottom = 16.dp)) {
                    SettingRow("Notification access is off", value = "Turn on", showChevron = true, onClick = onEnableAccess)
                }
            }
        }
        if (current != null && current.categories.isEmpty()) {
            item { EmptyMessage("All clear", "New notifications will show up here, sorted and shortened.") }
        } else if (current != null) {
            item {
                InsetGroup {
                    current.categories.forEachIndexed { i, row ->
                        if (i > 0) Separator(inset = 72.dp)
                        CategoryCell(row, hidePreviews) { onOpenCategory(row.category) }
                    }
                }
            }
        }
    }

    menuTarget?.let { ItemMenu(container, it) { menuTarget = null } }
}

@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier
) {
    val c = Apple.colors
    Row(
        modifier.heightIn(min = 50.dp).glass(backdrop, CircleShape).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = AppleType.body.copy(color = c.label),
            cursorBrush = SolidColor(c.tint),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Search notifications" },
            decorationBox = { field ->
                Box(Modifier.padding(vertical = 13.dp)) {
                    if (query.isEmpty()) Text("Search", style = AppleType.body, color = c.secondaryLabel)
                    field()
                }
            }
        )
        if (query.isNotEmpty()) {
            PressableBox(onClick = { onChange("") }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, "Clear search", tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
    }
}

@Composable
private fun CategoryCell(row: CategoryRowModel, hidePreviews: Boolean, onClick: () -> Unit) {
    val c = Apple.colors
    Cell(onClick = onClick) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .background(if (row.hasNew) c.tint.copy(alpha = 0.16f) else c.fill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                row.category.icon(),
                contentDescription = null,
                tint = if (row.hasNew) c.tint else c.secondaryLabel,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                row.category.displayName,
                style = AppleType.headline.copy(fontWeight = if (row.hasNew) FontWeight.SemiBold else FontWeight.Medium),
                color = c.label
            )
            AnimatedVisibility(
                visible = !hidePreviews && row.previewLines.isNotEmpty(),
                enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.previewLines.take(2).forEach {
                        Text(it, style = AppleType.subhead, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        if (row.hasNew) {
            Text(
                "${row.newCount}",
                style = AppleType.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = c.onTint,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.tint)
                    .padding(horizontal = 9.dp, vertical = 2.dp)
                    .semantics { contentDescription = "${row.newCount} new" }
            )
        } else {
            Text("${row.totalCount}", style = AppleType.body, color = c.secondaryLabel)
        }
        Chevron()
    }
}

@Composable
private fun EmptyMessage(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = AppleType.title, color = Apple.colors.label)
        Text(
            body,
            style = AppleType.subhead,
            color = Apple.colors.secondaryLabel,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
        )
    }
}

// ---- Category detail ------------------------------------------------------------------------

@Composable
private fun CategoryDetailScreen(container: AppContainer, category: CategoryId, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val itemsFlow = remember(category) { container.repository.observeCategoryItems(category) }
    val loaded by itemsFlow.collectAsState(initial = null)
    val ackFlow = remember { container.repository.observeAckStates() }
    val acks by ackFlow.collectAsState(initial = AckStateEntity("GLOBAL", 0L, 0L) to emptyMap())
    var menuTarget by remember { mutableStateOf<NotificationItem?>(null) }

    val (newItems, earlier) = loaded.orEmpty().partition { it.isNew(acks.first.ackSequence, acks.second) }

    AppleScreen(
        title = category.displayName,
        onBack = onBack,
        actions = { backdrop ->
            if (newItems.isNotEmpty()) {
                PressableBox(
                    onClick = {
                        scope.launch {
                            container.repository.acknowledgeCategory(category)
                            container.widgetRefresher.refreshImmediate()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).glass(backdrop, CircleShape).padding(horizontal = 16.dp)
                ) { Text("Caught up", style = AppleType.headline, color = Apple.colors.label) }
            }
        }
    ) {
        if (loaded?.isEmpty() == true) {
            item { EmptyMessage("Nothing saved", "${category.displayName} notifications will show up here.") }
        }
        if (newItems.isNotEmpty()) {
            item { SectionHeader("New") }
            notificationRows(newItems, { true }, { openItem(container, context, it) }, { menuTarget = it })
        }
        if (earlier.isNotEmpty()) {
            item { SectionHeader("Earlier") }
            notificationRows(earlier, { false }, { openItem(container, context, it) }, { menuTarget = it })
        }
    }

    menuTarget?.let { ItemMenu(container, it) { menuTarget = null } }
}

private fun LazyListScope.notificationRows(
    list: List<NotificationItem>,
    isNew: (NotificationItem) -> Boolean,
    onOpen: (NotificationItem) -> Unit,
    onMenu: (NotificationItem) -> Unit
) {
    itemsIndexed(list, key = { _, item -> item.notificationKey }) { i, item ->
        Column(
            Modifier
                .animateItem(fadeInSpec = tween(240), fadeOutSpec = tween(180))
                .clip(groupShape(i, list.size))
                .background(Apple.colors.cell)
        ) {
            if (i > 0) Separator(inset = 32.dp)
            NotificationCell(item, isNew(item), { onOpen(item) }, { onMenu(item) })
        }
    }
}

@Composable
private fun NotificationCell(item: NotificationItem, isNew: Boolean, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = Apple.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cell(modifier = Modifier.weight(1f), onClick = onOpen) {
            Row {
                Box(
                    Modifier
                        .padding(top = 7.dp)
                        .size(8.dp)
                        .background(if (isNew) c.tint else Color.Transparent, CircleShape)
                        .then(if (isNew) Modifier.semantics { contentDescription = "New" } else Modifier)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = AppleType.headline.copy(fontWeight = if (isNew) FontWeight.SemiBold else FontWeight.Medium),
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.textPreview.isNotBlank()) {
                        Text(item.textPreview, style = AppleType.subhead, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${item.appLabel} · ${formatRelativeTime(item.lastUpdatedAtMs)}",
                            style = AppleType.footnote,
                            color = c.secondaryLabel
                        )
                        if (item.isPinned) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.PushPin, "Pinned", tint = c.secondaryLabel, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
        PressableBox(onClick = onMenu, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.MoreHoriz, "Options for ${item.title}", tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ItemMenu(container: AppContainer, item: NotificationItem, onDismiss: () -> Unit) {
    var choosingCategory by remember(item.notificationKey) { mutableStateOf(false) }
    // appScope, because this dialog leaves composition as soon as an action is picked
    fun run(block: suspend () -> Unit) {
        container.appScope.launch {
            block()
            container.widgetRefresher.refreshImmediate()
        }
        onDismiss()
    }

    if (choosingCategory) {
        AppleAlert(
            title = "Move ${item.appLabel}",
            message = "All notifications from this app will go to the category you pick.",
            actions = CategoryId.FIXED_ORDER.map { cat ->
                AlertAction(if (cat == item.category) "${cat.displayName} (current)" else cat.displayName) {
                    run { container.repository.setAppCategoryOverride(item.packageName, cat) }
                }
            } + AlertAction("Cancel", bold = true, onClick = onDismiss),
            onDismiss = onDismiss
        )
    } else {
        AppleAlert(
            title = item.title,
            message = item.appLabel,
            actions = listOf(
                AlertAction(if (item.isPinned) "Unpin" else "Pin") {
                    run { container.repository.togglePin(item.notificationKey, !item.isPinned) }
                },
                AlertAction("Move ${item.appLabel} to…") { choosingCategory = true },
                AlertAction("Hide ${item.appLabel}") {
                    run { container.repository.setAppHidden(item.packageName, true) }
                },
                AlertAction("Delete", destructive = true) {
                    run { container.repository.deleteItem(item.notificationKey) }
                },
                AlertAction("Cancel", bold = true, onClick = onDismiss)
            ),
            onDismiss = onDismiss
        )
    }
}

// ---- Settings -------------------------------------------------------------------------------

@Composable
private fun SettingsScreen(
    container: AppContainer,
    settings: UserSettings,
    accessGranted: Boolean,
    onSelectTheme: (WidgetThemeMode) -> Unit,
    onBack: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val c = Apple.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rulesFlow = remember { container.repository.observeAppRules() }
    val rules by rulesFlow.collectAsState(initial = emptyList())
    val listenerStatus by container.repository.listenerStatus.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    AppleScreen(title = "Settings", onBack = onBack) {
        item {
            WidgetPreviewCard(themeMode = settings.widgetThemeMode, compact = true)
            Spacer(Modifier.size(12.dp))
            SegmentedControl(WidgetThemeMode.entries, settings.widgetThemeMode, { it.displayName }, onSelectTheme)
        }
        item {
            SectionHeader("Notifications")
            InsetGroup {
                SettingRow(
                    "Notification access",
                    value = when {
                        !accessGranted -> "Off"
                        listenerStatus == ListenerStatus.CONNECTED -> "On"
                        else -> "Reconnecting"
                    },
                    showChevron = true
                ) { openNotificationAccessSettings(context) }
                Separator()
                ToggleRow("Skip verification codes", settings.hideSensitiveOtp) {
                    scope.launch { container.settingsStore.setHideSensitiveOtp(it) }
                }
                Separator()
                ToggleRow("Skip media and progress", settings.filterOngoingNoise) {
                    scope.launch { container.settingsStore.setFilterOngoingNoise(it) }
                }
            }
            SectionFooter("Skipped notifications are never saved by NotiGlance.")
        }
        item {
            SectionHeader("Keep history for")
            SegmentedControl(
                listOf(1, 3, 7, 14, 30),
                settings.retentionDays,
                { "${it}d" },
                { scope.launch { container.settingsStore.setRetentionDays(it) } }
            )
        }
        if (rules.isNotEmpty()) {
            item {
                SectionHeader("App rules")
                InsetGroup {
                    rules.forEachIndexed { i, rule ->
                        if (i > 0) Separator()
                        Cell {
                            Column(Modifier.weight(1f)) {
                                Text(rule.packageName, style = AppleType.subhead, color = c.label)
                                Text(
                                    listOfNotNull(
                                        "Hidden".takeIf { rule.isHidden },
                                        rule.overrideCategory?.displayName
                                    ).joinToString(" · "),
                                    style = AppleType.footnote,
                                    color = c.secondaryLabel
                                )
                            }
                            PlainButton("Reset", {
                                scope.launch {
                                    container.repository.clearAppRule(rule.packageName)
                                    container.widgetRefresher.refreshImmediate()
                                }
                            })
                        }
                    }
                }
            }
        }
        if (BuildConfig.DEBUG) {
            item {
                fun inject(vararg batches: List<RawNotificationInput>) {
                    container.appScope.launch {
                        batches.forEach { container.repository.ingestBatch(it) }
                        container.widgetRefresher.refreshImmediate()
                    }
                }
                SectionHeader("Sample notifications (debug)")
                InsetGroup {
                    SettingRow("Add a few", "3", c.tint) { inject(SyntheticNotificationGenerator.lowVolumeScenario()) }
                    Separator()
                    SettingRow("Add a typical day", "10", c.tint) { inject(SyntheticNotificationGenerator.mediumVolumeScenario()) }
                    Separator()
                    SettingRow("Add a burst", "50", c.tint) { inject(SyntheticNotificationGenerator.highVolumeBurstScenario(50)) }
                    Separator()
                    SettingRow("Add group, code and noise", titleColor = c.tint) {
                        inject(
                            SyntheticNotificationGenerator.groupSummaryAndChildrenScenario(),
                            SyntheticNotificationGenerator.otpAndNoiseScenario()
                        )
                    }
                }
            }
        }
        item {
            Spacer(Modifier.size(24.dp))
            InsetGroup {
                SettingRow("Show introduction", titleColor = c.tint, onClick = onReplayOnboarding)
                Separator()
                SettingRow("Clear history", titleColor = c.red) { confirmClear = true }
            }
        }
    }

    if (confirmClear) {
        AppleAlert(
            title = "Clear history?",
            message = "This deletes every notification NotiGlance has saved. You can't undo it.",
            actions = listOf(
                AlertAction("Clear history", destructive = true) {
                    scope.launch {
                        container.repository.clearAllHistory()
                        container.widgetRefresher.refreshImmediate()
                    }
                    confirmClear = false
                },
                AlertAction("Cancel", bold = true) { confirmClear = false }
            ),
            onDismiss = { confirmClear = false }
        )
    }
}

// ---- Helpers --------------------------------------------------------------------------------

private fun CategoryId.icon(): ImageVector = when (this) {
    CategoryId.PEOPLE -> Icons.Outlined.PeopleAlt
    CategoryId.WORK -> Icons.Outlined.WorkOutline
    CategoryId.MONEY -> Icons.Outlined.Payments
    CategoryId.DELIVERIES -> Icons.Outlined.LocalShipping
    CategoryId.UPDATES -> Icons.Outlined.Notifications
    CategoryId.OTHERS -> Icons.Outlined.Inbox
}

private fun openItem(container: AppContainer, context: Context, item: NotificationItem) {
    container.pendingIntentCache.openNotificationOrApp(context, item.notificationKey, item.packageName)
}

private fun openNotificationAccessSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

private fun requestPinWidget(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    if (manager?.isRequestPinAppWidgetSupported == true) {
        manager.requestPinAppWidget(ComponentName(context, NotiGlanceWidgetReceiver::class.java), null, null)
    } else {
        Toast.makeText(context, "Add NotiGlance from your home screen's widget list.", Toast.LENGTH_LONG).show()
    }
}

private fun formatTime(epochMs: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))

private fun formatRelativeTime(epochMs: Long): String {
    val mins = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L) / 60_000L
    return when {
        mins < 1L -> "now"
        mins < 60L -> "${mins}m"
        mins < 1440L -> "${mins / 60L}h"
        else -> "${mins / 1440L}d"
    }
}
