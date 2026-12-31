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
1. `NotificationListenerService` -> `StatusBarNotificationExtractor` -> `NotificationRepository.ingest()`.
2. `NotificationRepository` runs pure-Kotlin `OtpDetector` + `NotificationClassifier`, checks `contentHash` to avoid false `+1 new` on silent re-posts, assigns a monotonic `eventSequence` inside a Room transaction, and commits.
3. `DebouncedWidgetRefresher` coalesces bursts and calls `NotiGlanceWidget().updateAll(context)`.
4. `NotiGlanceWidget` reads the latest overview directly via `NotificationRepository.buildWidgetSnapshot(sizeClass)` and renders `RemoteViews` via Glance.
5. Tapping **Caught up** runs `CaughtUpActionCallback` -> atomically advances `ackSequence` to `max(currentMaxSeq, ackSequence)` -> refreshes all widget instances immediately.
