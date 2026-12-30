---
name: Promise
description: Gamified personal life-management Android app — Tactile Night design system (zero Material 3, zero mascot).
colors:
  ink-night: "#090B18"        # sole screen & outlined-card background
  slate-raised: "#222430"     # card borders, card bottom ledges, filled cards, chips, wheel highlight
  slate-ledge: "#1B1E27"      # bottom ledge under filled #222430 chips and buttons
  drawer-panel: "#151723"     # background layer when pushed back behind an open drawer/sheet
  paper: "#F4F2FF"            # primary text, primary pill button fill, active nav icon, switch-on track
  paper-ledge: "#DDDBE6"      # bottom ledge under #F4F2FF primary pill buttons
  text-secondary: "#A09FB1"   # subtitles, section labels, quiet row metadata
  text-tertiary: "#7D8091"    # completed/disabled text, Settings category overlines (~5:1 WCAG AA contrast)
  icon-inactive: "#4F515E"    # inactive bottom-nav icons, outer wheel numbers
  violet: "#9178E6"           # primary brand accent: progress fill, right-side check rings, count dots
  violet-deep: "#1E174B"      # sole tinted banner surface (e.g. Awaiting Score / Weekly Chest ready)
  violet-icon: "#917BE0"      # duotone icon stroke/fill on violet-deep banners
  xp-blue: "#5FA0FE"          # XP bolt, XP highlights, book block
  streak-orange: "#FC7D5A"    # streak flame, Signal energy, book block
  mint: "#0FB380"             # study/mastery accent icon & progress
  mint-soft: "#75E3BE"        # solid book block fill
  rose: "#FF6A6B"             # solid book/project block fill
  sun: "#F3B440"              # gold quest accent & solid book block fill
  bubblegum: "#FFBAE6"        # solid book/project block fill
  sky: "#B5D1FF"              # freeze snowflake & silver quest accent
typography:
  display:
    fontFamily: "Bricolage Grotesque"
    fontSize: "30sp"
    fontWeight: 800
    lineHeight: 1.12
    letterSpacing: "-0.025em"
  section-title:
    fontFamily: "Bricolage Grotesque"
    fontSize: "21sp"
    fontWeight: 700
    lineHeight: 1.18
    letterSpacing: "-0.015em"
  headline:
    fontFamily: "Bricolage Grotesque"
    fontSize: "20sp"
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: "-0.015em"
  button:
    fontFamily: "Bricolage Grotesque"
    fontSize: "18.5sp"
    fontWeight: 700
    lineHeight: 1.0
    letterSpacing: "-0.01em"
  title:
    fontFamily: "Bricolage Grotesque"
    fontSize: "16.5sp"
    fontWeight: 600
    lineHeight: 1.25
    letterSpacing: "-0.01em"
  section-label:
    fontFamily: "Figtree"
    fontSize: "14.5sp"
    fontWeight: 600
    lineHeight: 1.25
    letterSpacing: "0em"
  body:
    fontFamily: "Figtree"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: 1.35
    letterSpacing: "0em"
  meta:
    fontFamily: "Figtree"
    fontSize: "13.5sp"
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: "0em"
  overline-caps:
    fontFamily: "Figtree"
    fontSize: "12.5sp"
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: "0.05em"
rounded:
  card: "24dp"
  sheet: "28dp"
  wheel-box: "26dp"
  field: "18dp"
  block: "14dp"
  pill: "999dp"
spacing:
  xs: "4dp"
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  xl: "20dp"
  xxl: "28dp"
components:
  button-primary:
    backgroundColor: "{colors.paper}"
    textColor: "{colors.ink-night}"
    typography: "{typography.button}"
    rounded: "{rounded.pill}"
    height: "56dp"
  button-secondary:
    backgroundColor: "{colors.slate-raised}"
    textColor: "{colors.paper}"
    typography: "{typography.meta}"
    rounded: "{rounded.pill}"
    height: "40dp"
  card-outlined:
    backgroundColor: "{colors.ink-night}"
    rounded: "{rounded.card}"
    padding: "18dp 20dp"
  card-filled:
    backgroundColor: "{colors.slate-raised}"
    rounded: "{rounded.card}"
    padding: "20dp"
  chip:
    backgroundColor: "{colors.slate-raised}"
    textColor: "{colors.paper}"
    typography: "{typography.meta}"
    rounded: "{rounded.pill}"
    height: "40dp"
