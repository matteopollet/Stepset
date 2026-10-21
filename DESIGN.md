---
name: Stepset
description: Strength programs run one step at a time, in Material 3 Expressive on the user's own dynamic color.
colors:
  # Static fallback scheme (Color.kt), used only when dynamic color is unavailable (Android 11 and below).
  # On Android 12+ every role below is replaced by the wallpaper-derived dynamic scheme.
  primary: "#415F91"
  on-primary: "#FFFFFF"
  primary-container: "#D6E3FF"
  on-primary-container: "#284777"
  secondary-container: "#DAE2F9"
  on-secondary-container: "#3E4759"
  tertiary-container: "#FAD8FD"
  on-tertiary-container: "#573E5C"
  error: "#BA1A1A"
  surface: "#F9F9FF"
  on-surface: "#191C20"
  on-surface-variant: "#44474E"
  surface-container: "#EDEDF4"
  surface-container-high: "#E7E8EE"
  outline-variant: "#C4C6D0"
  dark-primary: "#AAC7FF"
  dark-on-primary: "#0A305F"
  dark-primary-container: "#284777"
  dark-on-primary-container: "#D6E3FF"
  dark-secondary-container: "#3E4759"
  dark-on-secondary-container: "#DAE2F9"
  dark-tertiary-container: "#573E5C"
  dark-on-tertiary-container: "#FAD8FD"
  dark-error: "#FFB4AB"
  dark-surface: "#111318"
  dark-on-surface: "#E2E2E9"
  dark-on-surface-variant: "#C4C6D0"
  dark-surface-container: "#1D2024"
  dark-surface-container-high: "#282A2F"
  dark-outline-variant: "#44474E"
typography:
  numeral-stage:
    fontFamily: "Google Sans Flex"
    fontSize: "104sp"
    fontWeight: 600
    lineHeight: "108sp"
    letterSpacing: "-0.02em"
    fontFeature: "tnum"
    fontVariation: "'wght' 600, 'ROND' 100"
  numeral-timer:
    fontFamily: "Google Sans Flex"
    fontSize: "120sp"
    fontWeight: "760 to 240 (continuous), 800 in overtime"
    lineHeight: "124sp"
    letterSpacing: "-0.02em"
    fontFeature: "tnum"
    fontVariation: "'wght' 240..800, 'ROND' 100"
  numeral-chip:
    fontFamily: "Google Sans Flex"
    fontSize: "22sp"
    fontWeight: 600
    lineHeight: "28sp"
    letterSpacing: "-0.02em"
    fontFeature: "tnum"
    fontVariation: "'wght' 600, 'ROND' 100"
  numeral-row:
    fontFamily: "Google Sans Flex"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "24sp"
    letterSpacing: "-0.02em"
    fontFeature: "tnum"
    fontVariation: "'wght' 500, 'ROND' 100"
  headline-medium:
    fontFamily: "Google Sans Flex"
    fontSize: "28sp"
    fontWeight: 600
    lineHeight: "36sp"
  headline-small:
    fontFamily: "Google Sans Flex"
    fontSize: "24sp"
    fontWeight: 600
    lineHeight: "32sp"
  title-large:
    fontFamily: "Google Sans Flex"
    fontSize: "22sp"
    fontWeight: 500
    lineHeight: "28sp"
  title-medium:
    fontFamily: "Google Sans Flex"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "24sp"
    letterSpacing: "0.15sp"
  title-small:
    fontFamily: "Google Sans Flex"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "0.1sp"
  body-large:
    fontFamily: "Google Sans Flex"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
    letterSpacing: "0.5sp"
  body-medium:
    fontFamily: "Google Sans Flex"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
    letterSpacing: "0.25sp"
  body-small:
    fontFamily: "Google Sans Flex"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
    letterSpacing: "0.4sp"
  label-large:
    fontFamily: "Google Sans Flex"
    fontSize: "14sp"
    fontWeight: 600
    lineHeight: "20sp"
    letterSpacing: "0.1sp"
  label-medium:
    fontFamily: "Google Sans Flex"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.5sp"
rounded:
  cell: "12dp"
  row: "20dp"
  value: "24dp"
  banner: "28dp"
  stage: "40dp"
  pill: "full (ButtonDefaults.shapes, morphs on press)"
