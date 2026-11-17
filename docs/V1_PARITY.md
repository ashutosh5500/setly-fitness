# Setly v1 parity contract

## Scope
Independent Android workout logger matching the supplied FitNotes 25.1 APK's UI and functional behavior. The requested reference target includes screen structure, layouts, navigation, dialogs, gestures, transitions, animations, settings, defaults and edge cases. No AI in v1. Implement with original Setly code and branding. The current Compose UI is a prototype and does not satisfy visual parity.

Reference: FitNotes.apk, package com.github.jamesgay.fitnotes, version 25.1 (64).
SHA-256: e5309a1ab6e08a5800e638a28e027459b9e1871d28b517d8add91d2a7c019a3c.

## Evidence ledger
- Package/manifest: ev_cbcb2b59dcf2836e1cfeaeca954aab194bf94995c3c67b42dcee66d1c285f5e0.
- Class inventory: ev_8a02a157e6422e3c4e2392303086048289cdfca7592a5e2244684552ffe6d72e.
- Exercise types: ev_867657486b6c6c74972db0708360306697fdd5960f86c1b6773dc5cd5d4402c6.
- Exercise fields: ev_69c05178dae3c22213215b5480336dbfaaabb969da12694510adeff8ab7bd071.
- Training log: ev_e54dc9ae6c7a3134300757d50d6ab949d5e8256b4aa2ada3f19cbda20b96508f.
- Routine target sets: ev_eeecac9cbc0bc3c612fbec204fb96809f6018cff7640a80f2c3dee978515dfdb.

These are static JADX observations, not runtime validation. Class names establish candidates, not full behavior. Exact formulas, defaults, limits, import formats and edge cases remain unresolved.

## Feature inventory and acceptance work
Implemented portions: Room-backed daily logging, date selection, workout copying, custom exercises, ten tracking types, notes, category selection, inline tracking and expanded per-exercise graphs. Eleven unit tests and five device tests pass. These validate Setly behavior, not full reference parity. Routines, supersets, measurements, goals, timers, plate calculator, backup/restore/export, Drive and most settings remain unimplemented. Graphs and records remain partial; see IMPLEMENTATION_STATUS.md. No percentage-complete estimate or full-parity claim is established.

| Area | Evidence observed | Required investigation and acceptance |
| --- | --- | --- |
| Daily logging | MainActivity, TrainingLogActivity, TrainingLog fields | Add/edit/delete/complete sets; date navigation; ordering; persistence; repeat last values; comments; copy/move workouts |
| Exercise library | ExerciseListActivity, ExerciseAddEditActivity, Category events | Built-in and custom exercises/categories; search/filter/order; edit/delete/replace semantics and history preservation |
| Exercise types | ExerciseType enum | Support weight, reps, time, distance individually and all six pair combinations; validate inputs and field-specific units |
| Routines | Routine, RoutineSection, RoutineSectionExerciseSet | Sections, ordered exercises and target sets; apply routine; last values; completion and editing semantics |
| Workout grouping | WorkoutGroup and related events | Group naming, colour, default values, exercise membership and ordering |
| Calendar/history | CalendarActivity and filter models | Workout indicators, date selection, category/exercise filters and historical editing |
| Exercise history | ExerciseOverviewActivity, graph/stats activities | History, totals, graph ranges, graph favourites, comparisons and unit changes |
| Records and analysis | PersonalRecord models, RepMaxGridView, PieGraphView | Exact PR rules, estimated 1RM formulas, rep-max grid, breakdown filters, recalculation and favourites |
| Goals | Goal, GoalType, GoalTypeOption | Supported goals, progress calculation, edit/delete/order behavior |
| Measurements | Measurement activities, BodyWeight, MeasurementGoalType | Custom measurements, units, dated entries, bodyweight, goals and graphs |
| Rest timer | RestTimerService, TrainingLog.timerAutoStart | Start/pause/cancel/adjust, automatic start, background survival, notification/sound/vibration behavior |
| Workout duration | WorkoutTime, duration ticker, timer events | Start/stop/edit and lifecycle restoration |
| Plate calculator | PlateView, Plate, Barbell | Bar weights, available plates, unit conversion, rounding and impossible targets |
| Backup/restore/export | AutomaticBackupWorker, backup service, TrainingLogExportItem | Manual and scheduled backups, destinations/retention, restore validation, CSV schema and round trip; investigate FitNotes migration |
| Settings | SettingsActivity, theme and unit models | Enumerate every setting/default; themes, unit changes, precision, display preferences and persistence |

## Proposed architecture
Single app module initially, with explicit domain, data and feature packages.
- Pure Kotlin domain models and calculations, with repository interfaces.
- Room for relational workout data and transactions; schema exports and tested migrations.
- DataStore for preferences; explicit units at input/output boundaries.
- ViewModels expose immutable StateFlow; Compose screens collect with lifecycle awareness.
- Coroutines keep database, backup and import work off the main thread.
- WorkManager for deferrable automatic backups; lifecycle-appropriate timer implementation after behavior verification.
- Storage Access Framework for user-selected documents; versioned backup format with transactional restore.
- Manual constructor injection initially; introduce a DI framework only when useful.
- No AI libraries, model downloads or AI interfaces in v1.

## Delivery sequence
1. Complete behavior inventory: decoded resources/settings, method traces, database/import formats and runtime scenarios.
2. Implement domain + storage and exercise library; deliver persistent daily logging as the first usable slice.
3. Routines, groups, calendar, comments, copy/move and timers.
4. Records, graphs, analysis, goals, measurements and plate calculator.
5. Settings, backups, restore, export and migration.
6. Run the complete reference scenario suite and close every parity gap before labeling v1 complete.

## Verification gates
Each feature needs reference steps, expected outputs, evidence, Setly implementation links and a passing test or recorded manual check.
Test calculation boundaries and unit conversions with fixtures; database relations, transactions and migrations with integration tests; core logging and restore flows with UI tests.
Exercise process recreation, rotation, background timers, locale/decimal input, empty history, large history and failed imports.
Never claim 100% parity from a feature-name checklist.

## Google Drive and data portability (explicit v1 requirement)
- Manual file export/import and Google Drive backup/restore must support changing devices.
- Continuous device synchronization is in scope, including stable record IDs, deletion tombstones, conflict resolution and visible sync status.
- Current local entities use UUIDs for new records, update timestamps and set tombstones. This is groundwork only; Drive authentication, backup, restore and synchronization are not implemented.
- Before shipping: configure an Android OAuth client for Setly, use least-privilege Drive access, test interrupted uploads and restore, concurrent device edits, deletes, offline work and account changes. Do not silently overwrite conflicting edits.

## Product decisions
- Use local Git now. The user will set up GitHub later; no remote is configured.
- FitNotes is the functional reference. Importing the user's personal history is not an established requirement. Reference backup/restore behavior remains in the parity investigation.
- Updated visual requirement: reproduce the reference UI and interactions before the later visual redesign. Compare screenshots under controlled device/theme/font conditions and measure transitions. Preserve original Setly identity; do not describe similarity or a later redesign as establishing legal clearance.
