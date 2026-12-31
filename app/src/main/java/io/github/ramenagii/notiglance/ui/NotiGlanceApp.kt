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
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import io.github.ramenagii.notiglance.R
import io.github.ramenagii.notiglance.widget.widgetIconRes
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Date

private sealed interface Screen : java.io.Serializable {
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
                    accessGranted = accessGranted,
                    hidePreviews = hidePreviews,
                    onTogglePreviews = { hidePreviews = !hidePreviews },
                    onOpenCategory = { currentScreen = Screen.CategoryDetail(it) },
                    onOpenSettings = { currentScreen = Screen.Settings },
                    onEnableAccess = { currentScreen = Screen.Onboarding }
                )

                is Screen.CategoryDetail -> CategoryDetailScreen(container, screen.category, hidePreviews, goHome)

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
}

// ---- Overview -------------------------------------------------------------------------------

private enum class InboxTab(val label: String) {
    GROUPS("Categories"), RECENT("Recent"), PINNED("Pinned")
}

@Composable
private fun OverviewScreen(
    container: AppContainer,
    accessGranted: Boolean,
    hidePreviews: Boolean,
    onTogglePreviews: () -> Unit,
    onOpenCategory: (CategoryId) -> Unit,
    onOpenSettings: () -> Unit,
    onEnableAccess: () -> Unit
) {
    val context = LocalContext.current
    val snapshotFlow = remember { container.repository.observeOverviewSnapshot() }
    val snapshot by snapshotFlow.collectAsState(initial = null)
    // Never serialize search terms into Android saved state.
    var query by remember(hidePreviews) { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(InboxTab.GROUPS) }
    val term = query.trim()
    val searching = term.isNotEmpty()
    val pinned = tab == InboxTab.PINNED && !searching
    val results = if (searching || tab != InboxTab.GROUPS) key(term, pinned, hidePreviews) {
        remember {
            combine(
                if (pinned) container.repository.observePinnedItems() else kotlinx.coroutines.flow.flow {
                    if (searching) kotlinx.coroutines.delay(150)
                    container.repository.searchItems(term, appOnly = searching && hidePreviews)
                        .collect { emit(it) }
                },
                container.repository.observeAckStates()
            ) { items, (global, categories) ->
                items to items.filter { it.isNew(global.ackSequence, categories) }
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
        tab == InboxTab.RECENT -> "Latest saved notifications"
        current == null -> " "
        !accessGranted && current.totalCount == 0 -> "Notification access is off"
        current.listenerStatus == ListenerStatus.DISCONNECTED && accessGranted -> "Reconnecting…"
        newCount > 0 && current.globalAckWallTimeMs > 0L ->
            "$newCount new since ${formatTime(context, current.globalAckWallTimeMs)}"
        newCount > 0 -> "$newCount new · ${current.totalCount} saved"
        current.totalCount > 0 -> "Caught up · ${current.totalCount} saved"
        else -> "No notifications yet"
    }

    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    AppleScreen(
        title = if (searching) "Search" else "Inbox",
        listState = key(searching, tab) { rememberLazyListState() },
        subtitle = subtitle,
        actions = { backdrop ->
            GlassIconButton(
                backdrop,
                if (hidePreviews) ImageVector.vectorResource(R.drawable.ic_eye_off) else ImageVector.vectorResource(R.drawable.ic_eye),
                if (hidePreviews) "Show previews" else "Hide previews"
            ) { onTogglePreviews() }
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
                SearchField(query, { query = it }, backdrop, hidePreviews, Modifier.weight(1f))
                AnimatedVisibility(
                    visible = newCount > 0 && !searching && !pinned,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(180))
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
                    else if (pinned) EmptyMessage("Nothing pinned", "Open a notification’s options and choose Pin to keep it here.")
                    else EmptyMessage("Nothing saved", "Your latest notifications will appear here.")
                }
            } else {
                notificationRows(
                    found,
                    { it.notificationKey in newKeys },
                    { openItem(container, context, it) },
                    { menuTarget = it },
                    hidePreviews
                )
            }
            return@AppleScreen
        }
        if (current != null) {
            itemsIndexed(current.categories, key = { _, row -> row.category }) { _, row ->
                InsetGroup(Modifier.padding(bottom = 10.dp)) {
                    CategoryCell(row, hidePreviews) { onOpenCategory(row.category) }
                }
            }
        }
    }

    menuTarget?.let { ItemMenu(container, it, hidePreviews) { menuTarget = null } }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryId.FIXED_ORDER.take(4).forEach { category ->
                    Image(painterResource(category.widgetIconRes), null, Modifier.size(36.dp))
                }
            }
            Spacer(Modifier.size(18.dp))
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
        modifier.heightIn(min = 50.dp).glass(backdrop, CircleShape).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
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
                Icon(Icons.Rounded.Close, "Clear search", tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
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
            Box(
                Modifier.clip(CircleShape).background(if (active) c.label else c.cell)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(option) })
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(option), style = AppleType.subhead.copy(fontWeight = FontWeight.SemiBold),
                    color = if (active) c.background else c.label)
            }
        }
    }
}