spacing:
  xxs: "4dp"
  xs: "8dp"
  sm: "12dp"
  md: "16dp"
  lg: "20dp"
  xl: "24dp"
  xxl: "32dp"
components:
  stage-target:
    backgroundColor: "{colors.primary-container}"
    textColor: "{colors.on-primary-container}"
    typography: "{typography.numeral-stage}"
    rounded: "{rounded.stage}"
    padding: "24dp 20dp"
  stage-resting:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.stage}"
    padding: "16dp 0"
  tappable-value:
    textColor: "{colors.on-primary-container}"
    typography: "{typography.numeral-stage}"
    rounded: "{rounded.value}"
    padding: "4dp 12dp"
  button-set-done:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.title-large}"
    rounded: "{rounded.pill}"
    height: "96dp"
    width: "fill"
  up-next-row:
    backgroundColor: "{colors.surface-container-high}"
    textColor: "{colors.on-surface}"
    typography: "{typography.title-medium}"
    rounded: "{rounded.value}"
    padding: "14dp 20dp"
  rep-correction-toggle:
    typography: "{typography.numeral-chip}"
    height: "56dp"
  numpad-key:
    typography: "{typography.numeral-chip}"
    rounded: "{rounded.pill}"
    height: "60dp"
  numpad-key-tonal:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-secondary-container}"
    rounded: "{rounded.pill}"
    height: "60dp"
  numpad-field-toggle:
    height: "88dp"
  overview-row:
    backgroundColor: "{colors.surface-container-high}"
    typography: "{typography.title-medium}"
    rounded: "{rounded.row}"
    padding: "12dp 16dp"
  overview-row-current:
    backgroundColor: "{colors.primary-container}"
    rounded: "{rounded.row}"
    padding: "12dp 16dp"
  set-cell:
    textColor: "{colors.on-surface-variant}"
    typography: "{typography.numeral-row}"
    rounded: "{rounded.cell}"
    width: "76dp"
    height: "40dp"
  set-cell-done:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-secondary-container}"
    typography: "{typography.numeral-row}"
    rounded: "{rounded.cell}"
    width: "76dp"
    height: "40dp"
  resume-banner:
    backgroundColor: "{colors.primary-container}"
    textColor: "{colors.on-primary-container}"
    typography: "{typography.title-medium}"
    rounded: "{rounded.banner}"
    padding: "12dp 16dp 12dp 24dp"
  list-item-segmented:
    backgroundColor: "{colors.surface-container}"
---

# Design System: Stepset

## Overview

**Creative North Star: "The Cook-Mode Step"**

Stepset runs a workout the way a recipe app runs cook mode: one full-screen step, the target at arm's-length scale, one thumb action. The world is stock Material 3 Expressive on the user's dynamic color (`MaterialExpressiveTheme` with `MotionScheme.expressive()`), so it reads as part of the Pixel rather than as a branded fitness product. Identity comes from three things only: a tonal stage that carries the current target, Google Sans Flex numerals in four fixed sizes, and Material shape morphs that carry state.

Density is deliberately low in the session and ordinary elsewhere. The session screen stacks, top to bottom: app bar with elapsed time, wavy progress, exercise header, the stage (takes all remaining height), the logged-set correction row (rest only), and a 96dp full-width primary button. Seeing and changing the whole workout (correct a set, move to another exercise, extra set, finish or skip, swap, add) lives in one place, the Overview sheet, one tap away in the app bar. Programs, Stats, History, Import and Settings use a Pixel-style large flexible top app bar over segmented list groups.

The rest phase is the signature: the stage turns neutral and hosts a colored blob that morphs circle → cookie → burst as rest runs out, while the countdown numerals thin from weight 760 to 240. Progress is legible from a bench without reading the number.

**Key Characteristics:**
- Dynamic color first; the static fallback is a blue-grey Material baseline, not a brand palette.
- One typeface, Google Sans Flex (OFL, bundled), with the rounded axis (ROND 100) reserved for numerals.
- Hierarchy in the session comes from numeral scale, not from weight or color changes.
- Flat tonal layering; no custom shadows.
- Shape is a state channel: rest phase, pressed buttons, and connected button groups all speak through corner and silhouette.

