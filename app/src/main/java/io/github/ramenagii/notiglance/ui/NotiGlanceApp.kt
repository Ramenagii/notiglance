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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import io.github.ramenagii.notiglance.R
import io.github.ramenagii.notiglance.widget.iconRes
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import io.github.ramenagii.notiglance.domain.model.AppRowModel
import kotlinx.coroutines.launch
import java.util.Date

private sealed interface Screen : java.io.Serializable {
    val depth: Int

    data object Onboarding : Screen { override val depth = 2 }
    data object Overview : Screen { override val depth = 0 }
    data class CategoryDetail(val category: CategoryId) : Screen { override val depth = 1 }
    data class AppDetail(val packageName: String, val label: String) : Screen { override val depth = 1 }
    data object Settings : Screen { override val depth = 1 }
}

@Composable
internal fun HoldLaunchWindow() {
    // Keep Android's launch window until the first route is composed. Otherwise
    // Android reports a blank frame as the first display on a fresh install.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val waitForRoute = android.view.ViewTreeObserver.OnPreDrawListener { false }
        observer.addOnPreDrawListener(waitForRoute)
        onDispose {
            val current = if (observer.isAlive) observer else view.viewTreeObserver
            current.removeOnPreDrawListener(waitForRoute)
        }
    }
}

@Composable
fun NotiGlanceApp(
    container: AppContainer,
    initialCategory: CategoryId?,
    onConsumeInitialCategory: () -> Unit
) {
    val context = LocalContext.current
    var accessGranted by remember {
        mutableStateOf(NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context))
    }
    // Initial access has already been read above. Recheck only after leaving the app.
    var resumedOnce by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (resumedOnce) {
            val granted = NotiGlanceNotificationListenerService.isNotificationAccessEnabled(context)
            if (granted != accessGranted) {
                accessGranted = granted
                container.widgetRefresher.requestRefresh()
            }
        } else if (!accessGranted) {
            // A previously placed widget may still show previews after revocation.
            container.widgetRefresher.requestRefresh()
        }
        resumedOnce = true
    }

    var hidePreviews by rememberSaveable { mutableStateOf(false) }
    var currentScreen by rememberSaveable {
        mutableStateOf<Screen?>(
            when {
                initialCategory != null -> Screen.CategoryDetail(initialCategory)
                accessGranted -> Screen.Overview
                else -> null
            }
        )
    }

    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            currentScreen = Screen.CategoryDetail(initialCategory)
            onConsumeInitialCategory()
        } else if (currentScreen == null) {
            currentScreen = if (container.hasFinishedSetup()) Screen.Overview else Screen.Onboarding
        }
    }

    val destination = currentScreen
    if (destination == null) {
        HoldLaunchWindow()
        return
    }
    val goHome = { currentScreen = Screen.Overview }
    val selectTheme: (WidgetThemeMode) -> Unit = { mode ->
        container.appScope.launch {
            container.settingsStore.setWidgetThemeMode(mode)
            container.widgetRefresher.refreshImmediate()
        }
    }
    BackHandler(enabled = destination.depth == 1) { goHome() }

    val stateHolder = rememberSaveableStateHolder()
    val actions = remember(container) { ItemActions(container) }
    Box(Modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = destination,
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
                    accessGranted = accessGranted,
                    themeMode = {
                        container.settingsStore.settingsFlow.collectAsState(initial = UserSettings()).value.widgetThemeMode
                    },
                    onSelectThemeMode = selectTheme,
                    onOpenNotificationAccess = { openNotificationAccessSettings(context) },
                    onPinWidget = { requestPinWidget(context) },
                    onFinish = {
                        container.appScope.launch {
                            container.settingsStore.setOnboardingCompleted(true)
                            container.widgetRefresher.refreshImmediate()
                        }
                        stateHolder.removeState(Screen.Onboarding.toString())
                        goHome()
                    }
                )

                Screen.Overview -> OverviewScreen(
                    container = container,
                    actions = actions,
                    accessGranted = accessGranted,
                    hidePreviews = hidePreviews,
                    onTogglePreviews = { hidePreviews = !hidePreviews },
                    onOpenCategory = { currentScreen = Screen.CategoryDetail(it) },
                    onOpenApp = { currentScreen = Screen.AppDetail(it.packageName, it.appLabel) },
                    onOpenSettings = { currentScreen = Screen.Settings },
                    onEnableAccess = { currentScreen = Screen.Onboarding }
                )

                is Screen.CategoryDetail -> DetailScreen(
                    container, actions, screen.category.displayName,
                    icon = { Image(painterResource(screen.category.iconRes(Apple.colors.isMono)), null, Modifier.size(52.dp)) },
                    items = { container.repository.observeCategoryItems(screen.category) },
                    onCaughtUp = { container.repository.acknowledgeCategory(screen.category) },
                    hidePreviews, goHome
                )

                is Screen.AppDetail -> DetailScreen(
                    container, actions, screen.label,
                    icon = { AppIcon(screen.packageName, screen.label, size = 52.dp) },
                    items = { container.repository.observeAppItems(screen.packageName) },
                    // New markers are tracked per category, so they can't be cleared for a single app.
                    onCaughtUp = null,
                    hidePreviews, goHome
                )

                Screen.Settings -> SettingsScreen(
                    container = container,
                    settings = container.settingsStore.settingsFlow.collectAsState(initial = UserSettings()).value,
                    accessGranted = accessGranted,
                    onSelectTheme = selectTheme,
                    onBack = goHome,
                    onReplayOnboarding = { currentScreen = Screen.Onboarding }
                )
            }
        }
    }
    // Above the pages, so Undo stays available after going back.
    UndoBar(
        actions,
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 80.dp)
    )
    }
}

