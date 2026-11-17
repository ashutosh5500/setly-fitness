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

## Verification
- Gradle sync succeeded.
- Debug APK assembled.
- Four unit tests passed (including starter test).
- Two instrumented tests passed on emulator-5554 (including starter test).
- Storage test covers idempotent seeding, date filtering, edits, completion and deleted-set exclusion from history.
- Deployment succeeded. Screen inspection after instrumentation showed an Automotive launcher; phone visual acceptance is pending.

## Known gaps
This is not full FitNotes parity. See V1_PARITY.md for the complete scope.
Current chart supports only daily maxima with metric selection; chart ranges, comparisons, favourites and other aggregates are pending.
Current starter library is intentionally small, not the full reference catalogue.
Current input units are kg, km and seconds; unit preferences and conversion are pending.
Routines, timers, measurements, goals, records, plate calculation, backup/import/export and Google Drive are not yet implemented.
Unsaved set dialogs do not yet survive process recreation.
Google Drive requires app OAuth configuration as well as implementation and conflict/recovery tests.
No AI functionality or dependencies are included.
