# NotiGlance Architecture

## Package Map (`io.github.ramenagii.notiglance`)
- `domain/` — **Pure Kotlin (zero `android.*` imports)**:
  - `model/`: `CategoryId`, `DensityMode`, `WidgetSizeClass`, `RawNotificationInput`, `NotificationItem`, `WidgetOverviewSnapshot`, `CategoryRowModel`, `AppRule`, `UserSettings`, `ListenerStatus`.
  - `engine/`: `OtpDetector`, `NotificationClassifier`, `NotificationNormalizer`, `AdaptiveDensityEngine`.
- `data/` — **Local Persistence**:
  - `db/`: `NotiGlanceDatabase` (Room), `NotificationRecordEntity`, `AckStateEntity`, `AppRuleEntity`, `SequenceCounterEntity`, DAOs.
  - `prefs/`: `SettingsStore` (DataStore Preferences).
  - `NotificationRepository.kt`: Transactional ingestion, deduplication, monotonic sequence generation, atomic `acknowledgeAll()` / `acknowledgeCategory()`, overview snapshot computation, and retention pruning.
  - `RetentionPrunerWorker.kt`: WorkManager 12-hour periodic cleanup.
- `service/` — **Android Notification Integration**:
  - `NotiGlanceNotificationListenerService.kt`: Captures posted/removed notifications, reconciles active shade notifications on connect, requests rebind on disconnect.
  - `StatusBarNotificationExtractor.kt`: Defensive extraction of `MessagingStyle`, `BigTextStyle`, `InboxStyle`, channel metadata, group summary flags, and Android 15+ redaction detection.
  - `PendingIntentCache.kt`: In-memory cache of active `PendingIntent`s (cleared on removal) with package-launch fallback.
  - `DebouncedWidgetRefresher.kt`: Coroutine-based event coalescer (500ms debounce, 1500ms max wait) for battery-efficient Glance updates.
  - `BootCompletedReceiver.kt`: Restores widget state after device reboot.
- `widget/` — **Jetpack Glance Home Screen Widget**:
  - `NotiGlanceWidget.kt`: `SizeMode.Responsive` Glance widget with Material 3 dynamic colors, non-color newness cues (`●` + `+N` + bold), permission/disconnected/empty/caught-up states.
  - `NotiGlanceWidgetReceiver.kt`: `GlanceAppWidgetReceiver`.
  - `CaughtUpActionCallback.kt`: Invokes atomic `acknowledgeAll()` and triggers immediate widget update.
- `ui/` — **Jetpack Compose Companion App**:
  - `MainActivity.kt` & `NotiGlanceApp.kt`: Navigation between Onboarding (with Prominent Disclosure), Overview, Category Detail (deep-linked from widget), Settings/Privacy/Diagnostics, and Debug Synthetic Generator.
- `debug/` (`app/src/debug/`) — **Debug-only Synthetic Notification Generator** for deterministic testing without private notifications.

## Data Flow
Live posts, removals and reconciliation run through a single consumer to preserve callback order. Optional dismissal applies only to live posts newer than the persisted opt-in time. After a successful Room write, the listener checks eligibility and compares the current Android post with the captured version before requesting dismissal. Android cancels by key, so a replacement between the final read and cancellation remains possible. Removal marks the saved item inactive and evicts the pending intent. It never acknowledges the item.

1. `NotificationListenerService` -> `StatusBarNotificationExtractor` -> `NotificationRepository.ingest()`.
2. `NotificationRepository` runs pure-Kotlin `OtpDetector` + `NotificationClassifier`, checks `contentHash` to avoid false `+1 new` on silent re-posts, assigns a monotonic `eventSequence` inside a Room transaction, and commits.
3. `DebouncedWidgetRefresher` coalesces bursts. When widgets exist, it advances an in-memory revision observed by active compositions and calls `updateAll` to wake inactive widgets.
4. `NotiGlanceWidget` shares a state flow across responsive layouts in each session. `buildWidgetSnapshots` reads records and acknowledgment boundaries in a single Room transaction before computing all size variants.
5. Tapping **Caught up** runs `CaughtUpActionCallback` -> atomically advances `ackSequence` to `max(currentMaxSeq, ackSequence)` -> refreshes all widget instances immediately.

## Preview privacy

Room version 3 adds `seen_sequence` to each saved notification. Existing records start at zero. Opening a visible preview or successfully dispatching a source launch writes the displayed event sequence only if the key and sequence still match. The latest of this value and the two acknowledgment boundaries determines newness for the inbox, app groups and widget. An identical repost keeps its read state.

Pending delete handles are valid for a single undo. Clear history, hiding an app and a subsequent deletion of the same alert or chat invalidate relevant handles inside Room transactions. Inactive deletion markers expire during retention cleanup. Active markers continue suppressing replay on reconnect.

The inbox eye control applies to the current activity session. In this mode search matches only app labels, so a match cannot reveal hidden message text. The independent widget setting persists in DataStore. The density engine omits preview strings when building private widget snapshots. Hidden-app rules are checked inside the same transaction as ingestion so hiding an app cannot race a later insert from an earlier rules lookup.

## Startup

- The sample inbox uses static data. Without notification access a background file check skips DataStore on fresh installs. Returning users who finished or skipped setup go directly to the inbox. A category deep link takes priority. Opening the widget style picker or settings starts observing preferences. The repository, Room database and pending intents are lazy.
- The first database access schedules unique periodic cleanup. On process creation a background check also schedules it if a database already exists. This covers upgrades and restarts that have no new posts.
- UI queries defer DAO lookup and snapshot construction to IO collection. Returning from Android settings rechecks access. Launching with access revoked requests a refresh to clear stale widget previews.
- The activity opts into hardware acceleration on devices above 2 GiB that Android does not classify as low RAM. On constrained devices it uses software rendering and a solid fallback for glass controls. Test scrolling on physical devices before tuning the cutoff.
- The local benchmark variant shares the release optimizer and includes the app's baseline profile. Its separate application ID and debug signing key keep it independent of release installs.
