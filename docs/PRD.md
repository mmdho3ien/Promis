# Promise — Product Requirements Document (PRD v1.3 — Locked Architecture & Design)

## 1. Product Overview & Architecture
**Promise** is a personal, local-first + cloud-synced, gamified life-management Android application built to create sustainable daily discipline across three core pillars: **Study & School**, **Work & Projects**, and **Daily Routines**.

- **Target User:** Single-player personal use (Google Account for cloud backup and seamless continuity).
- **UI Language:** 100% English.
- **Design System (`Tactile Night`):** Governed strictly by [`DESIGN.md`](../DESIGN.md). **Zero Material 3** (`androidx.compose.material` and `androidx.compose.material3` are completely banned from the dependency graph) and **Zero Mascot**. Typography uses **Bricolage Grotesque** (100% natural width, weights 600–800) for titles/headings/buttons/counters and **Figtree** (weights 400–600) for body/metadata/section labels. Icons use two custom vector families: 3-layer opaque die-cut vinyl stickers and 2.3dp geometric minimal icons.
- **Core Philosophy (Signal vs. Noise):** Every task is classified as either **Signal** (high-leverage work that actually moves the needle) or **Noise** (necessary maintenance/busywork). The app enforces a hard daily focus cap of 3 Signal slots per day so users cannot fake productivity with busywork.
- **Core Loop (Aha Moment):** Complete real study sessions and high-leverage Signal tasks to ignite and level up the daily flame (`Streak` → `Super Streak`), watch 3-stage exam mastery bars fill up, earn Rank XP, unlock Saturday Weekly Quest chests, and build unbreakable streaks.

### Tech Stack & System Boundaries
- **Framework:** Kotlin + Jetpack Compose (`androidx.compose.foundation` + custom `:core:designsystem`, Android `minSdk = 26`, `targetSdk = 35`).
- **Architecture:** Multi-module Clean/UDF (MVI):
  - `:app` — App shell, Hilt root, navigation host, Back handling.
  - `:core:domain` — Pure Kotlin (zero Android dependencies): `DayClock` (`04:00 AM` boundary), Event-Sourced `XpLedger`, `StreakEngine`, `RolloverEngine`, `RankLadder`, `QuestEngine`, `AchievementEngine`.
  - `:core:data` — **Room** local database (authoritative local source of truth for 0ms atomic operations) + **Firebase Auth** (Google Sign-In) & **Cloud Firestore** (`Spark` free plan) background sync.
  - `:core:designsystem` — Custom *Tactile Night* tokens, tapered bottom-ledge modifiers, bespoke components, and two-family vector icon engine.
  - `:feature:today`, `:feature:study`, `:feature:projects`, `:feature:routines`, `:feature:progress`.
- **Build Pipeline:** GitHub Actions (automated unit tests, zero-Material dependency check, and downloadable signed APK generation).
- **Backend (Free Tier Only):** Firebase Auth + Cloud Firestore (`Spark` plan).
  - **Security Rules:** Strict per-user read/write isolation (`request.auth != null && request.auth.uid == userId`).
  - **No Cloud Functions:** All XP, streak, rollover, and quest calculations run deterministically in `:core:domain`.
- **Time Boundaries (`DayClock`):**
  - **Daily Reset:** `04:00 AM` local time (late-night studying before 4:00 AM counts toward the same logical day).
  - **Weekly Quest Reset:** **Saturday at `04:00 AM`** local time.

---

## 2. Information Architecture & MVP Screen Map

The v1.0 MVP consists of **4 Primary Tabs** and **5 Dedicated Views/Modals**.

### Primary Tabs
1. **Today (Command Center)**
   - Top bar with drawer/routines access, live stats (`Total XP`, `Current Streak`, `Main Freezes` with 3-layer die-cut sticker icons), and `Settings`.
   - Living flame hero card showing today's streak state (`Streak` vs. `Super Streak`) and remaining requirements.
   - Yesterday's rollover banner (shown after `04:00 AM` only if unfinished tasks remain from yesterday).
   - Daily routines grouped by time of day (`Morning`, `Day`, `Night`).
   - Unified to-do list split into `Signal` (hard cap of **3 total daily slots**) and `Noise` (unlimited), with right-aligned `#9178E6` completion rings.

2. **Study (Academic Hub)**
   - Sections for `Exams`, `Homework`, and `Books`, plus direct access to the **Focus Timer**.
   - **Books:** Solid color-block tiles (`Book → Chapter` flat hierarchy).
   - **Homework:** Homework items with subject, title, deadline, and `+ Today` sync.
   - **Exams:** Active upcoming exams with Readiness Pulse and 3-stage mastery progress, plus an `Awaiting Score` callout banner (`#1E174B`) for past exams.