## Colors

The palette is whatever the device's dynamic scheme provides; the values in the frontmatter are the static fallback from `ui/theme/Color.kt` and are the only hex literals in the app.

### Primary
- **Stage Blue** (primary-container / on-primary-container): the lifting stage, the current row in the Overview, the resume banner, the empty-state cookie, and the "resting" rest blob. It marks "what you are doing now".
- **Action Ink** (primary / on-primary): the 96dp "Set done" button, the selected rep-correction toggle, the overtime rest blob, "Set N of M", section headers, and the 2dp outline of the next set cell. The only filled-strong color on a session screen.

### Secondary
- **Logged Grey-Blue** (secondary-container / on-secondary-container): completed set cells in the Overview, tonal buttons (rest −15 s / +30 s / Skip, numpad ±, previous, bodyweight), the import format card.

### Tertiary
- **Almost Mauve** (tertiary-container / on-tertiary-container): the "almost done" rest blob and the all-done stage. Tertiary means "a phase is ending".

### Neutral
- **Surface** (surface / on-surface): screen background and session top app bar.
- **Rest Stage** (surface-container): the stage while resting, and the container of segmented list items outside the session.
- **Raised Row** (surface-container-high): Overview rows.
- **Quiet Text** (on-surface-variant): plan summaries, hints, elapsed clock, pending set cells.
- **Hairline** (outline-variant): 1dp border of pending set cells.
- **Error** (error): destructive actions only (remove exercise text, the numpad delete icon).

### Named Rules
**The Dynamic First Rule.** Every color is read from `MaterialTheme.colorScheme` roles. Hex literals live only in the fallback schemes in `Color.kt`.

**The Three Phase Rule.** Rest phases map to roles, never to new colors: resting = primary-container, almost done = tertiary-container, overtime = primary.

**The Tint Not Paint Rule.** Tappable values on the stage are shown with the current content color at 8% alpha, and secondary stage text at 78% alpha, so they stay correct on any dynamic scheme.

## Typography

**Display Font:** Google Sans Flex (bundled variable font, `res/font/google_sans_flex.ttf`)
**Body Font:** Google Sans Flex
**Numeral Font:** Google Sans Flex with ROND 100, tabular figures (`tnum`), letter spacing −0.02em

**Character:** One family, two voices. Text uses the plain axis; every number the lifter reads in a glance uses the rounded axis, which gives the session its soft, Pixel-clock feel.

### Hierarchy
The Material 3 baseline scale is kept (sizes and line heights from the library defaults), with family swapped and three weight overrides: headlines 600, titleLarge 500, labelLarge 600.

- **Headline** (600, 28sp / 24sp): exercise name on the step (headlineMedium); sheet titles, empty-state titles (headlineSmall).
- **Title** (500, 22sp / 16sp / 14sp): primary button labels and session name (titleLarge); rest phase label, caption under the target, the progression line (titleMedium); "next" line during rest, logged-set line, section headers (titleSmall).
- **Body** (400, 16sp / 14sp / 12sp): last-time line and empty-state body (bodyLarge); plan summaries (bodyMedium); hints (bodySmall).
- **Label** (600 / 500, 14sp / 12sp): "Up next" overline, bodyweight key, outcome badges (labelLarge); numpad field labels (labelMedium).

### The four numerals (`Numerals` in `Type.kt`)
- **Stage** (104sp / 108sp, weight 600): the target load and reps. Auto-sizes down to 36sp rather than wrapping.
- **Timer** (120sp / 124sp, weight variable): the rest countdown. Weight = 760 − 520 × elapsed fraction, 800 in overtime; snapped to steps of 25 and cached per weight. Auto-sizes down to 20sp.
- **Chip** (22sp / 28sp, weight 600): numpad digits and rep-correction toggles.
- **Row** (16sp / 24sp, weight 500): elapsed session clock, Overview set cells, history set lines.

### Named Rules
**The Four Numerals Rule.** Any number a lifter reads mid-session uses one of the four `Numerals` styles. Hierarchy comes from scale alone.

**The Thinning Clock Rule.** Only the rest timer varies weight at runtime. No other text animates its axes.

## Layout

