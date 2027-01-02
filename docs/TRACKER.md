# Implementation Tracker

## Preview follow-up (2027-01-02)

- The widget header combines the owl, counts and Caught up. Private grids keep their last badge aligned. The picker image and settings preview reflect the new header.
- The app now uses a night window theme. Switch thumbs, tab selection and button labels have distinct colors across blue and monochrome palettes. Short setup screens scroll as one page.
- Opening a saved preview from **…** or dispatching a source launch marks only that revision seen. Hidden previews and passive scrolling leave dots intact. Room migrations from schemas 1 and 2 preserve history and default the new field to zero.
- Clear history, hiding an app and newer deletions invalidate older delete handles. Retention cleanup removes expired inactive deletion markers.
- 79 tests passed with debug assembly and lint. Lint reported 0 errors and 53 warnings including 20 complex vector paths. Render checks covered narrow onboarding, blue and monochrome inboxes, narrow and private widgets, system night mode and forced light at night.
- [ ] On a device, switch light and dark while a widget is placed, resize in both directions, and check buttons at 150% font scale with TalkBack. Check tab taps on a 2 GB device, real notification payloads, Android 15/16 code redaction and battery use.
- [ ] Install over 0.2.0 with a matching signing key. Check that a preview clears one dot across app and widget, a newer same-key message remains new, and a hidden preview leaves its dot. Check reconnection after dismissal.

## Swipe, motion and new artwork (2027-01-01, unreleased)

- Added swipe to archive or delete with Undo, an Archived tab, page entrances, an owl header that sleeps when caught up, and artwork from the asset sheet.
- Fixed a tab-tap crash on software-rendered phones, deleted alerts returning, same-title payments overwriting each other, misleading summaries, unskipped codes, keyword misfires and your own replies counting as new.
- Restyled to match the sheet: bundled Nunito font, separate floating cards, rounded icon tiles, pill menus. The widget now uses shape drawables, so it is round on Android 8–11 too.
- Groups can be switched between By type and By app. App pages have no "Caught up", because new markers are tracked per category.
- Added a Black & white look (Settings > Look) for the app and widget.
- Added a "Swap swipe directions" setting and a one-time swipe hint. The Categories tab is now Groups, so all four tabs fit at 360dp.
- Added `tools/Test-Tinydroid.ps1` (smoke-tests any APK, retrying compatibility modes) and a `preview` build type that installs beside the released app.
- The local release key does not match the one that signed v0.2.0. An update to the released app must be signed with that original key.
- `testDebugUnitTest assembleDebug lintDebug` passes. Swiping, Undo and the Archived tab were exercised in Tinydroid with sample alerts.
- [ ] On a phone: swipe feel and haptics, left-edge Back gesture against swipe right, TalkBack actions, upgrade from 0.2.0 with real history, opening an alert on Android 14+, replying from the shade, launcher icon masks and the widget.

## Latest verification (2026-12-31)

### Visual assets

![Adaptive, in-app and themed icons alongside the empty inbox illustration](media/identity.png)

- The owl is drawn with Android vectors. The monochrome silhouette uses transparent eyes and a beak so launcher tinting preserves the face. The widget picker fallback uses a lossless WebP of a synthetic widget render.
- [ ] Check circular and squircle masks, system tinting and launcher splash on physical devices. Compare the legacy widget picker on Android 8–11 with the preview layout on Android 12+. Check large text and TalkBack in the empty inbox.

### Inbox and startup

- Added opt-in dismissal after a saved preview, Recent history, source notification settings, responsive widget headers and conversation key migration. See README for the limits of dismissal.
- 0.2.0 adds persistent setup completion, optional widget placement, independent widget and inbox privacy controls, app-only search when previews are hidden, and session checks for queued notifications. The inbox and widget renders in the README use synthetic content.
- `testDebugUnitTest assembleDebug assembleBenchmark lintDebug --max-workers=2 --offline --continue` ran 50 tests with no failures, 0 lint errors and 37 warnings. R8 warned about parsing Kotlin metadata. Both merged manifests exclude INTERNET and disable backups. The domain has no Android imports.
- Production updates require the existing release signing key. The local benchmark APK installs under its own package.
- Added an interactive first-run inbox, Pinned and category filters, matching widget icons, an active Glance refresh flow and one transactional read across widget sizes.