---

# Design System: Promise

## Overview
**Creative North Star: "Tactile Night"** — an airy, high-contrast ink-navy interface (`#090B18`) where every interactive card, chip, and pill button has physical weight through a **tapered solid bottom ledge**, and plenty of dark breathing room keeps daily focus effortless.

**Strict Anti-Slop & Anti-Material Mandates:**
- **Zero Material 3:** No `androidx.compose.material*` dependency, no ripple, no tonal surface elevation, no Material tonal pastel pill badges (`15% alpha colored background + colored text`), no FABs, no top/bottom divider lines, and no left-aligned checkbox clutter.
- **Zero Mascot:** No cartoon character, eyeballs, or speech-bubble tails anywhere in the product. Emotional energy comes from crisp geometric emblems (faceted rank crests, duotone flame/bolt icons) and tactile motion.
- **One Card, One Thought:** An outlined card never holds nested sub-chips, multi-colored inline spans, or competing trailing badges. It holds at most three elements: `[Leading Icon]` + `[Title (+ 1 calm regular subtitle)]` + `[Single Trailing Control]`.

## Colors
Dark-only. One deep ink canvas, one raised slate structural tone, and crisp paper white for primary text and the single bottom CTA.

### Neutral
- **Ink Night** (`#090B18`): sole screen background and fill of outlined cards.
- **Slate Raised** (`#222430`): card stroke (`1.5dp`) and tapered bottom ledge (`4.5dp`), filled cards, chips, secondary buttons, progress tracks, and wheel selection box.
- **Slate Ledge** (`#1B1E27`): `4dp` bottom ledge under filled `#222430` chips.
- **Drawer Panel** (`#151723`): dimmed/pushed-back background surface.
- **Paper** (`#F4F2FF`): primary text, primary bottom pill button, active nav icon, and `ON` switch track.
- **Paper Ledge** (`#DDDBE6`): `4.5dp` tapered bottom ledge on `#F4F2FF` primary buttons.
- **Text Secondary** (`#A09FB1`): subtitles, section headers, and quiet right-aligned row stats.
- **Text Tertiary** (`#7D8091`): completed/disabled row text and Settings uppercase overlines (~5:1 daylight contrast on `#090B18`).
- **Icon Inactive** (`#4F515E`): unselected bottom-nav icons and distant wheel numbers.

### Accents
- **Violet** (`#9178E6`): progress bar fills, right-aligned `26dp` completion rings, and count dots.
- **Violet Deep** (`#1E174B`) + **Violet Icon** (`#917BE0`): the single tinted callout banner surface (e.g., *Awaiting Exam Score* or *Weekly Chest Ready*).
- **XP Blue** (`#5FA0FE`), **Streak Orange** (`#FC7D5A`), **Mint** (`#0FB380`), **Mint Soft** (`#75E3BE`), **Rose** (`#FF6A6B`), **Sun** (`#F3B440`), **Bubblegum** (`#FFBAE6`), **Sky** (`#B5D1FF`).

### Named Rules
**The Zero-Tonal-Pill Rule (with Hero Aura Exception).** Never place colored text inside a translucent dark-tinted pill on standard list/card screens (`rgba(accent, 0.15)`). Chips and section-header actions are always solid `#222430` (`Slate Raised`) with `#F4F2FF` or status-accent labels; subject/book blocks use 100% solid vibrant fills (`#75E3BE`, `#5FA0FE`, `#FC7D5A`) with `#090B18` text. **Sole documented exception — Hero Aura Pill:** the centered `RankStatusPill` beneath the sculpted rank crest in `Progress` may use a rank-tinted translucent halo (`18%` ambient fill + `42%` accent rim) to harmonize with the full-bleed radial rank glow.

**The Quiet Metadata Rule.** Subtitles and right-aligned XP/progress numbers use `#A09FB1` (`Figtree` 400/500), never multi-colored inline spans on every row.

## Typography
A strict two-family pairing with clear weight contrast:
- **Bold & Display Family — `Bricolage Grotesque`** (natural `100%` width, optical sizing enabled; weights `600`, `700`, `800` only): carries all titles, headings, primary buttons, stat counters, and wheel numbers. Never condense (`wdth 75` is forbidden).
- **Body & UI Family — `Figtree`** (weights `400`, `500`, `600` only): carries subtitles, descriptions, section labels, chips, and metadata so screens feel light and calm rather than all-bold.

