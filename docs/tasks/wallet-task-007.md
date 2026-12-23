# Task wallet-007: The Player Rows, The Landscape Player And The Heart Semantics Test

Date: 2026-12-13. This task corrects three defects that the orchestrator found in the part 3 shots of
[task wallet-006](wallet-task-006.md) (`c1-fill-5` and `c8-dark-landscape` in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet6-shots/`).

The owners are these items:

- Rainbrook ADR 0048 item 39: the items of the player and the button row (the output route, **Info**, the library
  state icon and **Boost**).
- Rainbrook ADR 0035 §The player screen item 4: a control that the source does not have is hidden, and no other
  control moves into its position.
- Android ADR 0004 R-NAV-6 item 3: the player shows the items of item 39 that the app has.
- Android ADR 0006: the icons are Material Symbols Outlined.

The iPhone app is the example. The files are in `~/build/xcode/rainbrook/`.

Status: the task can start. The lib revision stays `c0f36ff`.

## Defects

1. Player button row (`c1-fill-5`): the heart is in the transport row. The main control is off center (x≈603 of
   1080). "Back 15 seconds" is a text button on two lines. The right side of the row is empty.
2. Landscape (`c8-dark-landscape`): the artwork is cut, and the controls need a scroll.
3. Criterion 5 of task wallet-006 (TalkBack reads "Boost" and the value) has only a person check.

## iPhone reference

- `Rainbrook/PlayerView.swift:62-74`: when `verticalSizeClass == .compact`, an `HStack(spacing: 32)` puts the artwork
  left and the controls right. If not, a `VStack(spacing: 20)` puts the artwork above the controls.
- `Rainbrook/PlayerView.swift:187-240`: the transport row is an `HStack(spacing: 32)` with three buttons in this
  sequence:
  1. Back. The icon is `backward.end.fill` with the label "Previous" for queue tracks, else `gobackward.15` with the
     label "Back 15 seconds". The frame is 44×44. When the source does not have it, the button has opacity 0 and
     keeps its position.
  2. The main control, 80×80, at the center.
  3. Next. The icon is `forward.end.fill` with the label "Next" for queue tracks, else `forward.end` with the label
     "Go live". The frame is 44×44. When the source does not have it, the button has opacity 0 and keeps its
     position.
- `Rainbrook/PlayerView.swift:245-290`: the button row of ADR 0048 item 39, below the transport row. The sequence is
  `AudioRoutePicker`, `PlayerInfoMenu`, `TrackStateControl`, then the **Boost** heart.
- `Rainbrook/PlayerView.swift:281-282`: the heart has `.accessibilityLabel("Boost")` and
  `.accessibilityValue(heart.accessibilityValue ?? "")`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Player screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt | Change the transport row, add the button row and the landscape layout. |
| Auto-boost heart | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt | Split it into the present wrapper and a stateless composable that the test can call. |
| Artwork | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | Its `size` parameter gives the smaller artwork in landscape. |
| Main control icon | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt | `controlIcon` and `controlLabel`. |
| Transport icons | new | app/src/main/res/drawable/skip_previous_fill1.xml | Searched `app/src/main/res/drawable/`. The app had no previous, next or replay icon. The main session added `skip_previous_fill1.xml`, `skip_next_fill1.xml`, `skip_next_default.xml` and `replay_default.xml` from Material Symbols. |
| Compose semantics test | reuse | app/src/test/java/org/rainbrook/rainbrook/ui/EntityRowLayoutTest.kt | Robolectric with `ComponentActivity.setContent`, and a read of `SemanticsOwner`. The project has no `ui-test-junit4`. |

## Files to read

- `~/build/xcode/rainbrook/Rainbrook/PlayerView.swift`: the lines in §iPhone reference.
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`, `AutoBoostHeart.kt`, `TrackArtwork.kt`.
- `app/src/test/java/org/rainbrook/rainbrook/ui/EntityRowLayoutTest.kt`: the test setup to copy.

## Files to change

- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/AutoBoostHeartSemanticsTest.kt` (new)
- This file, §Result only.

## Do not touch

- `vendor/`, the lib, the boost model and the stores.
- The four drawables. Use them as they are.

## What to build

1. The transport row. Use one `Row` with three slots of equal weight:
   - The left slot has an `IconButton` of 48 dp. Queue tracks: `R.drawable.skip_previous_fill1` with the
     content description `R.string.previous`. Else: `R.drawable.replay_default` with `R.string.back_15_seconds`.
   - The center slot has the `FilledIconButton` of the main control, 80 dp, with its icon at 40 dp.
   - The right slot has an `IconButton` of 48 dp. Queue tracks: `R.drawable.skip_next_fill1` with `R.string.next`.
     Else: `R.drawable.skip_next_default` with `R.string.go_live`.
   - The conditions to show the left and right buttons do not change. When a button is hidden, its slot keeps its
     width, so the main control stays at the center of the row.
2. The button row. Put a second `Row` below the transport row, with `Arrangement.SpaceEvenly`. Put
   `AutoBoostHeart(stationSource)` in it. The heart is the only item until the app has the other items of item 39.
3. The landscape layout. Use `BoxWithConstraints` (or the window size) on the content area. When the height is below
   480 dp (the Android compact height class), use a `Row`:
   - The left column has the artwork. Its size is the height of the area minus the padding, at most 240 dp.
   - The right column has the status, the title, the artist, the seek bar, the transport row and the button row,
     with `Arrangement.spacedBy(.., Alignment.CenterVertically)`.
   - No `verticalScroll` in this layout. The close gesture keeps its condition: with no scroll, `scrollState.value`
     stays 0.
   - In portrait, keep the present column with its scroll.
   - Do not write the content twice. Put the controls in one local composable that both layouts call.
4. The heart split. In `AutoBoostHeart.kt`, add a stateless composable, for example
   `AutoBoostHeartView(heart: AutoBoostHeart, walletConnected: Boolean, stationSource: Boolean)`. It draws the heart
   and sets the semantics. `AutoBoostHeart(stationSource)` reads the model and the wallet, keeps the reduce motion
   observer, and calls the new composable. Do not change the drawing or the semantics.
5. The test `AutoBoostHeartSemanticsTest` (Robolectric, `@Config(sdk = [35])`, the setup of
   `EntityRowLayoutTest`). It sets the content to `AutoBoostHeartView` and reads the semantics nodes:
   - A station heart with `accessibilityValue = "Auto-boost 100 sats at 1:00"` (any text) gives one node with the
     content description "Boost" and the state description equal to that value.
   - A heart with `accessibilityValue = null` gives the content description "Boost" and no state description.
   - `stationSource = false` with a value gives the content description "Boost" and no state description.

## Acceptance criteria

### Mechanical

1. `AutoBoostHeartSemanticsTest` passes with the three cases of §What to build item 5.
2. `scripts/check.sh` passes, and the test count increases by at least 3.

### Visual

A person or the main session must examine these items on the emulator. Report each item as open until that
examination is complete.

1. Portrait, light theme, a station: the main control is at the center of the screen width. The back and next
   controls are icons on one line. The heart is in its own row below.
2. Portrait, a queue track: the previous and next icons show at the left and right of the main control.
3. Landscape, dark theme: the artwork is complete at the left. The title and the controls are at the right, with no
   scroll.
4. The heart at full fill shows "100" below it, in the button row.

## Choices

1. Task writer choice: no Rainbrook or Android ADR gives a landscape player layout. The landscape player uses two
   columns, as `PlayerView.swift:62-67` does for a compact height. The orchestrator can change this choice.
2. Task writer choice: Material Symbols has no icon for "back 15 seconds". The app uses `replay` with the
   label "Back 15 seconds". The iPhone uses the SF Symbol `gobackward.15`.
3. Task writer choice: the button row has only **Boost**. The output route, **Info** and the library state icon of
   item 39 stay open (open point 1).

## Open Points

1. The output route, **Info** and the library state icon of ADR 0048 item 39 are not in the Android player. Each one
   needs its own task.

## Checks

- Start the gate with this command, from the repository root:

  ```sh
  MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh > build/gate/wallet7-codex.log 2>&1
  ```

- Stop Gradle with `./gradlew --stop` after each gate. Do not start two builds at the same time.
- Put logs and other temporary files in `build/`, not in `/tmp`. Remove the temporary files that you made at the
  end.
- Do not start an emulator.
- Write prose in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.

## Report

Write §Result: the changed files, the result of each mechanical criterion, and the test count before and after. Do
not commit. Leave each change in the working tree. The main session reads the diff and makes the commit.

## Result

Changed files:

- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/AutoBoostHeartSemanticsTest.kt` (new)
- `docs/tasks/wallet-task-007.md`, §Result only.

The transport row has three equal slots and uses the four existing drawables without changes.
The primary control is 80 dp, with a 40 dp icon. The heart has its own row below the transport row.

The compact layout has two columns and no scroll. Portrait keeps its column and scroll.
The heart wrapper calls a stateless composable. The drawing and semantics stay the same.

Mechanical criteria:

1. Passed: `AutoBoostHeartSemanticsTest` has three passing cases.
2. Passed: `scripts/check.sh` returned exit 0 and "All checks passed".

   Before: 345 tests in the existing reports. After: 348 tests, with 0 failures, 0 errors and 0 skipped tests.
   The count increased by 3. Gradle was stopped after each gate run.

Visual criteria:

1. Open: a person must examine the station controls in portrait with the light theme on the emulator.
2. Open: a person must examine the queue track transport icons on the emulator.
3. Open: a person must examine the landscape artwork and controls with the dark theme on the emulator.
4. Open: a person must examine the full heart with "100" below it on the emulator.

No emulator was started. No commit was made.

### Emulator walk in the main session

On 2026-12-13 the main session examined the APK of commit a0b011f on the emulator, with HeyCitizen Test Radio,
the test wallet and **Auto-boost** on. The shots are in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet7-shots/`.

1. Shown: in portrait and the light theme, the main control is at x=540 of 1080. **Back 15 seconds** is an icon on
   one line. The heart is in its own row.
2. Open: the walk did not play a queue track.
3. Shown: in landscape and the dark theme, the artwork is complete at the left, and the controls show with no scroll.
4. Shown: the full heart shows "100" below it, in the button row.