Single-column, phone-first. The session screen uses a 16dp horizontal gutter, 16dp bottom padding and a 12dp vertical gap between blocks; the stage takes `weight(1f)` so it fills whatever height remains. The primary action sits last, at the bottom, in the thumb zone.

Spacing is a 4dp-based rhythm, observed values 4, 8, 12, 16, 20, 24, 32dp. Stage content pads 20dp horizontally and 24dp vertically; the rest instrument uses a square side of min(width − 32dp, height), with text limited to 62% of that side so it stays inside the burst's valleys.

Touch targets in the session are oversized: primary button 96dp tall, numpad field toggles 88dp, numpad Done 64dp, keys 60dp, rep-correction toggles 56dp.

Top-level screens (Programs, Stats, History, Settings) use `StepsetScaffold`: a `LargeFlexibleTopAppBar` that collapses on scroll, with a `ShortNavigationBar` below. Secondary screens get a back arrow and own their bottom inset. No tablet or landscape layout exists yet.

## Elevation & Depth

Flat by default. Depth is tonal: surface → surface-container → surface-container-high → primary-container, each step closer to "act on this". No custom shadow or tonal elevation is set anywhere; only Material components with built-in elevation (modal bottom sheets, extended FAB, dropdown menu) cast shadows, at their defaults.

### Named Rules
**The Tonal Step Rule.** To raise something, move it one surface-container step up or into a container role. Do not add shadows.

## Shapes

Generously rounded rectangles for containers, Material shape morphs for state.

- **Stage** (40dp): the lifting stage, rest stage, and all-done stage.
- **Value** (24dp): tappable stage values.
- **Overview row** (20dp) and **set cell** (12dp).
- **Banner** (28dp top corners only): the resume banner above the navigation bar; the import format card also uses 28dp.
- **Buttons** use `ButtonDefaults.shapes()` (fully rounded at rest, squarer when pressed). Adjacent choices use connected button groups (`connectedLeading/Middle/TrailingButtonShapes`) with `ButtonGroupDefaults.ConnectedSpaceBetween` gaps.
- **Lists** use `ListItemDefaults.segmentedShapes` with `SegmentedGap` spacing: grouped items with outer corners rounded.
- **Material shapes** (`MaterialShapes`): Circle (resting), Cookie9Sided (almost done, and empty-state badge), SoftBurst (overtime). Transitions use `Morph` via `ui/common/MorphShape.kt`.

### Motion
Motion explains a state change, a direction or a relationship; nothing animates only because it can. Material components follow `MotionScheme.expressive()`. Entrances use a decelerating curve, exits an accelerating one, and exits are shorter than entrances.

- **Navigation:** top-level tabs fade through (out 90ms, in 210ms after it). Going deeper uses the shared X axis: the screens shift a tenth of the width and cross-fade over 300ms; back reverses the direction. The predictive back gesture previews that same return while following the finger (linear slide and cross-fade), instead of the library's default shrink to the centre; between tabs it is a plain fade. The bottom bar (resume banner and navigation) slides down and up in the same 300ms instead of vanishing, so content resizes in step.
- **Stage:** lifting ↔ rest content fades in 220ms / out 150ms while the container color animates.
- **Stage numerals:** a new load or rep value rolls in like a clock digit, half its height, up when it grows and down when it shrinks (in 220ms, out 150ms); a change without a direction (bodyweight, AMRAP) cross-fades.
- **Exercise name:** cross-fades (220 / 120ms) when the session moves to another exercise.
- **Progress:** the wavy bar fills over 400ms when a set is logged.
- **Rest instrument (the authored moment):** color 400ms, shape morph 600ms, linear rotation of one turn per 24 s while resting and per 6 s in overtime.
- **Deliberately still:** list and screen entrances, stats charts, and the stage while a set is being lifted. Content is there at once.

When system animations are off, Compose durations collapse, morphs snap and rotation stops. The rest clock recomposes every 50ms; elsewhere every 1 s.

## Components

### Buttons
- **Shape:** expressive pill that squares on press (`ButtonDefaults.shapes()`).
- **Primary ("Set done" / "Finish"):** filled primary, full width, 96dp tall, 28dp check icon + 12dp gap + titleLarge label. During rest the label names the set it will log ("Set 1 done").
- **Tonal:** `FilledTonalButton` for secondary, repeatable actions (rest adjust, skip, "Do now", numpad ±).
- **Text:** `TextButton` for low-weight actions (reopen, edit next target, dialog actions).

