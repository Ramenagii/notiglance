# Architecture Decision Records & Deviations

| ID | Decision | Rationale | Trade-offs / Reversibility |
| :--- | :--- | :--- | :--- |
| **ADR-001** | **Jetpack Glance 1.2.0** for home screen widget | Native Material 3 dynamic color, `SizeMode.Responsive`, `ActionCallback`, and Compose-like ergonomics compiling to standard `RemoteViews`. | Slight abstraction over raw `RemoteViews`; easily swapped if a raw layout is ever needed. |
| **ADR-002** | **Monotonic `ackSequence` watermark** for newness | Immune to timezone changes, NTP clock jumps, and millisecond race conditions during "Caught up". | Requires a 1-row `sequence_counter` table updated in Room transactions. |
| **ADR-003** | **Six fixed categories** (`People`, `Work`, `Money`, `Deliveries`, `Updates`, `Others`) | Maximizes spatial memory and fits cleanly in 4x3/4x4 widgets without empty-slot fragmentation. | Fewer granular buckets than 9+ categories; user overrides handle edge cases. |
| **ADR-004** | **Manual `AppContainer` DI** over Hilt | Faster builds, zero kapt/hilt boilerplate, clean constructor injection for unit tests. | Can migrate to Hilt/Koin later if the app grows significantly. |
| **ADR-005** | **Single `:app` module with strict package boundaries** | Fast Gradle configuration and simple navigation while keeping `domain/` 100% pure Kotlin. | Developers must preserve zero `android.*` imports in `domain/`. |
| **ADR-006** | **Zero `INTERNET` permission** in MVP | Strongest verifiable privacy guarantee for an app with `BIND_NOTIFICATION_LISTENER_SERVICE`. | No remote crash reporting or cloud sync (by design). |
| **ADR-007** | **AGP 8.9.1 + Gradle 9.5.0 wrapper + Kotlin 2.1.21 + Room 2.8.5** | Verified JDK 17 compatibility on this host machine with full `compileSdk 36` support and local cached Gradle 9.5.0 distribution. | Can upgrade to AGP 9.x / Room 3.x once Kotlin/KSP ecosystem stabilizes further. |
| **ADR-008** | **Apple-style interface** (user request, 2026-12-31) | iOS semantic colors, large titles, inset grouped lists, one blue tint. Glass is limited to floating controls. Uses the system font and Material icons, because SF Pro and SF Symbols aren't licensed for Android apps. | Replaces the monochrome glass look. Persisted `WidgetThemeMode` names are unchanged. |
| **ADR-009** | **Backdrop blur without a library** | `GraphicsLayer` + `BlurEffect` on Android 12+; near-solid fill below that. | The home screen widget can't blur the wallpaper, so it uses a mostly opaque surface. |
| **ADR-010** | **Widget rows are chosen by height and font scale** (`WidgetRowFit`) | Shows "N more" instead of clipping rows. | Row heights are estimates; `WidgetRenderTest` checks for clipping at font scale 1.0. |
| **ADR-011** | **Renamed Glimpse to NotiGlance**, app ID `io.github.ramenagii.notiglance` | An Android notification app called "Glimpse Notifications" already exists. | The app ID can't change after release without breaking updates. `IDEA.md` keeps the old name. |

## Deviations from IDEA.md
- Material You dynamic color is no longer used in the app or widget (ADR-008). "Auto" follows system light/dark mode instead.
