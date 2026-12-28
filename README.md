# Promise

**Promise** is a local-first + cloud-synced gamified life-management Android app (`v1.0.0`) built around **Signal vs. Noise** focus discipline across **Study & School**, **Work & Projects**, and **Daily Routines**.

## v1.0.0 Release Highlights
- **Zero Material / Zero Material 3 & Zero Mascot:** Built purely on `androidx.compose.foundation` and the custom *Tactile Night* design system ([`DESIGN.md`](DESIGN.md)), enforced on every build and CI run via `./gradlew verifyZeroMaterial`.
- **Today Command Center (`:feature:today`):** Living Streak / Super Streak hero card, yesterday `04:00 AM` rollover banner, active routine strip, hard 3-slot daily `Signal` cap (with exact XP ledger revocation on delete), and unlimited `Noise`.
- **Daily Routines (`:feature:routines`):** `Check` / `Counter` routines grouped into `Morning` / `Day` / `Night`, independent mini-streaks (`0 direct daily XP`; `14d/30d/60d/100d` milestones), Drum Wheel Picker, and Shared Routine Freeze Wallet (`max 3`).
- **Study Hub & Foreground Focus Timer (`:feature:study`):** Solid color-block Books & Chapters, Homework (`+40 XP`), 3-stage Exam Mastery (`Read` / `Practice` / `Review` + `1–20` Drum Wheel Score Logger), and an Android 14+ `specialUse` Foreground Service Focus Timer (Pomodoro & Stopwatch).
- **Work & Projects (`:feature:projects`):** Flat `Project → Task` list split by `Signal` (`+80 XP`) and `Noise` (`+15 XP`), bidirectional `Today` sync with Push-as-Noise cap fallback, and strict one-time `+150 XP` Project Clear Bonus.
- **Progress, Global Celebrations & Sound Effects (`:feature:progress` + `:core:designsystem`):** 10-tier faceted hexagonal Rank Crest, Saturday `04:00 AM` Weekly Quests (`1x` reroll) & Reward Chest (with `24h 2x XP Booster` overflow), all 8 achievements visible Day 1 (`Lv 1–8`), full-screen FIFO celebration overlays, and synthesized API 26+ PCM sound effects.
- **Settings, Accessibility & Overnight Rollover:** Google Sign-In via Credential Manager + WorkManager periodic Firestore backup (degrades gracefully to local Room DB without `google-services.json`), `Haptic feedback` & `Sound effects` toggles, Compose accessibility semantics + `48dp` minimum touch targets, celebration-first `BackHandler`, and `LifecycleResumeEffect` `04:00 AM` refresh on every tab.

## Architecture & Module Map

- **Design System (`Tactile Night`):** [`DESIGN.md`](DESIGN.md) — **Bricolage Grotesque** (600/700/800) + **Figtree** (400/500/600), tapered bottom-ledge press physics, 3-layer die-cut sticker & `2.3dp` minimal icon engine.
- **Product Spec:** [`docs/PRD.md`](docs/PRD.md) (v1.3, locked).

| Module | Responsibility | Unit Tests |
| :--- | :--- | :---: |
| `:app` | Hilt root, edge-to-edge host, 4-tab shell, Global Celebration Host, Settings & Google Sign-In | — |
| `:core:domain` | Pure Kotlin (zero `android.*` imports): `DayClock`, XP Ledger, Streak/Rollover/Quest/Rank/Exam/Project engines | `114` |
| `:core:data` | Room DB (`v1` schema locked) + `CelebrationEventBus` + WorkManager & Firebase Auth / Firestore sync | `28` |
| `:core:designsystem` | *Tactile Night* tokens, accessible components, icon engine, Rank Crest, Celebration Overlay, PCM sound FX | — |
| `:feature:today` | Today Command Center | `8` |
| `:feature:routines` | Daily Routine Manager & Drum Wheel Picker | `6` |
| `:feature:study` | Study Hub & Android 14+ Foreground Service Focus Timer | `13` |
| `:feature:projects` | Work & Projects Hub & Detail View | `7` |
| `:feature:progress` | Progress Hub, Weekly Quests & Chest, 8×8 Achievements | `8` |

## Local Build & Verification

```bash
./gradlew verifyZeroMaterial :core:domain:test testDebugUnitTest assembleDebug assembleRelease
```

## GitHub Actions CI Secrets (Optional for Cloud Backup & Fixed Release Signing)

CI runs Zero-Material verification, all unit tests (`:core:domain:test` + `testDebugUnitTest`), and builds downloadable Debug & Release APKs on every push. To enable Google Sign-In & Firestore backup in CI builds, add these repository secrets:

- `GOOGLE_SERVICES_JSON` — contents of `app/google-services.json` from Firebase Console.
- `PROMISE_KEYSTORE_BASE64` — base64-encoded release `.jks` keystore (`base64 -w0 release.jks`).
- `PROMISE_KEYSTORE_PASSWORD`, `PROMISE_KEY_ALIAS`, `PROMISE_KEY_PASSWORD` — credentials for the release keystore whose SHA-1 fingerprint is registered in Firebase Auth.
