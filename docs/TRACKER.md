# Implementation Tracker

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