private val CategoryId.accent: Color
    get() = when (this) {
        CategoryId.PEOPLE -> Color(0xFF0069D9)
        CategoryId.WORK -> Color(0xFF6951C7)
        CategoryId.MONEY -> Color(0xFF087D58)
        CategoryId.DELIVERIES -> Color(0xFFBA530B)
        CategoryId.UPDATES -> Color(0xFFB73373)
        CategoryId.OTHERS -> Color(0xFF596579)
    }

@Composable
private fun CategoryCell(row: CategoryRowModel, hidePreviews: Boolean, onClick: () -> Unit) {
    val c = Apple.colors
    Cell(onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(row.category.widgetIconRes), null, Modifier.size(36.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.category.displayName, style = AppleType.headline.copy(fontSize = 18.sp), color = c.label)
                    Text("${row.totalCount} saved · ${formatRelativeTime(row.latestTimestampMs)}",
                        style = AppleType.footnote, color = c.secondaryLabel)
                }
                if (row.hasNew) {
                    Text("+${row.newCount}", style = AppleType.subhead.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.background(row.category.accent, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .semantics { contentDescription = "${row.newCount} new" })
                    Spacer(Modifier.width(4.dp))
                }
                Chevron()
            }
            if (!hidePreviews && row.previewLines.isNotEmpty()) {
                Spacer(Modifier.size(10.dp))
                row.previewLines.take(2).forEach { preview ->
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
private fun EmptyMessage(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(ImageVector.vectorResource(R.drawable.ic_inbox), null, tint = Apple.colors.tint, modifier = Modifier.size(48.dp))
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
private fun CategoryDetailScreen(
    container: AppContainer,
    category: CategoryId,
    hidePreviews: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val itemsFlow = remember(category) { container.repository.observeCategoryItems(category) }
    val loaded by itemsFlow.collectAsState(initial = null)
    val ackFlow = remember { container.repository.observeAckStates() }
    val acks by ackFlow.collectAsState(initial = AckStateEntity("GLOBAL", 0L, 0L) to emptyMap())
    var menuTarget by remember { mutableStateOf<NotificationItem?>(null) }

    var filter by rememberSaveable(category) { mutableStateOf(DetailFilter.ALL) }
    val all = loaded.orEmpty()
    val allNew = all.filter { it.isNew(acks.first.ackSequence, acks.second) }
    val filtered = when (filter) {
        DetailFilter.ALL -> all
        DetailFilter.NEW -> allNew
        DetailFilter.PINNED -> all.filter { it.isPinned }
        DetailFilter.SHADE -> all.filter { it.isActiveInShade }
    }
    val (newItems, earlier) = filtered.partition { it.isNew(acks.first.ackSequence, acks.second) }

    AppleScreen(
        title = category.displayName,
        listState = key(filter) { rememberLazyListState() },
        subtitle = if (loaded == null) null else "${allNew.size} new · ${all.size} saved",
        onBack = onBack,
        actions = { backdrop ->
            if (allNew.isNotEmpty() && (filter == DetailFilter.ALL || filter == DetailFilter.NEW)) {
                PressableBox(
                    onClick = {
                        container.appScope.launch {
                            container.repository.acknowledgeCategory(category)
                            container.widgetRefresher.refreshImmediate()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).glass(backdrop, CircleShape).padding(horizontal = 16.dp)
                ) { Text("Caught up", style = AppleType.headline, color = Apple.colors.label) }
            }
        }
    ) {
        item { InboxTabs(DetailFilter.entries, filter, { it.label }) { filter = it } }
        if (loaded != null && filtered.isEmpty() && all.isNotEmpty()) {
            item {
                when (filter) {
                    DetailFilter.NEW -> EmptyMessage("Caught up", "All saved notifications are still available under All.")
                    DetailFilter.PINNED -> EmptyMessage("Nothing pinned", "Use the options menu on a notification to pin it.")
                    DetailFilter.SHADE -> EmptyMessage("Shade is clear", "No saved items in this category are in the notification shade.")
                    else -> Unit
                }
            }
        } else if (loaded?.isEmpty() == true) {
            item { EmptyMessage("Nothing saved", "${category.displayName} notifications will show up here.") }
        }
        if (newItems.isNotEmpty()) {
            item { SectionHeader("New · ${newItems.size}") }
            notificationRows(newItems, { true }, { openItem(container, context, it) }, { menuTarget = it }, hidePreviews)
        }
        if (earlier.isNotEmpty()) {
            item { SectionHeader("Earlier · ${earlier.size}") }
            notificationRows(earlier, { false }, { openItem(container, context, it) }, { menuTarget = it }, hidePreviews)
        }
    }

    menuTarget?.let { ItemMenu(container, it, hidePreviews) { menuTarget = null } }
}

private fun LazyListScope.notificationRows(
    list: List<NotificationItem>,
    isNew: (NotificationItem) -> Boolean,
    onOpen: (NotificationItem) -> Unit,
    onMenu: (NotificationItem) -> Unit,
    hidePreviews: Boolean = false
) {
    itemsIndexed(list, key = { _, item -> item.notificationKey }) { i, item ->
        Column(
            Modifier
                .clip(groupShape(i, list.size))
                .background(Apple.colors.cell)
        ) {
            if (i > 0) Separator(inset = 16.dp)
            NotificationCell(item, isNew(item), hidePreviews, { onOpen(item) }, { onMenu(item) })
        }
    }
}

@Composable
private fun NotificationCell(item: NotificationItem, isNew: Boolean, hidePreviews: Boolean, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = Apple.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cell(modifier = Modifier.weight(1f), onClick = onOpen) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(item.category.widgetIconRes), item.category.displayName, Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(item.appLabel, style = AppleType.footnote.copy(fontWeight = FontWeight.SemiBold),
                        color = c.secondaryLabel, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.isPinned) {
                        Icon(ImageVector.vectorResource(R.drawable.ic_pin), "Pinned", tint = c.secondaryLabel, modifier = Modifier.size(16.dp))
                    }
                    if (isNew) {
                        Text("New", color = c.tint, style = AppleType.footnote.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(start = 6.dp))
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
            Icon(ImageVector.vectorResource(R.drawable.ic_more), "Options for ${if (hidePreviews) item.appLabel else item.title}", tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ItemMenu(container: AppContainer, item: NotificationItem, hidePreviews: Boolean = false, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var confirmingDelete by remember(item.notificationKey) { mutableStateOf(false) }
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

    if (confirmingDelete) {
        AppleAlert(
            title = "Delete saved alert?",
            message = "This removes the saved alert from NotiGlance. You can’t undo it.",
            actions = listOf(
                AlertAction("Delete", destructive = true) {
                    run { container.repository.deleteItem(item.notificationKey) }
                },
                AlertAction("Cancel", bold = true, onClick = onDismiss)
            ),
            onDismiss = onDismiss
        )
    } else if (confirmingHide) {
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
            message = if (hidePreviews) item.category.displayName else item.appLabel,
            actions = listOf(
                AlertAction(if (item.isPinned) "Unpin" else "Pin") {
                    run { container.repository.togglePin(item.notificationKey, !item.isPinned) }
                },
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
                AlertAction("Delete…", destructive = true) { confirmingDelete = true },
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

    AppleScreen(title = "Settings", onBack = onBack) {
        item {
            val connected = accessGranted && listenerStatus == ListenerStatus.CONNECTED
            InsetGroup {
                Cell(onClick = { openNotificationAccessSettings(context) }) {
                    Box(Modifier.size(42.dp).background(if (connected) c.tint else c.fill, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Notifications, null, tint = if (connected) c.onTint else c.label)
                    }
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
        item {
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
        item {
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
        item {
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
        item {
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

// ---- Helpers --------------------------------------------------------------------------------

private fun openItem(container: AppContainer, context: Context, item: NotificationItem) {
    if (!container.pendingIntentCache.openNotificationOrApp(context, item.notificationKey, item.packageName)) {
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