// ---- Overview -------------------------------------------------------------------------------

private enum class InboxTab(val label: String) {
    GROUPS("Groups"), RECENT("Recent"), PINNED("Pinned"), ARCHIVED("Archived")
}

@Composable
private fun OverviewScreen(
    container: AppContainer,
    actions: ItemActions,
    accessGranted: Boolean,
    hidePreviews: Boolean,
    onTogglePreviews: () -> Unit,
    onOpenCategory: (CategoryId) -> Unit,
    onOpenApp: (AppRowModel) -> Unit,
    onOpenSettings: () -> Unit,
    onEnableAccess: () -> Unit
) {
    val context = LocalContext.current
    val snapshotFlow = remember { container.repository.observeOverviewSnapshot() }
    val snapshot by snapshotFlow.collectAsState(initial = null)
    val byApp = remember { container.settingsStore.settingsFlow.map { it.groupByApp } }.collectAsState(initial = null).value
    val apps = if (byApp == true) {
        remember { container.repository.observeAppGroups() }.collectAsState(initial = null).value
    } else null
    // Never serialize search terms into Android saved state.
    var query by remember(hidePreviews) { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(InboxTab.GROUPS) }
    val term = query.trim()
    val searching = term.isNotEmpty()
    val pinned = tab == InboxTab.PINNED && !searching
    val archived = tab == InboxTab.ARCHIVED && !searching
    val results = if (searching || tab != InboxTab.GROUPS) key(term, pinned, archived, hidePreviews) {
        remember {
            combine(
                if (pinned) container.repository.observePinnedItems()
                else if (archived) container.repository.observeArchivedItems()
                else kotlinx.coroutines.flow.flow {
                    if (searching) kotlinx.coroutines.delay(150)
                    container.repository.searchItems(term, appOnly = searching && hidePreviews)
                        .collect { emit(it) }
                },
                container.repository.observeAckStates()
            ) { items, (global, categories) ->
                items to items.filter { !it.isDismissedFromOverview && it.isNew(global.ackSequence, categories) }
                    .mapTo(mutableSetOf()) { it.notificationKey }
            }
        }.collectAsState(initial = null).value
    } else null
    var menuTarget by remember { mutableStateOf<NotificationItem?>(null) }

    val current = snapshot
    val newCount = current?.totalNewCount ?: 0
    val subtitle = when {
        searching -> when (val count = results?.first?.size) {
            null -> "Searching…"
            1 -> "1 match"
            100 -> "Latest 100 matches"
            else -> "$count matches"
        }
        pinned -> results?.first?.size?.let { "$it pinned" } ?: " "
        archived -> results?.first?.size?.let { "$it archived" } ?: " "
        tab == InboxTab.RECENT -> "Latest saved notifications"
        current == null -> " "
        !accessGranted && current.totalCount == 0 -> "Notification access is off"
        current.listenerStatus == ListenerStatus.DISCONNECTED && accessGranted -> "Reconnecting…"
        current.totalCount > 0 -> null // The hero below already says how many are new.
        else -> "No notifications yet"
    }

    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    val swipe = rememberSwipePrefs(container)
    val entrance = rememberEntrance(tab, ready = if (tab == InboxTab.GROUPS) current != null else results != null)
    AppleScreen(
        title = if (searching) "Search" else "Inbox",
        listState = key(searching, tab) { rememberLazyListState() },
        subtitle = subtitle,
        actions = {
            TileIconButton(
                if (hidePreviews) ImageVector.vectorResource(R.drawable.ic_eye_off) else ImageVector.vectorResource(R.drawable.ic_eye),
                if (hidePreviews) "Show previews" else "Hide previews"
            ) { onTogglePreviews() }
            TileIconButton(ImageVector.vectorResource(R.drawable.ic_settings), "Settings", onOpenSettings)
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
                SearchField(query, { query = it }, backdrop, hidePreviews, Modifier.weight(1f))
                AnimatedVisibility(
                    visible = newCount > 0 && !searching && !pinned && !archived,
                    enter = fadeIn(tween(240)) + expandHorizontally(appleSpring()),
                    exit = fadeOut(tween(180)) + shrinkHorizontally(appleSpring())
                ) {
                    PrimaryButton("Caught up", onClick = {
                        container.appScope.launch {
                            container.repository.acknowledgeAll()
                            container.widgetRefresher.refreshImmediate()
                        }
                    })
                }
            }
        }
    ) {
        if (!searching) {
            item {
                InboxTabs(InboxTab.entries, tab, { it.label }) { tab = it }
            }
        }
        if (!searching && tab == InboxTab.GROUPS && current != null && current.categories.isEmpty()) {
            item {
                InboxWelcome(
                    accessGranted, current.listenerStatus == ListenerStatus.DISCONNECTED,
                    onSetup = onEnableAccess, onSettings = onOpenSettings,
                    onAddWidget = { requestPinWidget(context) },
                    onRecent = { tab = InboxTab.RECENT }
                )
            }
            return@AppleScreen
        }
        if (!accessGranted && !searching) {
            item {
                InsetGroup(Modifier.padding(bottom = 16.dp)) {
                    SettingRow("Review notification access", titleColor = Apple.colors.tint,
                        showChevron = true, onClick = onEnableAccess)
                }
            }
        }
        if (searching || tab != InboxTab.GROUPS) {
            val (found, newKeys) = results ?: return@AppleScreen
            if (found.isEmpty()) {
                item {
                    if (searching) EmptyMessage("No matches",
                        if (hidePreviews) "Previews are hidden. Search by app name or tap the eye to search messages."
                        else "Try an app name, sender or keyword.")
                    else if (archived) EmptyMessage("Nothing archived", "Swipe a notification ${swipe.fileSide} to put it here.", R.drawable.glance_archive)
                    else if (pinned) EmptyMessage("Nothing pinned", "Open a notification’s options and choose Pin to keep it here.")
                    else EmptyMessage("Nothing saved", "Your latest notifications will appear here.")
                }
            } else {
                notificationRows(
                    found,
                    { it.notificationKey in newKeys },
                    { openItem(container, context, it) },
                    { menuTarget = it },
                    actions, entrance, hidePreviews, swipe
                )
                if (!searching) item {
                    SectionFooter(
                        if (archived) "Swipe ${swipe.fileSide} to move back to the inbox, ${swipe.deleteSide} to delete. Archived items are removed when your history limit is reached."
                        else "Swipe ${swipe.fileSide} to archive, ${swipe.deleteSide} to delete."
                    )
                }
            }
            return@AppleScreen
        }
        if (current != null) {
            item(key = "hero") {
                InboxHero(
                    newCount = newCount,
                    detail = if (newCount > 0 && current.globalAckWallTimeMs > 0L)
                        "Since ${formatTime(context, current.globalAckWallTimeMs)} · ${current.totalCount} saved"
                    else "${current.totalCount} saved",
                    modifier = Modifier.entrance(entrance, 0).padding(bottom = 14.dp)
                )
            }
            if (byApp == null) return@AppleScreen
            item(key = "grouping") {
                SegmentedControl(
                    listOf(false, true), byApp, { if (it) "By app" else "By type" },
                    { container.appScope.launch { container.settingsStore.setGroupByApp(it) } },
                    Modifier.entrance(entrance, 1).padding(bottom = 14.dp)
                )
            }
            if (byApp) {
                itemsIndexed(apps.orEmpty(), key = { _, row -> row.packageName }) { i, row ->
                    InsetGroup(Modifier.entrance(entrance, i + 2).padding(bottom = 10.dp)) {
                        GroupCell(
                            { AppIcon(row.packageName, row.appLabel) }, row.appLabel,
                            row.totalCount, row.newCount, row.latestTimestampMs, row.previewLines, hidePreviews
                        ) { onOpenApp(row) }
                    }
                }
                return@AppleScreen
            }
            itemsIndexed(current.categories, key = { _, row -> row.category }) { i, row ->
                InsetGroup(Modifier.entrance(entrance, i + 1).padding(bottom = 10.dp)) {
                    GroupCell(
                        { Image(painterResource(row.category.iconRes(Apple.colors.isMono)), null, Modifier.size(46.dp)) },
                        row.category.displayName,
                        row.totalCount, row.newCount, row.latestTimestampMs, row.previewLines, hidePreviews
                    ) { onOpenCategory(row.category) }
                }
            }
        }
    }

    menuTarget?.let { ItemMenu(container, actions, it, hidePreviews) { menuTarget = null } }
}

