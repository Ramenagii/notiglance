# NotiGlance

An Android home screen widget that sorts and shortens your notifications. It has no internet permission.

<p align="center"><img src="docs/media/demo.gif" width="480" alt="A pile of notifications collapses into one widget, then Caught up clears the new markers"></p>

> "You have received ₱2,500.00 from Josh Reyes." becomes **GCash · +₱2,500 from Josh**

## What it does

- **Sorts** notifications into People, Work, Money, Deliveries, Updates and Others. You can move any app to another category.
- **Shortens** them with fixed rules. If no rule fits, you see the original text.
- **Caught up** clears the "new" markers without deleting anything, even after you clear Android's notification shade.
- **Search, pin and history** for 1 to 30 days.

| Overview | Dark mode | Category |
|---|---|---|
| ![Overview in light mode](docs/media/overview-light.png) | ![Overview in dark mode](docs/media/overview-dark.png) | ![People category](docs/media/detail-dark.png) |

## Privacy

A notification app can read very personal things, so here is what you can check yourself:

- There is no `INTERNET` permission in [the manifest](app/src/main/AndroidManifest.xml), so the app can't send your notifications anywhere.
- No account, ads, analytics or AI in the app.
- Detected one-time codes are skipped by default. Detection is rule-based and can miss some.
- History stays in the app's private storage and is excluded from Android backups.

## Install

Needs Android 8 or newer.

1. Download the APK from [Releases](../../releases).
2. Open it and allow the install.
3. Turn on notification access when asked. If the switch is greyed out, open App info, tap the menu, then **Allow restricted settings**.
4. Long-press your home screen and add the NotiGlance widget.

### Auto-updates over Wi-Fi (Obtainium)

Because NotiGlance intentionally has **no `INTERNET` permission**, it does not check for updates itself. To get automatic updates over Wi-Fi directly from GitHub Releases, use [Obtainium](https://github.com/ImranR98/Obtainium):

1. Install [Obtainium](https://github.com/ImranR98/Obtainium/releases).
2. Tap **Add App** and paste: `https://github.com/Ramenagii/notiglance`
3. Obtainium will automatically track new releases and update NotiGlance over Wi-Fi while the app itself stays 100% offline.

### Google Play Protect warning

In some regions (including the Philippines, Singapore, Thailand, Brazil and India), Google Play Protect's **Enhanced Fraud Protection** automatically blocks *any* browser-sideloaded APK that requests Notification Listener access—without an "Install anyway" button.

Because NotiGlance is open source and has **no `INTERNET` permission** (you can verify this in [AndroidManifest.xml](app/src/main/AndroidManifest.xml) or build it yourself below), it cannot send your data anywhere. To install it anyway:

- **Option 1 (Recommended — via ADB):** Connect your phone to a PC with USB debugging enabled and run:
  ```bash
  adb install -r NotiGlance-0.1.0.apk
  ```
- **Option 2 (On-device):** Open **Google Play Store → Profile icon → Play Protect → Settings (gear)**, temporarily turn off **Scan apps with Play Protect**, install the APK, and turn Play Protect back on immediately afterward.

## Status

Early version. The shortening rules know English and some Taglish, mostly for apps used in the Philippines. If a notification lands in the wrong category or reads badly, [open an issue](../../issues) with the app name and a made-up example. Please don't paste real private messages.

## Build it

JDK 17 and the Android SDK are required.

```
./gradlew testDebugUnitTest assembleDebug
```

Written in Kotlin with Jetpack Compose, Glance and Room. See [how it fits together](docs/ARCHITECTURE.md) and [why](docs/DECISIONS.md).

## Built with AI

The code was written largely with AI coding tools, directed by [Ramenagii](https://github.com/Ramenagii). The app itself doesn't use AI.

## License

[MIT](LICENSE)
