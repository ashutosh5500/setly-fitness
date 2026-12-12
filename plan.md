# Setly UI/UX plan

Goal: make Setly simple and self-explanatory for gym-goers, **without changing functionality**.
All UI work follows the project skill: `.claude/skills/setly-ui/SKILL.md` (referenced from `CLAUDE.md`).

## Done

### Project setup
- Added the `setly-ui` skill and `CLAUDE.md` (UI rules, build/run commands).
- Local build tooling installed in `~/dev/` (JDK 25, Android SDK 37); debug build runs on the Galaxy phone over USB.
- Added `material-icons-core` so screens use real icons instead of text glyphs.
- Added shared `ScreenEdgePadding` (24dp) in `ui/theme/Dimens.kt`.

### 1. Welcome screen (`feature/settings/WelcomeScreen.kt`)
- One header ("Setly" + tagline), no duplicate titles, no guide button or pop-ups.
- Two large unit cards with the unit (`kg` / `lb`) as the hero text; theme chips with a checkmark on the selected one.
- Missing-unit error is now inline instead of a modal.
- One primary "Continue" button with a real arrow icon.
- Unused strings removed; `SettingsFlowTest` updated.

### 2. Today log (`TodayContent.kt`, `WorkoutLogComponents.kt`, `WorkoutScreen.kt`)
- Header is just the date bar: `‹ Today ›` (Today / Yesterday / Tomorrow / short date), calendar icon, real arrow icons.
- Empty day: "No sets yet" + one hint + a single Routines shortcut; removed the duplicate catalogue/calendar cards and the first-run guide.
- Pinned bottom actions: one "Add exercise" button (+ icon) and a quiet "Copy previous workout".
- Totals card: volume is the headline number; duplicate title removed.
- Bottom tab bar uses real icons (list, calendar, bar chart, more) with a bold/tinted selected tab; analysis/calendar shortcut cards removed (the tabs cover them).

### 3. Logged exercises list (`ExerciseLogCard.kt`)
- One card per exercise: name + category/set count, numbered set rows with weight × reps as the large text, thin inset dividers, space between cards.
- "Planned" / "Pending" labels moved to `strings.xml`; `⋮` glyph replaced with an icon.
- Old `SetRow` removed.

### 4. Workout groups (`WorkoutGroupBlock.kt`, `ExerciseActions.kt`)
- Grouped exercises render as one block: tinted, outlined in the group colour, header with colour dot, name, exercise count and edit icon; member cards sit inside.
- Standalone "Group exercises" button removed.
- Each exercise's `⋮` menu now handles grouping:
  - ungrouped: **Add to group** → existing groups, or **New group** (editor opens with the exercise pre-selected);
  - grouped: **Move to group** → other groups, or **Remove from group** (a group left with fewer than two exercises is dissolved).
- New `moveExerciseToGroup` in `WorkoutViewModel`; `WorkoutGroupFlowTest` updated to use the menu.

### 5. Routines (`RoutineScreen.kt`)
- Each level (routines → days → exercises) is: title, list, one primary button pinned at the bottom (with icon).
- Rare actions moved into one ⋮ menu beside the title: routine = Edit notes / Rename / Duplicate / Delete; day = Rename / Group exercises / Delete day.
- Removed the "TRAINING PLANS" count card and the "FIRST EXERCISE" card; clear empty states (title + one hint) at every level.
- Real icons: chevrons on rows, up/down arrows for reordering (shown only when there are 2+ items), edit icon on groups.
- Day screen: "Add exercise" (outlined) and "From a past workout" side by side.
- Targets dialog: fields first, then a labelled "When the day starts" dropdown; Remove in error colour, separated by a divider. Delete/Remove confirmations in error colour.
- Start dialog: only shows the date when it isn't today.
- All text moved to `strings.xml` (plurals for days / exercises / planned sets); `RoutineFlowTest` opens the ⋮ menu.
- Verified: build passes, `RoutineFlowTest` (2 tests) passes on the phone. Not yet reviewed: light mode, 200% font.

