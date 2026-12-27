# Promise

**Promise** is a local-first + cloud-synced gamified life-management Android app built around **Signal vs. Noise** focus discipline across **Study & School**, **Work & Projects**, and **Daily Routines**.

## Architecture & Module Map

- **Design System (`Tactile Night`):** Specified in [`DESIGN.md`](DESIGN.md). Built directly on `androidx.compose.foundation` with **zero Material / Material 3 dependencies** (enforced at build time via `./gradlew verifyZeroMaterial`), custom tapered bottom-ledge press physics, **Bricolage Grotesque** + **Figtree** variable typography, and a custom two-family vector icon engine.
- **Product Spec:** Locked in [`docs/PRD.md`](docs/PRD.md) (v1.3).

| Module | Responsibility |
| :--- | :--- |
| `:app` | Hilt root, edge-to-edge host, 4-tab navigation shell, predictive/double-tap Back handling |
| `:core:domain` | Pure Kotlin (zero Android dependencies): `DayClock` (`04:00 AM` rollover), XP Ledger, Streak/Rollover/Quest/Rank engines |
| `:core:data` | Room local database (authoritative local source of truth) + WorkManager & Firebase Auth / Cloud Firestore sync |
| `:core:designsystem` | *Tactile Night* tokens, components, and 3-layer die-cut sticker + 2.3dp minimal icon engine |
| `:feature:today` | Today Command Center (Flame card, Routines strip, 3-slot Signal cap & Noise tasks) |
| `:feature:study` | Academic Hub (3-stage Exam mastery, Homework, Books, Foreground Focus Timer) |
| `:feature:projects` | Work Hub (Flat Signal/Noise task list & one-time Project Clear bonus) |
| `:feature:routines` | Daily Routine Manager (`Check` / `Counter`, `Morning` / `Day` / `Night`, mini-streaks) |
| `:feature:progress` | Rank ladder, Saturday `04:00 AM` Weekly Quests & Chest, 8-tier Achievements, Freeze wallets |

## Local Build & Verification

```bash
./gradlew verifyZeroMaterial :core:domain:test testDebugUnitTest assembleDebug
```

## GitHub Actions CI Secrets (Optional for Cloud Backup & Fixed Release Signing)

CI builds and uploads downloadable Debug & Release APKs out of the box on every push. To enable Google Sign-In & Firestore backup in CI builds, add these repository secrets:

- `GOOGLE_SERVICES_JSON` — contents of `app/google-services.json` from Firebase Console.
- `PROMISE_KEYSTORE_BASE64` — base64-encoded release `.jks` keystore (`base64 -w0 release.jks`).
- `PROMISE_KEYSTORE_PASSWORD`, `PROMISE_KEY_ALIAS`, `PROMISE_KEY_PASSWORD` — credentials for the release keystore whose SHA-1 fingerprint is registered in Firebase Auth.