### 0.2.0 startup on the Android 37 emulator

- Medium Phone, 2048 MiB, two cores, SwiftShader, no notification access. During system-wide memory pressure the first candidate passed once and then Android killed it in the foreground (LOW_MEMORY, minimum watermark breached). Launcher and System UI also stopped responding. Two further launches retained the app process but lost focus to system dialogs.
- The final build holds the launch window until the initial route is composed. After the emulator settled and compilation finished, three cold demo launches took 3966, 3750 and 3617 ms to first display. After Skip setup, two cold launches reached the empty inbox in 3328 and 4639 ms. All five retained PID, foreground and focus after ten seconds. PSS ranged from 21123 to 27318 KiB. These are process starts on the same boot. A populated inbox and survival under severe system pressure remain unverified.
- Verified Review setup → Continue → Not now → widget styles without granting access. The demo GIF uses synthetic alerts.

### Earlier low-memory measurements before the 0.2.0 onboarding changes

- Android 37 Medium Phone AVD, 2 GB RAM, two cores, 16 KiB pages, SwiftShader. The previous debug APK was killed twice in the foreground. Android recorded LOW_MEMORY and a minimum watermark breach. The earlier 14.9 s timing was a different 4 GB debug run.
- The earlier optimized APK passed six cold process launches with no notification access. Android reported 3956, 5216, 3319, 3960, 2485 and 2645 ms to first display (median 3638 ms rounded). Every trial retained the original PID, resumed activity and window focus after 10 seconds. PSS ranged from 21210 to 26553 KiB. Use `tools/Measure-Startup.ps1` with the build idle. These are repeated process starts on a running emulator, not six fresh installs.
- Between the sets of three, expanded People, acknowledged 12 samples, skipped access, verified the widget preview retained 12 saved and opened the empty inbox. The second set launched the sample screen again with storage present. Notification dismissal remains verified in Robolectric only.
- The final debug build stayed focused after two idle-host launches but Android timed out reporting the first. ActivityTaskManager recorded 18.859 s and 8.499 s. A concurrent build also caused a focus/timing failure. Use the optimized APK for performance testing. Android can still reclaim background processes.
- [ ] Repeat on a physical low-RAM phone with real notification access. Measure populated inbox readiness, memory during a notification burst, scroll performance, widget refresh and listener reconnection after process death.

## Milestones & Tasks

| Task ID | Description | Status | Verification |
| :--- | :--- | :---: | :--- |
| `TASK-001` | Create repo docs (`AGENTS.md`, `README.md`, `docs/*`) | Done | Files created & reviewed |
| `TASK-002` | Scaffold Gradle + Android app + version catalog | Done | `.\gradlew.bat assembleDebug` passed |
| `TASK-003` | Domain models & `OtpDetector` | Done | `OtpDetectorTest` passed |
| `TASK-004` | Deterministic `NotificationClassifier` | Done | `NotificationClassifierTest` passed |
| `TASK-005` | `AdaptiveDensityEngine` with hysteresis | Done | `AdaptiveDensityEngineTest` passed |
| `TASK-006` | Domain & Service JVM unit test suite | Done | 12 JVM unit tests passed |
| `TASK-007` | Room DB, DAOs, DataStore & `NotificationRepository` | Done | 2 Robolectric end-to-end DB tests passed |
| `TASK-008` | `RetentionPrunerWorker` (WorkManager) | Done | Compiled & unit-safe guard verified |
| `TASK-009` | `NotiGlanceNotificationListenerService` & extractor | Done | Compiled cleanly (`compileDebugKotlin`) |
| `TASK-010` | `DebouncedWidgetRefresher` & `BootCompletedReceiver` | Done | `DebouncedWidgetRefresherTest` passed |
| `TASK-011` | Jetpack Glance `NotiGlanceWidget` & `CaughtUpActionCallback` | Done | Compiled cleanly into `app-debug.apk` |
| `TASK-012` | Companion App Onboarding & Prominent Disclosure | Done | Compiled cleanly into `app-debug.apk` |
| `TASK-013` | Companion App Overview, Category Detail & Search | Done | Compiled cleanly into `app-debug.apk` |
| `TASK-014` | Settings, Privacy Controls & Listener Diagnostics | Done | Compiled cleanly into `app-debug.apk` |
| `TASK-015` | Debug Synthetic Notification Generator | Done | Verified in `NotificationRepositoryTest` & Settings UI |
| `TASK-016` | Full build, unit tests & manifest privacy audit | Done | `testDebugUnitTest assembleDebug` passed (14/14 tests); 0 `INTERNET` permission; `allowBackup="false"` |
| `TASK-018` | Apple-style redesign of app, onboarding and widget | Done (blur, launcher: Device) | `AppRenderTest` (SDK 34, light/dark), `WidgetRenderTest`, `WidgetRowFitTest`; Tinydroid walkthrough |
| `TASK-017` | Physical-device QA & 7–14 day personal validation | Pending (Device) | Requires physical Android phone |

