# UI and interaction parity

## Target and current status
Reference: supplied FitNotes 25.1 (64), SHA-256 e5309a1ab6e08a5800e638a28e027459b9e1871d28b517d8add91d2a7c019a3c.
Match screen layout, visual states, navigation, dialogs, gestures, transitions, animations and functionality before a later redesign. Keep Setly's own code and app identity.
Setly now implements an initial reference-oriented daily home, full-screen category/exercise selector and inline tracking screen with swipeable Track/History/Graph tabs. No screen is marked parity-complete. Menus, exact geometry/icons, first-run dialogs, full catalogue, settings and animation timing still require work.

## Observed reference flow
Observed on emulator-5554, phone display 1080 x 2160. Runtime screenshots and UI hierarchy observations are evidence for these particular states, not all configurations.
Theme changed between observations; use separate controlled runs for final light/dark comparisons.

1. Welcome: native dialog with theme radios, unit radios, settings hint and OK. Light radio selected in the initial observation; neither unit selected. Validation and dismissal rules still need controlled testing.
2. Empty home: native action bar with calendar/add/overflow; previous/next day arrows and centered TODAY label; cyan divider; swipeable date pager; empty message; bottom actions to start a workout or copy a previous one.
3. Add exercise opens a separate exercise-list activity, not Setly's existing picker dialog.
4. First use displays exercise-library help followed by routine help.
5. Exercise list: action-bar spinner for All Exercises/routines, create/overflow actions, search row and category list with individual overflow menus.
6. Observed categories: Abs, Back, Biceps, Cardio, Chest, Legs, Shoulders, Triceps.
7. Selecting Chest shows its exercise list. Selecting Flat Barbell Bench Press opens the tracking activity.
8. Tracking: title/drawer affordance plus timer/stats/notes/overflow; TRACK, HISTORY and GRAPH pager tabs; inline weight and reps fields with decrement/increment controls; SAVE and CLEAR buttons; set list below. This is structurally different from the prototype's Add Set modal.

## Local screenshot index
- reference/first-run/screen.png — welcome, ev_0667835d898b4584d9b58aed49d424e62805d9ec6b2a2e68ab1f344f1a96efed.
- reference/home-empty/screen.png — empty home, ev_40e247727afb2328029a6463dc60aa6697d9cfffbd0085d9433ff8a4d60f46fd.
- reference/exercise-help/screen.png — first exercise help, ev_ff99795d5352706c9eb6dbd7c2aa9e31ccb2320c7aa1b4873c53343cee461847.
- reference/routine-help/screen.png — routine help, ev_02290d1e1504f5dd70471f7e458918e9e2d8bb4475c8a777eb7953067d4f38e1.
- reference/categories/screen.png — category list, ev_dc2a416f872e478fbf4c10e3a24e3a5388604e1ca4353aae78d6ce569e9e6417.
- reference/chest-exercises/screen.png — chest exercise list, ev_2140d6965c336566938fa38ab5ff27c482c1e3231ce8f77bedb817a216017241.
- reference/track-empty/screen.png — tracking page before entry.

## Screen acceptance record
For every screen and dialog, record:
- Entry/exit paths and Back behavior.
- Empty, populated, selected, editing, error, loading and disabled states.
- Light/dark theme, density, font scale, system insets, keyboard and orientation.
- Element bounds, typography, colours, dividers, icons and touch targets.
- Tap/long-press/swipe behavior, pressed states, focus and keyboard actions.
- Input limits, defaults, rounding, units and saved state.
- Transition direction, duration, delay, easing, interruption and completion.
- Matching Setly screenshot and scenario results, with remaining differences.

## Outstanding discovery
Capture populated tracking, set selection/edit/context actions, history, graphs, calendar, routines, records, statistics, measurements, goals, calculator, timers, settings and all backup/restore dialogs.
Measure transitions with recordings and/or animation resource inspection. Still frames do not establish timing, easing or animation parity.
No animation has been measured or reproduced yet.

## Chart requirements discovered in resources
Resource evidence ev_f07c84cb60fcb1e5b272195a6de9015da270837292e4a4b1524e053ae11efd25:
- Exercise graphs include estimated 1RM, max weight/reps/distance/time/volume/speed/pace, per-workout totals, personal records, and max weight for selected rep counts.
- Date choices include all, one/three/six months, one year and custom dates.
- Options include points, trend line, Y-axis from zero, favourites and graph sharing with optional details.
- Workout graphs include sets, reps, volume, duration and workout counts over workout/week/month/year groupings where applicable.
These are resource declarations; precise formulas, option applicability, limits and gesture behavior remain to be traced and tested.

## Backup distinction
The reference's information text describes app-data-folder Drive backups, restoration through Settings, roughly one-to-two-hour scheduling after changes subject to connectivity, and five retained backups. This is user-facing resource text, not verified scheduling behavior.
Continuous multi-device synchronization is an additional Setly v1 requirement, not established reference behavior.
