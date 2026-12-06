---
name: setly-ui
description: Use before designing, editing or reviewing ANY Setly screen, dialog, menu, icon, string or theme value. Sets the UI/UX rules for a gym workout logger so the app is simple and explains itself.
---

# Setly UI/UX rules

Setly is used by people who are **training**: standing between sets, sweaty hands, one thumb,
bright gym lighting, 60-90 seconds of rest, often tired. Every screen must work in that moment.
**The app should speak for itself**: a first-time user logs a set without reading help,
and nothing needs explaining that the screen could show instead.

UI work changes presentation only. **Never change behaviour, data, DB schema, backup/sync
formats or domain logic** unless the user asks for it explicitly.

## 1. The core test
Before any change, answer these. If an answer is "no", redesign.
1. **One job:** can I say in one short sentence what this screen is for?
2. **One main action:** is the most important action the biggest, most obvious thing?
3. **Zero-help:** would a new gym-goer understand it with no guide, tooltip or documentation?
4. **Thumb test:** can the primary action be done one-handed, mid-workout, in 3 taps or fewer?
5. **Less:** can anything be removed, merged or hidden until needed?

## 2. Principles (in priority order)
1. **Logging a set is the product.** Open app -> pick exercise -> weight, reps -> save. Protect that
   path: fewest taps, fewest fields, nothing in the way. Everything else is secondary.
2. **Show, don't explain.** Prefer a clear label, icon plus label, sensible default or visible
   example over help text. Long instructions mean the design failed. First-run guides stay
   short (max 2 sentences) and dismissible, and are never the only way to learn something.
3. **One screen, one purpose.** Don't mix logging, planning and settings on one screen.
4. **Progressive disclosure.** Show the 80% case; tuck rare actions (calculators, copy/move,
   share, time, comment) behind one clearly named place. Never a flat list of 14 mixed items.
5. **Predictable navigation.** Bottom bar = where you are (Log, History, Progress, More).
   Back always returns to the screen you came from. Top bar = this screen's title + its own
   actions only. Same thing looks and behaves the same everywhere.
6. **Recognition over recall.** Show the last weight/reps, the exercise name, today's date and
   the unit on the screen where they matter. Don't make users remember.
7. **Forgiving.** Confirm only destructive or hard-to-undo actions (delete, replace, restore).
   Prefer undo (snackbar) to "Are you sure?". Never lose typed input on rotation or return.
8. **Immediate feedback.** After saving a set: visible confirmation, the set appears in the list,
   fields ready for the next set. Empty states say what to do next, with a button.

## 3. Gym-specific requirements
- **Touch targets:** at least 48dp, primary actions 56dp. Spacing between tappable items at
  least 8dp so a sweaty thumb doesn't mis-hit. Never put destructive actions next to Save.
- **Numbers are the hero:** weight, reps and volume use large, high-contrast type. Units
  (kg/lb) always visible next to the number, never implied.
- **Fast numeric entry:** numeric keyboard, big +/- steppers using the user's weight increment,
  prefilled from the last set. Selecting a field selects its content.
- **Readable at arm's length and in glare:** body text 16sp minimum, no light-grey-on-white text,
  contrast at least 4.5:1 (7:1 for key numbers). Never rely on colour alone to convey meaning.
- **Dark and light must both work** (the gym and the car park). Use theme colours, not
  hard-coded hex.
- **Keep the screen calm while training:** no animation that delays input, no blocking
  dialogs between sets, no modal for something that can be inline.
- **Rest timer and workout time** are glanceable: big digits, one tap to start/stop.

## 4. Language
- Plain gym words: "Set", "Reps", "Weight", "Workout", "Exercise", "Routine", "Rest".
  No jargon (not "catalogue", "tracking field", "snapshot", "entity").
- Buttons are verbs: "Add exercise", "Save set", "Start rest". Not "OK", "Submit", "Proceed".
- Titles name the place ("Today", "History"), not the mechanism.
- Short: a label is 1-3 words, a hint is one line. Sentence case, no ALL CAPS shouting
  except tiny overline labels.
