<img align="right" src="docs/media/mark.png" width="72" alt="">

# NotiGlance

An Android home screen widget that sorts and shortens your notifications. It has no internet permission.

| Dark | Private | Black & white |
|---|---|---|
| ![Dark widget with four categories and short previews](docs/media/widget-dark.png) | ![Light widget with category names and counts](docs/media/widget-private.png) | ![Monochrome widget at night](docs/media/widget-mono.png) |

> "You have received ₱2,500.00 from Josh Reyes." becomes **GCash · +₱2,500 from Josh**

## What it does

- **Sorts** notifications into People, Work, Money, Deliveries, Updates and Others. You can move any app to another category.
- **Shortens** them with fixed rules. If no rule fits, you see the original text.
- **Caught up** clears the "new" markers without deleting anything, even after you clear Android's notification shade.
- **Recent** shows up to 100 saved items. **Pinned** includes older pins too. Filter each category by new alerts, pins or items still in the Android shade.

## Try it before granting access

On first launch, expand a sample category, tap **Caught up**, then **Replay**. The 12 sample alerts never enter your saved history. Choose **Continue** to review notification access or **Not now** on the access screen to explore widget styles without granting access. Revisit the demo from **Settings → Show introduction**.

Choose **Skip setup** to go straight to the inbox. The app remembers that choice. [View the first screen](docs/media/onboarding.png) · [Watch the demo recorded before the icon update](docs/media/first-run.gif)

## Read one notification

Tap **…** on a notification to preview the saved text and clear its new dot. Opening the source app from a notification also clears that dot. A newer message in the same chat gets a fresh dot. Scrolling past a row or opening its menu with previews hidden leaves it unread. This only changes NotiGlance's local counts.

Choose **By type** or **By app** in Groups. Swipe right to archive or left to delete. You can swap directions in Settings. **Caught up** clears the remaining new markers without emptying the inbox.

## Use the widget as your inbox

Grant notification access, add the widget, then turn on **Settings → Notification shade → Dismiss after saving**. This is off by default. NotiGlance asks Android to dismiss eligible new alerts after saving their previews. It leaves existing alerts alone on reconnect. Skipped items, unchanged repeats, group summaries, detected codes, ongoing notifications and alerts marked as calls or alarms stay in the shade.

Dismissal removes quick replies and other actions. Tapping a saved preview may open the source app instead of the original conversation. Turning the switch off stops future dismissals. It cannot restore removed alerts.

Android may play a sound or display a banner before the listener runs. Open a saved item's menu, select **Notification settings**, and set the relevant channel to **Silent** with pop-ups disabled. Keep notifications enabled so Android still delivers them.

| Overview | Dark mode | Category |
|---|---|---|
| ![Overview in light mode](docs/media/overview-light.png) | ![Overview in dark mode](docs/media/overview-dark.png) | ![People category](docs/media/detail-dark.png) |

## Privacy

A notification app can read very personal things, so here is what you can check yourself:

- There is no `INTERNET` permission in [the manifest](app/src/main/AndroidManifest.xml), and the app processes notifications locally.
- No account, ads, analytics or AI in the app.
- Detected one-time codes are skipped by default. Detection is rule-based and can miss some.
- History stays in the app's private storage and is excluded from Android backups.
- **Settings → Home screen widget → Hide widget previews** keeps message text off the home screen. Category names and counts remain visible.
- Tap the eye in **Inbox** to hide previews during your session. Search then matches app names only.

## Install

Needs Android 8 or newer.

1. Download the APK from [Releases](../../releases).
2. Open it and allow the install.
3. Try the sample inbox. Grant notification access only if you trust the build and want to collect real alerts.
4. Use **Add widget to home screen** in Settings. If your launcher doesn't offer automatic placement, long-press the home screen and choose NotiGlance from Widgets.

### Auto-updates over Wi-Fi (Obtainium)

Because NotiGlance intentionally has **no `INTERNET` permission**, it does not check for updates itself. To get automatic updates over Wi-Fi directly from GitHub Releases, use [Obtainium](https://github.com/ImranR98/Obtainium):

1. Install [Obtainium](https://github.com/ImranR98/Obtainium/releases).
2. Tap **Add App** and paste: `https://github.com/Ramenagii/notiglance`
3. Obtainium will automatically track new releases and update NotiGlance over Wi-Fi while the app itself stays 100% offline.

### If Android blocks installation

Keep [Google Play Protect](https://support.google.com/googleplay/answer/2812853) enabled. Check where the APK came from before installing or granting access. You can build from the source below and try the sample inbox without notification access.

## Status

Early version. The shortening rules know English and some Taglish, mostly for apps used in the Philippines. If a notification lands in the wrong category or reads badly, [open an issue](../../issues) with the app name and a made-up example. Please don't paste real private messages.

## Build it

JDK 17 and the Android SDK are required.

```
./gradlew testDebugUnitTest assembleDebug
```

Written in Kotlin with Jetpack Compose, Glance and Room. See [how it fits together](docs/ARCHITECTURE.md) and [why](docs/DECISIONS.md).

### Measure startup

The `benchmark` variant uses release shrinking and the local debug signing key. It installs separately with its own settings and notification access. To measure first-run performance on an unlocked test device, run these PowerShell commands from the repository root. Replace `emulator-5554` with the serial from `adb devices`.

```powershell
.\gradlew.bat assembleBenchmark
adb -s emulator-5554 install -r app/build/outputs/apk/benchmark/app-benchmark.apk
.\tools\Measure-Startup.ps1 -Serial emulator-5554 -Trials 3
```

Each trial force-stops the selected test app without clearing its data. The script reports Android's cold launch time to the first frame, checks that the same process is still focused after ten seconds, and samples proportional memory usage (PSS). Use `-Variant debug` for the debug APK. Compare like-for-like permission states and devices with the build finished. Test populated inbox readiness separately from the sample screen.

## Built with AI

The code was written largely with AI coding tools, directed by [Ramenagii](https://github.com/Ramenagii). The app itself doesn't use AI.

## License

[MIT](LICENSE)