### 6. Routines, round 2 (user: "not getting the purpose")
- Routines list explains itself: "Save the workouts you repeat. Tap Start and today's log fills with your exercises and targets." Routine rows list their day names.
- Routine page: one card per day listing its exercises, with a **Start <day>** button on the card (no need to open the day). Card tap = edit the day.
- Start runs straight away with the default mode; the mode dialog only shows when the log isn't on today, or via day ⋮ "Other ways to start". Day reordering moved to the day's ⋮ menu.
- Wording: "workout day" → "day"; exercise rows show the target ("3 sets · 60 kg × 8") instead of "3 planned sets".

### 7. Set-logging screen (`ExerciseTracking` in `WorkoutScreen.kt`, `SessionSetTable.kt`)
- Top bar shows the exercise name; giant title, "ACTIVE SESSION" label and History/Progress/Records tabs removed from the log page (History & Progress are in ⋮; the tab row still shows on those pages with a Log tab to return).
- Order: category + workout time, "Last time: …" (same set number from the last earlier workout), weight/reps with −/+ steppers (user's increment), **Save set**, then Add note / Clear (Cancel edit while editing), rest bar, Today's sets.
- Removed: fixed ±2.5/±5 buttons (duplicated the steppers), "Add set" (it only cleared fields → now "Clear"), "Workout log" button (Back does it), the Set/Previous/Status table header and ghost row.
- Set rows: number, set as large text, "Planned/Pending · last time …", note, checkbox; Delete (red) appears only on the set being edited.
- "Log set" → "Save set"; tests updated. Instrumented tests NOT re-run (they wipe phone data).

### 8. Rest timer hidden (user: "we don't need a rest timer")
- Hidden from the UI only: no countdown bar (Today / logging screens), no ⋮ "Rest timer" entry, no "Allow automatic rest" option in the group dialog, and it never auto-starts after a set.
- Kept on purpose: `RestTimerState` / `RestTimerService` / `RestTimerUi` code, saved settings and the group's stored `startRestTimer` value, so backups and data are unchanged and it can be brought back.
- Tests now assert the timer does not start (`RoutineFlowTest`, `WorkoutGroupFlowTest`).

### Verification status
- `./gradlew :app:assembleDebug` and `:app:compileDebugAndroidTestKotlin` pass.
- Checked by hand on the phone in dark mode only (welcome, empty/populated Today, cards, group block).
- **Not yet done:** instrumented tests have not been run (only compiled); light mode, large font sizes and the new ⋮ group menu visuals have not been reviewed.
- **Nothing is committed yet** (all changes are in the working tree on `setly-refactoring`).

## To do

### Next screens
- [x] **Routine screen** — done (see 5 above).
- [ ] **Add exercise screen** (exercise library: `ExerciseLibrary.kt`, plus the create-exercise dialog): drop the extra "Training" / "Exercise library" cards above the list, make search and categories the focus, shorten the first-visit guide, make picking an exercise the obvious primary action.

### Later (noted while working, not requested yet)
- [x] Set-tracking screen — done (see 7).
- [ ] Regroup the **More menu** (currently 14 flat items) into Plan / Tools / This workout / App.
- [ ] Replace remaining text-glyph icons (`‹`, `+`, `⋮`, `›`) in the non-home toolbar and elsewhere.
- [ ] Split `WorkoutScreen.kt` (~1,400 lines) into one file per screen; move string routes to a sealed `Screen` type.

### Housekeeping
- [ ] Run the instrumented tests on the phone (`connectedDebugAndroidTest`) and fix anything the UI changes broke.
  **Warning:** `connectedDebugAndroidTest` uninstalls the app (wiping its data) and fails if a newer versionCode is installed. Back up first, or use an emulator.
- [ ] Review light mode and 200% font scale on every redone screen.
- [ ] Commit the work in small, per-screen commits.