- Error messages say what happened and what to do ("Enter reps to save this set").
- **All user-visible text lives in `res/values/strings.xml`.** No inline string literals in
  Compose, and no text glyphs (`›`, `‹`, `⋮`, `+`, `→`, `▤`) used as icons.

## 5. Visual system
- **Theme only.** Colours from `MaterialTheme.colorScheme`, text from `MaterialTheme.typography`,
  shapes from `MaterialTheme.shapes`. Theme lives in `ui/theme/` (`Color.kt`, `Theme.kt`,
  `Type.kt`). Don't scatter hex values or `fontSize = 20.sp` overrides in screens.
- **Spacing scale:** 4, 8, 12, 16, 24, 32dp. Screen edge padding is one shared value (currently
  `22.dp` is repeated; move it into a shared constant, don't add new magic numbers).
- **Icons:** real Material icons or vector drawables, always paired with a text label in
  navigation, and given a `contentDescription` when icon-only. One icon = one meaning app-wide.
- **Hierarchy:** one filled primary button per screen; secondary = outlined/tonal; tertiary =
  text button. Don't give every option equal visual weight.
- **Density:** one idea per card/row. Use whitespace over dividers and boxes.
- **Type roles:** screen title, section heading, body, caption. Use at most 3-4 sizes per screen.
- **Motion:** short (150-250ms), purposeful (shows where something went/came from), respects
  the system "remove animations" setting. Existing helpers are in `WorkoutMotion.kt`.

## 6. Accessibility (not optional)
- `contentDescription` on every icon-only control; decorative icons use `null`.
- Large font scale (up to 200%) must not clip or hide primary actions; allow wrapping/scrolling.
- Logical focus/reading order; state (selected, checked, error) exposed via semantics.
- Keep existing `testTag`s and semantics labels: instrumented tests in
  `app/src/androidTest` depend on them. If a visible label changes, update the test.

## 7. How to work on a screen
1. Read the screen and its strings first. Describe, in one line, the user's goal there.
2. List what is on screen; mark each item **primary / secondary / rare**. Hide or move the rare.
3. Make the smallest change that makes the primary action obvious.
4. Reuse existing components (`TodayShortcut`, `TodayActions`, `WorkoutToolbar`, `FirstVisitGuide`,
   `SessionSetTable`) and extend them rather than creating near-duplicates. If a pattern is
   needed in 2+ places, make it a shared composable.
5. Don't grow the 1,500-line `WorkoutScreen.kt`. Put new UI in its own file in
   `feature/<area>/`, keep composables stateless (state hoisted), pass only what they need.
6. Add/adjust strings in `strings.xml`; no hard-coded text.
7. Keep changes small and reviewable: one screen or one pattern per change.

## 8. Verify before saying "done"
- Builds: `./gradlew :app:assembleDebug` (needs `JAVA_HOME=~/dev/jdk`,
  `ANDROID_HOME=~/dev/android-sdk`, and `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true`).
- Existing tests still compile/pass: `./gradlew :core:data:testDebugUnitTest`, and
  `connectedDebugAndroidTest` when a device is attached.
- Install and look at it on the phone: `~/dev/android-sdk/platform-tools/adb install -r
  app/build/outputs/apk/debug/app-debug.apk`. Check light and dark, large font, and the
  empty state as well as the populated state.
- Re-run the section 1 questions against the result. Report honestly what was and wasn't
  checked.

## 9. Anti-patterns (don't)
- Flat menus with many unrelated items; menus whose contents change by screen without a clear reason.
- Text characters as icons; mystery icons without labels.
- Help text standing in for a clear design; long first-run explanations.
- Several equally prominent buttons competing; more than one primary action per screen.
- Hidden gestures as the only way to do something (swipe is a shortcut, never the sole path).
- Dialogs on top of dialogs; full-screen dialogs used as navigation.
- Placeholder-only labels (they vanish while typing); disabled buttons with no reason shown.
- Inventing new colours, sizes or spacing instead of using the theme.