## Verified Commands & Artifacts (2026-12-31)
- `.\gradlew.bat testDebugUnitTest assembleDebug` — **PASSED** (`BUILD SUCCESSFUL`, all 14 unit & Robolectric tests green across `OtpDetectorTest`, `NotificationClassifierTest`, `AdaptiveDensityEngineTest`, `DebouncedWidgetRefresherTest`, and `NotificationRepositoryTest`).
- Debug APK built at: `app/build/outputs/apk/debug/app-debug.apk`.
- Merged manifest audit (`app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`):
  - **Zero `android.permission.INTERNET`** (`PRIV-001` verified).
  - **`android:allowBackup="false"`** (`PRIV-002` verified).
- Live Android 14 Emulator (`PocketPad_Pixel`) QA verified:
  - 3-step interactive Onboarding (Step 1 live `"Try 'Caught up'"` widget demo, Step 2 privacy trust grid + Prominent Disclosure + live permission check, Step 3 `Material You` / `Obsidian` / `Ceramic` theme picker + pin CTA).
  - Obsidian Glance home screen widget with live status dot, 8-slot segmented signal strip, bento category cards with 3dp functional accent bars, `+N NEW` badge, and live non-destructive `Caught up` tap (`✓ CAUGHT UP` while retaining all items).
  - Companion Overview with quick-switch widget style chips, signal strip, and relative timestamps.
- Pure domain boundary check: zero `android.*` imports in `app/src/main/java/io/github/ramenagii/notiglance/domain/`.

## Physical-Device Verification Checklist (Cannot Be Verified Without Device)
- [ ] With dismissal off, verify capture leaves alerts intact. Turn it on with an existing shade, post a new chat and verify only the new chat disappears. Confirm Recent, widget counts, source launch and Caught up after removal.
- [ ] Exercise rapid same-key updates, grouped alerts, ongoing services, calls, alarms, hidden apps, OTPs, reconnect and disable. Check silent channels, banners and loss of direct replies on each OEM.
- [ ] Glass blur while scrolling, and scroll smoothness, on Android 12+.
- [ ] New widget on a real launcher: rounded corners, translucency over wallpaper, light/dark switching.
- [ ] Install `app/build/outputs/apk/debug/app-debug.apk` on a physical Android device (`adb install -r app\build\outputs\apk\debug\app-debug.apk`).
- [ ] Real notification payload capture from Messenger, WhatsApp, Slack, Gmail, GCash, Shopee, Grab.
- [ ] Android 15/16 OTP redaction behavior (`RECEIVE_SENSITIVE_NOTIFICATIONS` / system redaction string).
- [ ] Home screen widget placement, resizing (4x2, 4x3, 4x4, 4x5), and visual polish on Pixel Launcher / One UI / Nova.
- [ ] Tap **Caught up** responsiveness and category deep-link on real launcher.
- [ ] TalkBack screen reader announcements and 130%/150% font scale readability.
- [ ] Device reboot recovery (`BOOT_COMPLETED`) and 24-hour battery impact (`dumpsys batterystats`).
- [ ] OEM background survival (Samsung / Xiaomi battery manager behavior).