### Hierarchy (Strict Visual Ladder)
- **Display** (`Bricolage Grotesque` 800, `30sp`, lh `1.12`, `-0.025em`): screen hero titles (*Study*, *Projects*, profile name).
- **Section Title** (`Bricolage Grotesque` 700, `21sp`, `#F4F2FF` Paper, lh `1.18`, `-0.015em`): all primary section headings (*Routines*, *Signal*, *Noise*, *Exams*, *Homework*, *Active*, *Rank*, *Achievements*, *Weekly Quests*, *Weekly Reward*) paired with calm `Slate Raised` (`#222430`) tactile pill actions (`PromiseCompactPrimaryButton`), keeping pure Paper white `#F4F2FF` exclusive to the single bottom hero CTA.
- **Headline** (`Bricolage Grotesque` 700, `20sp`, lh `1.20`, `-0.015em`): hero card headers (*12-Day Streak*, *Rank 4 · Striker*).
- **Button & Stat** (`Bricolage Grotesque` 700, `18.5sp`, lh `1.0`, `-0.01em`): primary paper pill button label and top-bar counters (`1,240`, `12`, `2`).
- **Card Title** (`Bricolage Grotesque` 600, `16.5sp`, lh `1.25`, `-0.01em`): top-bar centered screen title (*Settings*) and every card/row title (*Finish pitch deck v2*, *Cell Biology*), always clearly subordinate to `Section Title` (`21sp`).
- **Focus Timer** (`Bricolage Grotesque` 800, `74sp` tabular, lh `1.0`): enlarged radial timer digits.
- **Section Label** (`Figtree` 600, `15sp`, `#A09FB1`, Title Case): section headers (*Morning Routines*, *Signal*, *Upcoming Exams*). Uppercase `12.5sp` (`+0.05em`, `#646672`) is reserved strictly for Settings category dividers (*YOU*, *APP*).
- **Body & Meta** (`Figtree` 400 Regular for subtitles `14.5sp`; `500` Medium for chips & right-aligned stats `14sp`, `#A09FB1`): calm supporting copy.

## Layout
- Horizontal screen margin: **16dp**.
- Card stack gap: **10dp**.
- Section-to-section vertical gap: **28dp** (section header to first card: **12dp**).
- Outlined card height: **64–72dp** (`18dp` vertical × `20dp` horizontal padding).
- Flat leaderboard/achievement row height: **60dp** (`40dp` `#222430` circular icon badge, `14dp` gap, title + subtitle, right-aligned muted stat).
- Bottom primary CTA floats cleanly above the bottom nav on `#090B18` with **zero divider lines**.
- Bottom navigation: **4 icons only** (`26dp`), active = solid `#F4F2FF`, inactive = outline `#4F515E`, no labels, no indicator pills.

## Elevation & Depth
Zero drop shadows, zero blur. Depth comes from a **tapered bottom border ledge** (drawn by offsetting the inner fill upward inside the outer rounded shape so the bottom ledge tapers smoothly around the corners):
- **Primary Paper Pill (`#F4F2FF`):** `4.5dp` `#DDDBE6` bottom ledge.
- **Outlined Card (`#090B18`):** `1.5dp` top/side `#222430` stroke tapering into a `4.5dp` `#222430` bottom ledge.
- **Slate Chip (`#222430`):** `4dp` `#1B1E27` bottom ledge.
- **Solid Subject Block:** `4dp` bottom ledge in the block hue darkened ~15% in lightness.
- **Press Physics:** Pressing translates the top face down by `4dp` over `80ms` (collapsing the ledge to `0dp`) with a subtle haptic tick; releasing springs back.

## Shapes
- Outlined cards, filled cards, promo banners: **24dp** radius.
- Drum wheel center highlight: **26dp** radius (`148 × 72dp`).
- Solid subject/book tiles: **14dp** radius.
- Buttons, chips, progress bars, switches: **999dp** full pill.