@Composable
private fun InboxWelcome(
    accessGranted: Boolean,
    reconnecting: Boolean,
    onSetup: () -> Unit,
    onSettings: () -> Unit,
    onAddWidget: () -> Unit,
    onRecent: () -> Unit
) {
    val c = Apple.colors
    InsetGroup {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Image(
                painterResource(R.drawable.glance_peek), null, colorFilter = Apple.artFilter, modifier =
                // The art is cut flat on the right, so it leans in from the card edge.
                Modifier.align(Alignment.End).offset(x = 20.dp).height(120.dp)
            )
            Spacer(Modifier.size(12.dp))
            Text(
                when {
                    !accessGranted -> "Bring your alerts together"
                    reconnecting -> "Updates paused"
                    else -> "Nothing new here"
                },
                style = AppleType.title, color = c.label
            )
            Spacer(Modifier.size(6.dp))
            Text(
                when {
                    !accessGranted -> "Review what NotiGlance reads and try the sample inbox before turning on access."
                    reconnecting -> "Android is reconnecting the listener. If updates stay paused, check notification access in Settings."
                    else -> "New alerts will appear by category. You can find older saved alerts in Recent."
                },
                style = AppleType.body, color = c.secondaryLabel
            )
            Spacer(Modifier.size(18.dp))
            when {
                !accessGranted -> PrimaryButton("Review setup", onSetup, Modifier.fillMaxWidth())
                reconnecting -> PrimaryButton("Check settings", onSettings, Modifier.fillMaxWidth())
                else -> PrimaryButton("View recent", onRecent, Modifier.fillMaxWidth())
            }
        }
        Separator()
        SettingRow("Add widget to home screen", titleColor = c.tint, showChevron = true, onClick = onAddWidget)
    }
}