3. **Projects (Work Hub)**
   - Active projects with color tag, optional deadline, and completion progress.
   - **Project Detail View:** Flat task list grouped/tagged by `Signal` (`80 XP`) and `Noise` (`15 XP`), with `+ Today` sync.

4. **Progress (Gamification Hub)**
   - Centered Rank & XP overview with faceted hexagonal crest, total XP, active booster (if any), and progress toward the next rank.
   - Main Freeze Wallet (`max 3`) and Shared Routine Freeze Wallet (`max 3`).
   - **Weekly Quests:** 3 tiered quests (`Bronze`, `Silver`, `Gold`), `1x` weekly reroll option, and the `Reward Chest`.
   - **Achievements:** All 8 achievements visible from Day 1, scaling from Level 1 to Level 8.

### Dedicated Views & Modals
- **Focus Timer:** Distraction-free Pomodoro or Stopwatch timer exclusively for Study (Foreground Service).
- **Exam Detail & Score Logger:** Chapter-level 3-stage tracking (`Read`, `Practice`, `Review`) and post-exam `1–20` score logging via **Drum Wheel Picker** (zero mascot).
- **Routine Manager:** Create, edit, and delete daily routines (`Check` or `Counter` mode, `Morning`/`Day`/`Night` bucket).
- **Settings:** Profile info, Google Account backup/sign-out, `Haptic feedback`, and `Sound effects` toggles.
- **Celebration Overlays:** Rank-Up, Achievement Level-Up, Project Clear, and Weekly Chest opening animations.

---

## 3. Detailed Feature Mechanics (Locked Rules)

### 3.1 Signal vs. Noise Task Engine
- **Task Classification:** Every manual Today task or Project task is strictly tagged as **`Signal`** or **`Noise`**.
- **Hard Daily Cap of 3 Total Signal Slots (Locked v1.3 Rule):**
  - `Today` allows at most **3 Signal tasks per logical day total** — **both incomplete AND completed Signal tasks occupy a slot**. Checking off a Signal task does **not** free a slot for a 4th Signal task.
  - Attempting to add or push a 4th Signal task triggers a clean inline modal: *"Signal slots full (3/3). Delete an existing Signal task to replace it, or add as Noise."*
  - **Delete & XP Revocation Rule:** Deleting/removing a Signal task from `Today` frees its daily slot; if that task had already been completed, deleting it **immediately revokes/claws back its earned XP** in the XP Ledger.
- **Bidirectional Sync:** Pushing a Project task, Homework, or Exam stage to `Today` keeps its completion state synced in both places.

### 3.2 Study & School
- **Books & Chapters:** Depth strictly limited to `Book → Chapter`. Drum Wheel Picker auto-creates `Chapter 1..N` (renamable later).
- **Exam 3-Stage Mastery Engine:**
  - Links to 1 Book, selected Chapters, and an Exam Date.
  - Stages per chapter: `Read` → `Practice` → `Review` (`+40 XP` each; `120 XP` full chapter).
  - **Readiness Pulse:** `(Remaining Stages) / (Days Left)` → `Ahead`, `X stages today`, or `Cram Risk`.
  - **Grading & Archival:** Once `Current Logical Date > Exam Date`, exam enters `Awaiting Score`. Logging `1–20` via Drum Wheel Picker awards closure XP (`18–20: +120 XP`, `14–17: +75 XP`, `1–13: +30 XP`) and archives the exam.
- **Study Focus Timer (Study-Only):**
  - Switchable between **Pomodoro** and **Stopwatch**. Must link to a Book, Homework, or Exam Chapter (with 1-tap inline quick-create Book fallback).
  - Runs via an **Android Foreground Service** (`specialUse` / timer notification) so screen lock or app switching never pauses or penalizes the session.
  - Minimum **5 minutes** required to log for XP (`+3 XP / min`). Upon completion (`>= 5 min`), 5-second log picks output tag (`Reading`, `Practice`, `Review`, `Homework`) + optional 1-line note.

### 3.3 Work & Projects
- Flat `Project → Task List` structure, check-based only (no timer).
- **Project Clear Bonus:** Completing the final remaining task awards **`+150 XP`** strictly **once per project lifetime**.

### 3.4 Daily Routines
- Strictly `Everyday`, `Check` or `Counter` mode, grouped in `Morning` / `Day` / `Night`.
- Independent mini-streak per routine (UI displays current streak integer only).
- **`0 direct XP`** on daily check-off; XP awarded strictly at consistency milestones (`14d: +100`, `30d: +250`, `60d: +500`, `100d: +1000 XP`) and Iron Habit achievements.
- **Shared Routine Freeze Wallet (`max 3`):** Automatic consumption of `1 Routine Freeze` per missed routine at `04:00 AM` rollover; `+1 Routine Freeze` earned per 7 consecutive days of 100% completion across all active routines.

