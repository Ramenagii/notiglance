# AGENTS.md — NotiGlance Repository Instructions

## Product & Invariants
- **Authoritative Spec**: Read `IDEA.md` (preserve unmodified).
- **Zero AI / Zero Cloud / Zero Internet**: Never add `android.permission.INTERNET`, generative AI, analytics, ads, or accounts.
- **Non-Destructive Acknowledgment**: "Caught up" advances `ackSequence` and resets `+N` badges without deleting notifications.
- **Privacy First**: Never log raw notification titles, texts, or senders. Keep `allowBackup="false"` and exclude Room DB from backups.
- **Pure Domain Boundary**: `app/src/main/java/io/github/ramenagii/notiglance/domain/` MUST have zero `android.*` imports so all classification, OTP detection, deduplication, acknowledgment, and adaptive density logic runs as fast JVM unit tests.

## Context Hierarchy (Read Only What You Need)
1. `docs/TRACKER.md` — Current status, completed/remaining tasks, verified commands, physical-device QA items.
2. `docs/ARCHITECTURE.md` — Package layout, data flow, and widget/service contracts.
3. `docs/DECISIONS.md` — Architecture Decision Records and intentional deviations.
4. `IDEA.md` — Full product & engineering specification.

## Build & Verification Commands (Windows PowerShell)
- Run unit tests: `.\gradlew.bat testDebugUnitTest`
- Build debug APK: `.\gradlew.bat assembleDebug`
- Run lint: `.\gradlew.bat lintDebug`
- Verify zero `INTERNET` permission in merged manifest: inspect `app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`.

## Verification Discipline
- Never claim a feature works without running `.\gradlew.bat testDebugUnitTest assembleDebug`.
- Explicitly list anything requiring physical-device testing (real app notification payloads, Android 15/16 OTP redaction, launcher resizing, TalkBack, battery profiling) in `docs/TRACKER.md`.