## Components
### Outlined Action / Task Row
- `#090B18` fill, `24dp` radius, `1.5dp` `#222430` stroke + `4.5dp` `#222430` bottom ledge.
- **Left:** `28dp` duotone accent icon (or `24dp` outline chrome icon in Settings).
- **Center:** `Bricolage Grotesque 600 17sp` `#F4F2FF` title + optional single-line `Figtree 400 14.5sp` `#A09FB1` subtitle.
- **Right (strictly one):**
  - **Completion Ring:** `26dp` circle with `2.5dp` `#9178E6` stroke (always on the **right**, never on the left). Completed state fills with `#9178E6` + `#090B18` check, and dims text to `#646672`.
  - **Chevron:** `20dp` `#A09FB1` right chevron.
  - **Switch:** `52 × 30dp` pill (`ON` = `#F4F2FF` track + `22dp` `#090B18` knob; `OFF` = `#222430` track + `#A09FB1` knob).

### Icons (Strict Two-Family Architecture)
Every icon in Promise belongs to one of two custom-drawn vector families — never generic thin wireframes and never translucent M3 duotone tints:

1. **Styled Die-Cut Sticker Icons (`32×32` grid, 100% opaque 3-layer construction):**
   - **Construction:**
     1. *Outer Vinyl Rim:* Icon silhouette stroked at `7.0` (`strokeJoin = Round`, `strokeCap = Round`) in 100% solid accent color.
     2. *Dark Ink Channel:* Same silhouette filled and stroked at `3.0` in solid `#070812` (never transparent, even on `#222430` or `#1E174B` cards).
     3. *Solid Accent Core & Ink Cutouts:* Interior body filled 100% opaque in the accent color, with `#070812` (`2.2` stroke) inner details (`+ / −` on Math, center spine on Book, liquid wave in Flask, perforation dashes on Ticket, inner flame loop on Flame, hands on Clock).
   - **Where used:** Top-bar live stat counters (`1,240 ⚡`, `12 🔥`, `2 ❄️`), hero cards & `#1E174B` banners, `#222430` horizontal chips, `Signal` task rows, `Study` exam/homework rows, and `Progress` quests & achievement badges.

2. **Minimal Geometric Icons (`24×24` grid, `2.3dp` rounded monoline):**
   - **Construction:** Confident `2.3dp` round-cap/round-join geometric strokes in `#F4F2FF` or `#A09FB1` with minimal primitives (asymmetric 3-bar menu, smooth 8-lobe flower gear, 5-bar symmetric haptic pulse wave, floating-head user, diagonal capsule pen).
   - **Bottom Navigation Pairs (`26dp`):** Inactive tabs use `#4F515E` `2.3dp` minimal outlines; the active tab switches to a **100% solid `#F4F2FF` silhouette with `#090B18` negative-space cutouts** (e.g., open book split by dark spine, trophy with detached vertical pill handles).
   - **Flat 1-Layer Bolt:** Used exclusively inside the `#F4F2FF` primary bottom button (`Start Focus ⚡` in `#5FA0FE`) and on muted right-aligned row XP (`⚡ 350 XP` in `#A09FB1`).
   - **Where used:** Top-bar chrome (`menu`, `←`, `✕`, `+`, `settings`), `Settings` rows, `Noise` maintenance tasks, trailing `>` chevrons, and the bottom navigation bar.

### Drum Wheel Picker
- Vertical wheel on `#090B18` with a `#222430` center highlight (`148 × 72dp`, `26dp` radius).
- Numbers in `Bricolage Grotesque 800`: selected `48sp` `#F4F2FF`, `±1` `36sp` `#A09FB1`, `±2` `28sp` `#646672`, `±3` `22sp` `#4F515E`.

## Do's and Don'ts
### Do:
- **Do** use `Bricolage Grotesque` (`600/700/800`, natural `100%` width) for every title, heading, button, and stat counter, and `Figtree` (`400/500/600`) for subtitles, chips, and labels.
- **Do** place task/option completion rings (`#9178E6`) on the **right** side of cards, with the category/feature duotone icon on the **left**.
- **Do** leave generous `#090B18` space and keep cards to a single clear thought.

### Don't:
- **Don't** include any mascot, character eyes, or speech bubbles.
- **Don't** use Material 3 components, ripples, divider lines, FABs, or translucent tinted pill badges.
- **Don't** condense `Bricolage Grotesque` (`wdth < 100`) or set subtitles/metadata in bold weights.