@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
    backdrop: GlassBackdrop,
    appOnly: Boolean,
    modifier: Modifier = Modifier
) {
    val c = Apple.colors
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Row(
        modifier.heightIn(min = 54.dp).glass(backdrop, CircleShape).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(ImageVector.vectorResource(R.drawable.ic_search), contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                imeAction = androidx.compose.ui.text.input.ImeAction.Search
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
            textStyle = AppleType.body.copy(color = c.label),
            cursorBrush = SolidColor(c.tint),
            modifier = Modifier.weight(1f).semantics { contentDescription = if (appOnly) "Search by app name" else "Search notifications" },
            decorationBox = { field ->
                Box(Modifier.padding(vertical = 13.dp)) {
                    if (query.isEmpty()) Text(if (appOnly) "Find app" else "Search", style = AppleType.body, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
            }
        )
        if (query.isNotEmpty()) {
            PressableBox(onClick = { onChange("") }, modifier = Modifier.size(48.dp)) {
                Icon(ImageVector.vectorResource(R.drawable.ic_close), "Clear search", tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
    }
}

@Composable
private fun <T> InboxTabs(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val c = Apple.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp)
            .horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { option ->
            val active = selected == option
            val fill by animateColorAsState(if (active) c.tint else c.tile, tween(180), label = "tabFill")
            val text by animateColorAsState(if (active) c.onTint else c.label, tween(180), label = "tabText")
            Box(
                Modifier.clip(CircleShape).background(fill)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(option) })
                    .heightIn(min = 48.dp).padding(horizontal = 13.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(option), style = AppleType.subhead.copy(fontWeight = FontWeight.SemiBold),
                    color = text)
            }
        }
    }
}

@Composable
private fun GroupCell(
    icon: @Composable () -> Unit,
    title: String,
    totalCount: Int,
    newCount: Int,
    latestTimestampMs: Long,
    previewLines: List<String>,
    hidePreviews: Boolean,
    onClick: () -> Unit
) {
    val c = Apple.colors
    Cell(onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = AppleType.headline.copy(fontSize = 18.sp), color = c.label)
                    Text("${totalCount} saved · ${formatRelativeTime(latestTimestampMs)}",
                        style = AppleType.footnote, color = c.secondaryLabel)
                }
                AnimatedContent(
                    targetState = newCount,
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(appleSpring(), initialScale = 0.6f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.6f))
                    },
                    contentAlignment = Alignment.CenterEnd,
                    label = "newBadge"
                ) { count ->
                    if (count > 0) {
                        Text("+$count", style = AppleType.subhead.copy(fontWeight = FontWeight.Bold),
                            color = c.onTint,
                            modifier = Modifier.padding(end = 4.dp).background(c.tint, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                .semantics { contentDescription = "$count new" })
                    }
                }
                Chevron()
            }
            if (!hidePreviews && previewLines.isNotEmpty()) {
                Spacer(Modifier.size(10.dp))
                previewLines.take(2).forEach { preview ->
                    val split = preview.indexOf(" · ")
                    val line = buildAnnotatedString {
                        if (split > 0) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = c.label)) {
                                append(preview.substring(0, split))
                            }
                            append(preview.substring(split))
                        } else append(preview)
                    }
                    Text(line, style = AppleType.subhead.copy(lineHeight = 22.sp), color = c.secondaryLabel,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun EmptyMessage(title: String, body: String, art: Int = R.drawable.glance_mail) {
    val entrance = rememberEntrance(title)
    Column(Modifier.entrance(entrance, 0).fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(art), null, colorFilter = Apple.artFilter, modifier = Modifier.size(176.dp, 88.dp))
        Spacer(Modifier.size(12.dp))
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

private enum class DetailFilter(val label: String) {
    ALL("All"), NEW("New"), PINNED("Pinned"), SHADE("In shade")
}

@Composable
private fun DetailScreen(
    container: AppContainer,
    actions: ItemActions,
    title: String,
    icon: @Composable () -> Unit,
    items: () -> Flow<List<NotificationItem>>,
    onCaughtUp: (suspend () -> Unit)?,
    hidePreviews: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val itemsFlow = remember { items() }
    val loaded by itemsFlow.collectAsState(initial = null)
    val ackFlow = remember { container.repository.observeAckStates() }
    val acks by ackFlow.collectAsState(initial = AckStateEntity("GLOBAL", 0L, 0L) to emptyMap())
    var menuTarget by remember { mutableStateOf<NotificationItem?>(null) }

    var filter by rememberSaveable { mutableStateOf(DetailFilter.ALL) }
    val all = loaded.orEmpty()
    val allNew = all.filter { it.isNew(acks.first.ackSequence, acks.second) }
    val filtered = when (filter) {
        DetailFilter.ALL -> all
        DetailFilter.NEW -> allNew
        DetailFilter.PINNED -> all.filter { it.isPinned }
        DetailFilter.SHADE -> all.filter { it.isActiveInShade }
    }
    val (newItems, earlier) = filtered.partition { it.isNew(acks.first.ackSequence, acks.second) }

    val swipe = rememberSwipePrefs(container)
    val entrance = rememberEntrance(filter, ready = loaded != null)
    AppleScreen(
        title = title,
        leading = icon,
        listState = key(filter) { rememberLazyListState() },
        subtitle = if (loaded == null) null else "${allNew.size} new · ${all.size} saved",
        onBack = onBack,
        actions = {
            if (onCaughtUp != null && allNew.isNotEmpty() && (filter == DetailFilter.ALL || filter == DetailFilter.NEW)) {
                PressableBox(
                    onClick = {
                        container.appScope.launch {
                            onCaughtUp()
                            container.widgetRefresher.refreshImmediate()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape).background(Apple.colors.tile).padding(horizontal = 18.dp)
                ) { Text("Caught up", style = AppleType.headline, color = Apple.colors.tint) }
            }
        }
    ) {
        item { InboxTabs(DetailFilter.entries, filter, { it.label }) { filter = it } }
        if (loaded != null && filtered.isEmpty() && all.isNotEmpty()) {
            item {
                when (filter) {
                    DetailFilter.NEW -> EmptyMessage("Caught up", "All saved notifications are still available under All.")
                    DetailFilter.PINNED -> EmptyMessage("Nothing pinned", "Use the options menu on a notification to pin it.")
                    DetailFilter.SHADE -> EmptyMessage("Shade is clear", "No saved items here are in the notification shade.")
                    else -> Unit
                }
            }
        } else if (loaded?.isEmpty() == true) {
            item { EmptyMessage("Nothing saved", "$title notifications will show up here.") }
        }
        if (newItems.isNotEmpty()) {
            item { SectionHeader("New · ${newItems.size}") }
            notificationRows(newItems, { true }, { openItem(container, context, it) }, { menuTarget = it }, actions, entrance, hidePreviews, swipe)
        }
        if (earlier.isNotEmpty()) {
            item { SectionHeader("Earlier · ${earlier.size}") }
            notificationRows(earlier, { false }, { openItem(container, context, it) }, { menuTarget = it }, actions, entrance, hidePreviews, swipe, hint = newItems.isEmpty())
        }
        if (filtered.isNotEmpty()) item { SectionFooter("Swipe ${swipe.fileSide} to archive, ${swipe.deleteSide} to delete.") }
    }

    menuTarget?.let { ItemMenu(container, actions, it, hidePreviews) { menuTarget = null } }
}

private class SwipePrefs(val swapped: Boolean, val onHintShown: (() -> Unit)?) {
    val fileSide get() = if (swapped) "left" else "right"
    val deleteSide get() = if (swapped) "right" else "left"
}

@Composable
private fun rememberSwipePrefs(container: AppContainer): SwipePrefs {
    val settings = container.settingsStore.settingsFlow.collectAsState(initial = null).value
    return remember(settings?.swapSwipes, settings?.swipeHintSeen) {
        SwipePrefs(
            swapped = settings?.swapSwipes == true,
            onHintShown = if (settings?.swipeHintSeen == false) {
                { container.appScope.launch { container.settingsStore.setSwipeHintSeen() } }
            } else null
        )
    }
}

private fun LazyListScope.notificationRows(
    list: List<NotificationItem>,
    isNew: (NotificationItem) -> Boolean,
    onOpen: (NotificationItem) -> Unit,
    onMenu: (NotificationItem) -> Unit,
    actions: ItemActions,
    entrance: Entrance,
    hidePreviews: Boolean,
    swipe: SwipePrefs,
    hint: Boolean = true
) {
    itemsIndexed(list, key = { _, item -> item.notificationKey }) { i, item ->
        val remove = deleteAction { actions.delete(item, SWIPE_EXIT_MS) }
        val file = if (item.isDismissedFromOverview) unarchiveAction { actions.unarchive(item, SWIPE_EXIT_MS) }
        else archiveAction { actions.archive(item, SWIPE_EXIT_MS) }
        SwipeRow(
            right = if (swipe.swapped) remove else file, left = if (swipe.swapped) file else remove,
            onHintShown = swipe.onHintShown.takeIf { hint && i == 0 },
            modifier = Modifier.entrance(entrance, i)
        ) {
            Column {
                NotificationCell(item, isNew(item), hidePreviews, { onOpen(item) }, { onMenu(item) },
                    // Swiping isn't available to screen reader or switch users.
                    Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(if (item.isDismissedFromOverview) "Move to inbox" else "Archive") {
                                if (item.isDismissedFromOverview) actions.unarchive(item) else actions.archive(item)
                                true
                            },
                            CustomAccessibilityAction("Delete") { actions.delete(item); true }
                        )
                    })
            }
        }
    }
}

@Composable
private fun NotificationCell(item: NotificationItem, isNew: Boolean, hidePreviews: Boolean, onOpen: () -> Unit, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val c = Apple.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cell(modifier = modifier.weight(1f), onClick = onOpen) {
            Image(painterResource(item.category.iconRes(Apple.colors.isMono)), item.category.displayName, Modifier.size(44.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.appLabel, style = AppleType.footnote.copy(fontWeight = FontWeight.SemiBold),
                        color = c.secondaryLabel, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.isDismissedFromOverview) {
                        Icon(ImageVector.vectorResource(R.drawable.ic_archive), "Archived", tint = c.secondaryLabel, modifier = Modifier.size(16.dp))
                    }
                    if (item.isPinned) {
                        Icon(ImageVector.vectorResource(R.drawable.ic_pin), "Pinned", tint = c.secondaryLabel, modifier = Modifier.size(16.dp))
                    }
                    if (isNew) {
                        Box(Modifier.padding(start = 6.dp).size(9.dp).background(c.tint, CircleShape)
                            .semantics { contentDescription = "New" })
                    }
                    Text(formatRelativeTime(item.lastUpdatedAtMs), style = AppleType.footnote, color = c.secondaryLabel,
                        modifier = Modifier.padding(start = 8.dp))
                }
                if (!hidePreviews) {
                    Text(item.title, style = if (isNew) AppleType.headline else AppleType.body, color = c.label,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (item.textPreview.isNotBlank()) {
                        Text(item.textPreview, style = AppleType.subhead, color = c.secondaryLabel,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        PressableBox(onClick = onMenu, modifier = Modifier.size(48.dp)) {
            Icon(ImageVector.vectorResource(R.drawable.ic_more), if (hidePreviews) "Options for ${item.appLabel}" else "Preview and options for ${item.title}", tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ItemMenu(container: AppContainer, actions: ItemActions, item: NotificationItem, hidePreviews: Boolean = false, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // The options sheet is also the in-app full preview. Private mode reveals no content.
    LaunchedEffect(item.notificationKey, item.lastEventSequence, hidePreviews) {
        if (!hidePreviews) markPreviewSeen(container, item)
    }
    var confirmingHide by remember(item.notificationKey) { mutableStateOf(false) }
    var choosingCategory by remember(item.notificationKey) { mutableStateOf(false) }
    // appScope, because this dialog leaves composition as soon as an action is picked
    fun run(block: suspend () -> Unit) {
        container.appScope.launch {
            block()
            container.widgetRefresher.refreshImmediate()
        }
        onDismiss()
    }

    if (confirmingHide) {
        AppleAlert(
            title = "Hide ${item.appLabel}?",
            message = "This deletes all saved notifications from this app, including pins. New ones will be ignored until you unhide the app in Settings.",
            actions = listOf(
                AlertAction("Hide and delete", destructive = true) {
                    run { container.repository.setAppHidden(item.packageName, true) }
                },
                AlertAction("Cancel", bold = true, onClick = onDismiss)
            ),
            onDismiss = onDismiss
        )
    } else if (choosingCategory) {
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
            title = if (hidePreviews) item.appLabel else item.title,
            message = if (hidePreviews) item.category.displayName else
                listOf(item.appLabel, item.textPreview).filter { it.isNotBlank() }.joinToString("\n\n"),
            actions = listOf(
                AlertAction(if (item.isPinned) "Unpin" else "Pin") {
                    run { container.repository.togglePin(item.notificationKey, !item.isPinned) }
                },
                if (item.isDismissedFromOverview) AlertAction("Move to inbox") { actions.unarchive(item); onDismiss() }
                else AlertAction("Archive") { actions.archive(item); onDismiss() },
                AlertAction("Move ${item.appLabel} to…") { choosingCategory = true },
                AlertAction("Notification settings") {
                    onDismiss()
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, item.packageName)
                    runCatching { context.startActivity(intent) }.onFailure {
                        Toast.makeText(context, "Notification settings unavailable", Toast.LENGTH_SHORT).show()
                    }
                },
                AlertAction("Hide ${item.appLabel}…") { confirmingHide = true },
                AlertAction("Delete", destructive = true) { actions.delete(item); onDismiss() },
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
    val rulesFlow = remember { container.repository.observeAppRules() }
    val rules by rulesFlow.collectAsState(initial = emptyList())
    val listenerStatus by container.repository.listenerStatus.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    val entrance = rememberEntrance()
    AppleScreen(title = "Settings", onBack = onBack) {
        pageItem(entrance, 0) {
            val connected = accessGranted && listenerStatus == ListenerStatus.CONNECTED
            InsetGroup {
                Cell(onClick = { openNotificationAccessSettings(context) }) {
                    IconTile(ImageVector.vectorResource(R.drawable.ic_bell))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Notification access", style = AppleType.headline, color = c.label)
                        Text(
                            when {
                                !accessGranted -> "Off · Tap to enable"
                                connected -> "Listening on this device"
                                else -> "Reconnecting"
                            },
                            style = AppleType.subhead, color = c.secondaryLabel
                        )
                    }
                    Chevron()
                }
            }
        }
        pageItem(entrance, 1) {
            SectionHeader("Look")
            SegmentedControl(listOf(false, true), c.isMono, { if (it) "Black & white" else "Blue" }, {
                container.appScope.launch { container.setMonochrome(it) }
            })
            SectionFooter("Also changes the widget. Light or dark follows your phone.")
            SectionHeader("Swipe actions")
            InsetGroup {
                ToggleRow("Swap swipe directions", settings.swapSwipes) {
                    container.appScope.launch { container.settingsStore.setSwapSwipes(it) }
                }
            }
            SectionFooter(
                if (settings.swapSwipes) "Left archives, right deletes."
                else "Right archives, left deletes. Swap them if the Back gesture gets in the way."
            )
            SectionHeader("Notification shade")
            InsetGroup {
                ToggleRow("Dismiss after saving", settings.dismissAfterSavingSinceMs != null) {
                    container.appScope.launch { container.settingsStore.setDismissAfterSaving(it) }
                }
            }
            SectionFooter(
                "Saves a preview, then removes eligible alerts and their quick actions. Calls, alarms, detected codes and ongoing alerts stay in the shade."
            )
            SectionFooter(
                "For fewer interruptions, choose Notification settings from an item’s menu and set alerts to Silent. Keep notifications enabled."
            )
        }
        pageItem(entrance, 2) {
            SectionHeader("Home screen widget")
            WidgetPreviewCard(themeMode = settings.widgetThemeMode, compact = true, hidePreviews = settings.hideWidgetPreviews)
            Spacer(Modifier.size(12.dp))
            SegmentedControl(WidgetThemeMode.entries, settings.widgetThemeMode, { it.displayName }, onSelectTheme)
            Spacer(Modifier.size(10.dp))
            InsetGroup {
                ToggleRow("Hide widget previews", settings.hideWidgetPreviews) { hide ->
                    container.appScope.launch {
                        container.settingsStore.setHideWidgetPreviews(hide)
                        container.widgetRefresher.refreshImmediate()
                    }
                }
                Separator()
                SettingRow("Add widget to home screen", titleColor = c.tint, showChevron = true) {
                    requestPinWidget(context)
                }
            }
            SectionFooter("Hide message text on the home screen. The eye in Inbox controls previews inside the app.")
        }
        pageItem(entrance, 3) {
            SectionHeader("Privacy and filters")
            InsetGroup {
                ToggleRow("Skip verification codes", settings.hideSensitiveOtp) {
                    container.appScope.launch { container.settingsStore.setHideSensitiveOtp(it) }
                }
                Separator()
                ToggleRow("Skip media and progress", settings.filterOngoingNoise) {
                    container.appScope.launch { container.settingsStore.setFilterOngoingNoise(it) }
                }
            }
            SectionFooter("Skipped alerts aren't saved. Changes apply to incoming notifications.")
        }
        pageItem(entrance, 4) {
            SectionHeader("Keep history for")
            SegmentedControl(
                listOf(1, 3, 7, 14, 30),
                settings.retentionDays,
                { "${it}d" },
                { container.appScope.launch { container.settingsStore.setRetentionDays(it) } }
            )
        }
        item { SectionFooter("Pinned notifications stay until you unpin or delete them.") }
        if (rules.isNotEmpty()) {
            pageItem(entrance, 5) {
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
                                container.appScope.launch {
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
            pageItem(entrance, 6) {
                fun inject(vararg batches: List<RawNotificationInput>) {
                    container.appScope.launch {
                        // Samples reuse their keys. Forget earlier deletions so they can be added again.
                        batches.forEach { batch -> batch.forEach { container.repository.onNotificationRemovedFromShade(it.notificationKey) } }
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
        pageItem(entrance, 7) {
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
                    container.appScope.launch {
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

private fun LazyListScope.pageItem(entrance: Entrance, index: Int, content: @Composable () -> Unit) =
    item { Column(Modifier.entrance(entrance, index)) { content() } }

// ---- Helpers --------------------------------------------------------------------------------

private fun markPreviewSeen(container: AppContainer, item: NotificationItem) {
    if (item.seenSequence >= item.lastEventSequence) return
    container.appScope.launch {
        if (container.repository.markSeen(item)) container.widgetRefresher.requestRefresh()
    }
}

private fun openItem(container: AppContainer, context: Context, item: NotificationItem) {
    if (container.pendingIntentCache.openNotificationOrApp(context, item.notificationKey, item.packageName)) {
        markPreviewSeen(container, item)
    } else {
        Toast.makeText(context, "Couldn't open the source app", Toast.LENGTH_SHORT).show()
    }
}

private fun openNotificationAccessSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }.onFailure {
        Toast.makeText(context, "Search Android settings for Notification access.", Toast.LENGTH_LONG).show()
    }
}

private fun requestPinWidget(context: Context) {
    val requested = runCatching {
        val manager = AppWidgetManager.getInstance(context)
        manager?.isRequestPinAppWidgetSupported == true &&
            manager.requestPinAppWidget(ComponentName(context, NotiGlanceWidgetReceiver::class.java), null, null)
    }.getOrDefault(false)
    if (!requested) {
        Toast.makeText(context, "Add NotiGlance from your home screen’s widget list.", Toast.LENGTH_LONG).show()
    }
}

private fun formatTime(context: Context, epochMs: Long): String {
    val format = if (android.text.format.DateUtils.isToday(epochMs)) {
        android.text.format.DateFormat.getTimeFormat(context)
    } else android.text.format.DateFormat.getDateFormat(context)
    return format.format(Date(epochMs))
}

private fun formatRelativeTime(epochMs: Long): String {
    val mins = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L) / 60_000L
    return when {
        mins < 1L -> "now"
        mins < 60L -> "${mins}m"
        mins < 1440L -> "${mins / 60L}h"
        else -> "${mins / 1440L}d"
    }
}