---

## 4. Gamification Engine & Locked Economy

### 4.1 Event-Sourced XP Ledger & Strict Undo
- XP is stored as immutable ledger events (`EARN`, `REVOKE`, `BONUS`) rather than a raw integer counter.
- Unchecking or deleting any completed item appends a reversal event deducting its exact earned payout (including any proportional daily multiplier applied to that day).

| Source | Base XP | Notes |
| :--- | :---: | :--- |
| **Study Focus Timer** | `+3 XP / min` | Minimum 5 min (`>= 15 XP`) |
| **Signal Task** | `+80 XP` | Max 3 total Signal slots/day in Today |
| **Noise Task** | `+15 XP` | Unlimited |
| **Exam Chapter Stage** | `+40 XP` | `Read`, `Practice`, `Review` |
| **Homework Completed** | `+40 XP` | Flat payout |
| **Exam Score Closure** | `+120` / `+75` / `+30 XP` | Scores `18–20` / `14–17` / `1–13` |
| **Project Clear Bonus** | `+150 XP` | Strictly one-time per project |
| **Routine Milestones** | `+100` / `+250` / `+500` / `+1000 XP` | `14d` / `30d` / `60d` / `100d` per routine |

### 4.2 Dual-Tier Streak System (Locked v1.3 Precedence)
- **Normal `Streak` Formula:**
  `((Today total tasks > 0 AND completed Today tasks / total Today tasks >= 0.50) OR (completed Signal tasks >= 1)) AND (logged Study Timer minutes >= 30)`
  - Preserves daily streak; **7 consecutive freeze-free Streak days = `+1 Main Freeze`** (cap `3`).
- **`Super Streak` Formula:**
  `(Today Signal tasks count >= 2 AND completed Signal tasks == Today Signal tasks count) AND (logged Study Timer minutes >= 90)`
  - Awards **`+50%` Bonus Daily XP** (applied retroactively to all base XP earned on that logical day + remainder of that day; stacks additively with `2x` booster → `2.5x` total) and elevated flame state.
  - **7 consecutive freeze-free Super Streak days = `+2 Main Freezes`** (capped at `3`).
- **Lazy Rollover (`04:00 AM`):** Compares current logical date against `lastActiveLogicalDate`; Day-0 brand-new accounts never lose streaks or consume freezes.

### 4.3 10-Tier Linear Rank Ladder
`1 Novice (0)` → `2 Ember (500)` → `3 Igniter (1,500)` → `4 Striker (4,000)` → `5 Vanguard (9,000)` → `6 Catalyst (18,000)` → `7 Architect (32,000)` → `8 Sovereign (55,000)` → `9 Titan (90,000)` → `10 Apex (140,000)`.

### 4.4 Weekly Quests & Reward Chest (Reset: Saturday 04:00 AM)
- Draws 1 Bronze (`+100 XP`), 1 Silver (`+200 XP`), and 1 Gold (`+350 XP`) quest every Saturday at `04:00 AM`, with `1x` free reroll per week.
- Completing all 3 unlocks the **Reward Chest**: `60%` `+500 XP` / `40%` `+1 Main Freeze` (if Main Freeze Wallet is `3/3`, converts automatically to a **`24-Hour 2x XP Booster`**).

### 4.5 8-Tier Achievements (All Visible Day 1)
- Level payouts `Lv1..Lv8`: `+50, +100, +200, +350, +500, +750, +1000, +1500 XP`.
- Categories: `Deep Scholar` (Study Hours), `Chapter Master` (Exam Stages), `Ace Student` (18–20 Scores), `Task Crusher` (Completed Tasks), `Finisher` (Projects Cleared), `Inferno` (Super Streak Days), `Unstoppable` (Longest Streak), `Iron Habit` (100% Routine Days).

---

## 5. Edge Cases & UX Quality Standards (Anti-Slop)
- **Day-1 Empty States:** Every empty list displays a clean, single-CTA empty state on `#090B18` (zero mascot, zero blank screens).
- **No Unfair Day-1 Streak Loss:** Brand-new accounts start at Streak `0` without consuming Freezes on Day 0.
- **Android Back Button:** Closes active modals/sheets first → navigates back to `Today` from other tabs → requires double-tap within 2 seconds to exit from `Today`.
- **Offline-First Responsiveness:** All interactions commit immediately to Room (`< 16ms`) and sync quietly to Firestore when online; never block UI with full-screen "No Internet" errors.