### Connected toggles
- **Rep correction:** a row of `ToggleButton`s (target − 3 to target + 1) in a connected group, 56dp tall, Chip numerals. Selected = primary fill. Appears only during rest, below the stage.
- **Numpad fields:** two connected toggles (Load, Reps), 88dp tall.

### Cards / Containers
- **Stage:** `Surface` with 40dp corners; primary-container while lifting, surface-container while resting (animated), tertiary-container when all is done.
- **Tappable value:** 24dp-corner surface at content color 8% alpha, opens the numpad.
- **Terms on the plan line:** the header's plan summary ("3 × 8–10 · 30 kg · RIR 2"), on screen through lift and rest, ends with an 18dp outlined help icon (a question mark, distinct from the exercise-info "i") when it holds jargon; a tap opens a dialog that explains, in one plain sentence each, only the terms this exercise uses.
- **Empty stage:** a free session before its first exercise shows the stage in primary-container (ready to act) with "Ajoute ton premier exercice", and the 96dp primary button becomes "+ Ajouter un exercice". When every exercise is done the stage turns tertiary-container and carries a tonal "+ Ajouter un exercice".
- **Progression line:** under the target, in primary titleMedium, "Progression · +2,5 kg" or "+1 rep" when the proposed set pushes past last time; "Objectif · …" when the user moved off the suggestion.
- **Outcome badge:** in the workout detail, beside an exercise name: "Record" on primary with a trophy icon, or the gain over last time ("+2,5 kg", "+1 rep") on secondary-container; 8dp corners, labelLarge. A primary summary line ("1 record · 2 en progrès") sits under the workout totals.

### Inputs / Fields
- **Numpad sheet:** modal bottom sheet opened fully expanded, 16dp gutter, 8dp gaps. 4 × 4 keys: digits are outlined buttons, utilities (+, −, previous, bodyweight) are tonal. First key press replaces the value; ± steps 2.5 kg or 5 lb. The decimal key shows the locale separator, matching every displayed load. Optional "apply to remaining sets" checkbox row, then a 64dp Done button; when editing a logged set, a 64dp outlined delete button in error color sits to its left and always asks for confirmation.

### Navigation
- **Bottom:** `ShortNavigationBar` with four destinations (Programs, Stats, History, Settings); outlined icons at rest, rounded filled icons when selected.
- **Resume banner:** primary-container strip with 28dp top corners above the navigation bar while a workout is active, showing the rest countdown or elapsed time and a Resume button.
- **Session top bar:** small `TopAppBar` on surface, session name (titleLarge) over the elapsed clock (Numerals.Row); actions: Overview grid, overflow menu (Finish, Discard in error color).
- **Progress:** `LinearWavyProgressIndicator`, full width, sets done ÷ planned sets.

### Sheets
- **Overview sheet:** the single place to see and change the workout. One 20dp-corner row per exercise, current row in primary-container; an "Ensuite" / "Passé" label beside the name. Each row holds a horizontally scrolling line of set cells, 40dp tall and at least 76dp wide: done = secondary-container fill, next = 2dp primary border, pending = 1dp outline-variant border. Tap a row to move to that exercise (reopening a finished one), a done cell to correct it in the numpad. The current row adds tonal actions sized to their labels: + Série, Terminer (or Passer before any set), Remplacer. A full-width outlined row closes the list: + Ajouter un exercice. Rows never reorder.
- **History set cells:** the workout detail reuses the set-cell look (40dp tall, at least 76dp wide, 12dp corners, secondary-container); a trailing outlined + cell adds a set.

### Rest instrument (signature)
A square blob drawn with `MorphShape`, colored by phase (see The Three Phase Rule), slowly rotating, with the phase label (titleMedium) above the Timer numeral. Below it: −15 s, +30 s, Skip tonal buttons and a text button naming the next set, with an edit icon. The timer text is a polite live region.

