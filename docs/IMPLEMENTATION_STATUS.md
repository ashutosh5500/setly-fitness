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

## Verification
- Gradle sync succeeded.
- Debug APK assembled.
- Four unit tests passed (including starter test).
- Four instrumented tests passed on emulator-5554 (including starter test).
- Storage test covers idempotent seeding, date filtering, edits, completion and deleted-set exclusion from history.
- Updated app deployed successfully and its daily screen was inspected on the phone emulator. Exact screenshot parity remains pending.
- UI test covers category/exercise selection, inline save/update, history tab, navigation back to home, and date switching.
- Copy test checks nearest earlier workout, new IDs, incomplete copied sets, source preservation and deleted/future-set exclusion.

## Known gaps
This is not full FitNotes parity. See V1_PARITY.md for the complete scope.
Current chart supports only daily maxima with metric selection; chart ranges, comparisons, favourites and other aggregates are pending.
Current starter library is intentionally small, not the full reference catalogue.
Current input units are kg, km and seconds; unit preferences and conversion are pending.
Routines, timers, measurements, goals, records, plate calculation, backup/import/export and Google Drive are not yet implemented.
Inline editor fields and route use saved state; complete process recreation and unsaved-change behavior still require reference parity checks.
Google Drive requires app OAuth configuration as well as implementation and conflict/recovery tests.
No AI functionality or dependencies are included.
