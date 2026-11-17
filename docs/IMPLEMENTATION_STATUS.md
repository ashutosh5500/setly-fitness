# Implementation status

## First usable slice
- Room database with exported v1 schema, exercise foreign keys, date/exercise indexes and asynchronous DAO queries.
- Domain models separate from persistence and UI; repository interface with local implementation.
- Date navigation; starter exercise library and custom exercise creation.
- Ten exercise tracking combinations using weight, reps, distance and time.
- Add/edit/delete sets, completion and per-set notes.
- Exercise history with an accessible daily maximum chart for completed sets.
- SavedStateHandle for selected date/exercise and lifecycle-aware Flow collection.
- Stable UUIDs for custom data and set deletion tombstones as foundations for future sync.

## Reference-oriented daily flow
- Replaced the single-screen prototype with daily summary, category/exercise selection and inline tracking.
- Added Track/History/Graph pager tabs with swipe and tap navigation.
- Added selected-set UPDATE/CLEAR, increment/decrement controls, notes and deletion confirmation.
- Added a date picker, previous/next controls and swipe-to-change-date gestures.
- Added transactional previous-workout copying with fresh IDs, incomplete copied sets and deleted-set exclusion.
- Added guarded writes, saved route/editor state and NavigationEvent Back handling.
- Replaced dynamic purple styling with fixed cyan accent and reference-oriented toolbar/rows.
- No database schema or saved workout data was removed.
- This remains partial visual parity: full menus, drawer, reference calendar, catalogue, unit preferences, first-use dialogs and measured animation timing are pending.
- Copy semantics and increment defaults are Setly's current implementation choices pending further reference verification.

## Expanded exercise graphs
- Added applicable maxima for weight, reps, distance, time, volume, speed and pace.
- Added per-exercise totals for volume, weight, reps, distance, time, sets and workout counts.
- Added max-weight-for-reps and record curves; record baselines use history before the selected date range.
- Added all/one/three/six month/year/custom filters and workout/week/month/year grouping for ordinary metrics.
- Added rep-count filtering, zero-axis option, points toggle, least-squares trend lines and tap-to-inspect points.
- Graph calculations run off the main thread and handle empty/invalid ranges.
- Volume = metric weight × reps is confirmed by APK method evidence ev_840599358a7b9b0065cc64b0b4474dd7ff78c53c402c8a8956431b5665fc1ecd.
- Estimated 1RM remains pending: the inspected APK method delegates to another helper whose formula has not yet been traced.
- Completion filtering, date boundaries, grouping, pace, record tie rules and trend behavior are current Setly choices until reference scenario comparisons verify them.

## Verification
- Gradle sync succeeded.
- Debug APK assembled.
- Eleven unit tests passed (including starter test).
- Five instrumented tests passed on emulator-5554 (including starter test).
- Storage test covers idempotent seeding, date filtering, edits, completion and deleted-set exclusion from history.
- Updated app deployed successfully and its daily screen was inspected on the phone emulator. Exact screenshot parity remains pending.
- UI test covers category/exercise selection, inline save/update, history tab, navigation back to home, and date switching.
- Copy test checks nearest earlier workout, new IDs, incomplete copied sets, source preservation and deleted/future-set exclusion.

## Known gaps
This is not full FitNotes parity. See V1_PARITY.md for the complete scope.
Graphs remain partial: estimated 1RM, exercise comparisons, favourites, sharing, whole-workout analysis, exact reference filters/defaults/styles and gesture parity are pending.
Current starter library is intentionally small, not the full reference catalogue.
Current input units are kg, km and seconds; unit preferences and conversion are pending.
Routines, timers, measurements, goals, records, plate calculation, backup/import/export and Google Drive are not yet implemented.
Inline editor fields and route use saved state; complete process recreation and unsaved-change behavior still require reference parity checks.
Google Drive requires app OAuth configuration as well as implementation and conflict/recovery tests.
No AI functionality or dependencies are included.