### Stats instruments
The Stats screen is a stack of **instruments**: one 40dp-corner (stage radius) tonal block per question, with a titleMedium header and 20dp padding. The hero instrument (Rhythm) sits on primary-container and flips to tertiary-container when the cadence slips — tertiary keeps its "this needs a look" meaning from the rest phases. List instruments (Charges, À surveiller) sit on surface-container with a primary header.

Inside them, charts are drawn by hand, never with a chart library: the week strip is one capsule per week whose height follows the session count (empty weeks stay stubs at 16% alpha), and the sparkline is a 2.5dp round-cap line ending in a dot. Charts that carry values are read, not guessed: tap or slide horizontally (the shared `scrub` modifier, vertical scroll passes through, a segment haptic tick per change) to pick a week or a session. The picked item is named above the chart in titleSmall with its value in Numerals ("Semaine du 13 oct. · 2 séances", "7 sept. 2026 · 72,5 kg × 9"); the latest is picked by default so the chart always says what it shows. The picked capsule takes the full accent while the others step back to 45%; the picked dot grows with a surface ring over a 1dp outline guide. Axis ends name the window ("il y a 11 semaines", first and last dates) and the progress chart labels its lightest and heaviest loads. Trend state rides on the same verdict colors: primary for rising, on-surface-variant for flat/new, tertiary for slipping. Exercise rows pair the last best set in Numerals.Row with a qualifier in bodyMedium, joined in one annotated string so they wrap as a unit. A row tap opens the shared `ExerciseProgressSheet`.

### Empty state
A 144dp Cookie9Sided badge in primary-container holding a 56dp icon, then headlineSmall title, bodyLarge body in on-surface-variant, and the actions that fill the screen. On Programs the actions are ranked: training first (filled "Commencer une séance libre"), then a tonal "Ajouter un programme", then a text button for the example program.

### Programs home
Two groups, in reading order. **Train now:** the next-session card (primary-container, 40dp, filled "Démarrer") and, 8dp under it, a full-width 56dp tonal "▶ Commencer une séance libre": both start actions share the play icon. **Library:** after a 16dp break, a "Mes programmes" section header over one segmented list whose items carry only the program name (titleMedium) and its sessions on one line; no chevrons, no status icons. The extended FAB "+ Ajouter un programme" is the screen's only "+".

### Create row
Every action that brings something new into being uses one component, `CreateRow`: full width, 20dp corners, transparent with a 1dp outline-variant border (the pending-cell language: not there yet), a leading icon, titleMedium label and an optional bodyMedium line. It carries "Créer à la main" on Ajouter un programme, "Ajouter une séance" in the program review, and "Ajouter un exercice" at the end of the Overview sheet.

### Name suggestions
Dialogs that ask for an exercise name show the exercises already lifted that match the typed text as `SuggestionChip`s in a `FlowRow` (at most six), so a tap reuses the exact spelling the history and the progression suggestions know.

## Do's and Don'ts

### Do:
- **Do** read every color from `MaterialTheme.colorScheme`; add hex only to the fallback schemes in `Color.kt`.
- **Do** use one of the four `Numerals` styles for any number read in a session (Stage 104sp, Timer 120sp, Chip 22sp, Row 16sp).
- **Do** keep the session to one step: header, stage, and one full-width 96dp primary button at the bottom.
- **Do** express state with Material shapes and container roles (Circle, Cookie9Sided, SoftBurst; primary / tertiary containers) before adding icons or text.
- **Do** keep set-logging controls (primary button, numpad keys and fields, rep correction) at 56dp or taller; secondary rest controls use default Material button heights.
- **Do** honor disabled animations: snap morphs, stop rotation.
- **Do** use segmented list items and `StepsetScaffold` for new list screens.
- **Do** group stat-like content into `Instrument` blocks (40dp tonal surfaces) rather than generic cards.
- **Do** plot a sparkline on the same metric its verdict is computed on — load first, then reps — so the chart never contradicts the label.

### Don't:
- **Don't** render the session step as a scrolling list of set rows with checkboxes; the full set list lives only in the Overview sheet.
- **Don't** add shadows or custom elevation; move one tonal step instead.
- **Don't** introduce a second typeface or use the rounded numeral axis for running text.
- **Don't** animate font weight anywhere but the rest timer.
- **Don't** reorder Overview rows as state changes; values change in place.
