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

### Verification status
- `./gradlew :app:assembleDebug` and `:app:compileDebugAndroidTestKotlin` pass.
- Checked by hand on the phone in dark mode only (welcome, empty/populated Today, cards, group block).
- **Not yet done:** instrumented tests have not been run (only compiled); light mode, large font sizes and the new ⋮ group menu visuals have not been reviewed.
- **Nothing is committed yet** (all changes are in the working tree on `setly-refactoring`).

## To do

### Next screens
- [ ] **Routine screen** (`RoutineScreen.kt`, ~570 lines): review against the skill; simplify the flow for creating routines, days and exercises; clear empty state; real icons; strings to `strings.xml`.
- [ ] **Add exercise screen** (exercise library: `ExerciseLibrary.kt`, plus the create-exercise dialog): drop the extra "Training" / "Exercise library" cards above the list, make search and categories the focus, shorten the first-visit guide, make picking an exercise the obvious primary action.

### Later (noted while working, not requested yet)
- [ ] Regroup the **More menu** (currently 14 flat items) into Plan / Tools / This workout / App.
- [ ] **Set-tracking screen** (`ExerciseTracking` in `WorkoutScreen.kt`): it is the densest and most important screen; weight/reps fields are blank with no hint.
- [ ] Replace remaining text-glyph icons (`‹`, `+`, `⋮`, `›`) in the non-home toolbar and elsewhere.
- [ ] Split `WorkoutScreen.kt` (~1,400 lines) into one file per screen; move string routes to a sealed `Screen` type.

### Housekeeping
- [ ] Run the instrumented tests on the phone (`connectedDebugAndroidTest`) and fix anything the UI changes broke.
- [ ] Review light mode and 200% font scale on every redone screen.
- [ ] Commit the work in small, per-screen commits.
