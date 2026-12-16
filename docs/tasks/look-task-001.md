# Task look-001: The Grouped Colors, The Tray And The Search Field

Date: 2026-12-16. The owner is [ADR 0012](../adr/0012-the-pages-the-tray-and-the-player-have-the-iphone-look.md)
R-LOOK-1, R-LOOK-3, R-LOOK-4 and R-LOOK-7. [ADR 0013](../adr/0013-the-tabs-the-library-the-player-and-the-back-behavior.md)
R-NAV-13 item 1 also applies.

Status: implemented. The visual checks are open.

Terms:

- A **tray** is the segmented control of musicindex ADR 0051 R-SEG-1, with the look of ADR 0012 R-LOOK-3. It is a
  project term.
- The **grouped colors** are the page, card, text and separator colors of ADR 0012 R-LOOK-1 item 1. It is a project
  term.

## Goal

1. The theme uses the grouped colors for the page, the card, the text and the separator (R-LOOK-1).
2. Each segmented control of **Live**, **Library** and **Search** is one tray composable (R-LOOK-3).
3. The search field on **Search** is a rounded field with no underline (R-LOOK-4).

These items are not in this task:

- The cards of the Settings pages and the titles of the destination roots (R-LOOK-2). Task look-002 does them.
- The player screen and the mini player (R-LOOK-5 and R-LOOK-6). Task look-003 does them.
- A change to `tokens.json` or to its copy in `app/src/test/resources/musicindex-assets/` (R-LOOK-1 item 4).
- The navigation bar and its icons.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Token colors | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SuiteColors.kt | Add the grouped colors and change `scheme`. The token values stay. |
| Token color test | extend | app/src/test/java/org/rainbrook/rainbrook/ui/SuiteColorsTest.kt | Add the tests of the grouped colors and the shape values. |
| Theme root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/Theme.kt | The root `Surface` draws the page color, not the card color (R-LOOK-1 item 2). |
| Live segments | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | Replace `SingleChoiceSegmentedButtonRow` with the tray. |
| Library segments | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | Replace `SingleChoiceSegmentedButtonRow` with the tray. |
| Browse tabs | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BrowseTabs.kt | Replace `PrimaryTabRow` and `PrimaryScrollableTabRow` with the tray. |
| Search scopes and field | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | Replace `PrimaryScrollableTabRow` with the tray, and change the look of the `TextField`. Keep its edit logic. |
| Tray | new | app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt | Searched `app/src/main` (the four screens above each have their own Material control), `~/build/musicindex-lib` (no Compose code), and `~/build/xcode/rainbrook/Rainbrook/SegmentedControl.swift` (the iPhone tray, the example for the look). No Compose tray exists. |
| Shape values | new | app/src/main/java/org/rainbrook/rainbrook/ui/SuiteShapes.kt | Searched `ui/SuiteColors.kt` (colors only), `ui/TintedButton.kt` and `ui/PageHeader.kt` (fixed values in the code). No object holds the `shape` values of `tokens.json`. |

## Steps

### Step 1: The grouped colors

1. In `SuiteColors.kt`, add an object or functions that give the six grouped roles of ADR 0012 R-LOOK-1 item 1 for
   dark and light: page, card, raised fill, text, secondary text and separator. Use the values of the table. Write an
   alpha as the nearest step of 255, as the file does for the token colors.
2. In `scheme`, set these Material roles from the grouped colors:
   - `background`, `surface`, `surfaceContainerLowest`: page.
   - `surfaceContainer`, `surfaceContainerLow`: card.
   - `surfaceContainerHigh`, `surfaceContainerHighest`, `surfaceVariant`: raised fill.
   - `onBackground`, `onSurface`, `inverseSurface`: text.
   - `onSurfaceVariant`: secondary text.
   - `outlineVariant`: separator.
   Keep each other role as it is (R-LOOK-1 item 3).
3. In `Theme.kt`, the root `Surface` uses `MaterialTheme.colorScheme.background` as its color.
4. A screen that sets its own background color from a token, for example `token("background")` or
   `token("surface")`, uses the Material role in its place. Search `app/src/main` for `"background"` and `"surface"`
   in `SuiteColors.value` calls, and list each change in the report.

### Step 2: The shape values

1. Add `SuiteShapes.kt` with the values of `shape.segmented` (`track-space`, `track-radius`, `segment-radius`,
   `label-space`, `minimum-label-space`) and of `shape.radius` (`chip`, `row`, `field`) of `tokens.json`, as dp
   constants.
2. Read the values from `~/build/musicindex-assets/tokens/tokens.json`. The test copy is the same file.

### Step 3: The tray

1. Add `Tray.kt` with one composable, for example
   `Tray(segments: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier)`.
2. The look follows `~/build/xcode/rainbrook/Rainbrook/SegmentedControl.swift`:
   - The track has the padding `track-space`, the fill `fill-soft` and the radius `track-radius`.
   - Each segment has the same width. Its minimum height is 48 dp (R-LOOK-3 item 4).
   - The selected segment has a vertical gradient from `selected-top` to `selected-bottom` and a 1 dp border in
     `selected-edge`. Its radius is `segment-radius`.
   - The selected segment has a 1 dp line in `selected-highlight` at its top. The line is inset by `segment-radius`
     at each side.
   - The label uses the size of `MaterialTheme.typography.bodyMedium` (14 sp). The selected label is semibold in the
     text color. Another label is medium in the secondary text color.
   - The label has `label-space` at each side, and one line.
3. When a label does not fit at `minimum-label-space`, the tray scrolls to the side, and each segment keeps the same
   width (ADR 0012 open point 1). `BrowseTabs.kt` now selects a scroll row from the font scale. Keep that test, or
   measure the labels.
4. Accessibility (R-LOOK-3 item 5): the tray is one group with `Modifier.selectableGroup()`. Each segment uses
   `Modifier.selectable(selected, role = Role.Tab, onClick)`. TalkBack then reads the label, the selected state and
   the position.
5. The tray has no state of its own. The screen model holds the selection, as it does now.

### Step 4: The four screens

1. Replace the Material control in `LiveRoot.kt`, `LibraryRoot.kt`, `BrowseTabs.kt` and `SearchRoot.kt` with the tray.
   Keep the segments, their sequence, the labels and the callbacks.
2. After the change, `app/src/main` has no `SegmentedButton`, `SingleChoiceSegmentedButtonRow`, `TabRow`,
   `PrimaryTabRow`, `PrimaryScrollableTabRow` or `ScrollableTabRow`.

### Step 5: The search field

1. In `SearchRoot.kt`, the `TextField` gets the shape `RoundedCornerShape(field radius)` and the container color
   `button-fill` (`SuiteColors.value("button-fill", dark)`) in each state.
2. Set the indicator colors to `Color.Transparent` in each state, so the field has no underline.
3. The field has a search icon at the start. It has a clear button at the end while it has text. Keep the current
   clear button if it exists. A new clear button uses the TalkBack label of the existing string resource for clear,
   or adds the string **Clear**.
4. Do not change the edit logic of the field: `TextFieldValue`, the selection and the calls to the model stay.

### Step 6: The tests

Each test is a JVM unit test.

1. `SuiteShapesTest` compares each value of Step 2 with `tokens.json` (`/musicindex-assets/tokens.json` in the test
   resources). The failure message names musicindex ADR 0032 R-DOT-2 and ADR 0012 R-LOOK-3 item 3, and tells to copy
   `tokens.json` again and update `ui/SuiteShapes.kt`.
2. A test in `SuiteColorsTest` checks the grouped values against the table of R-LOOK-1 item 1, in dark and in light.
   Write the table values in the test as the expected values.
3. A test in `SuiteColorsTest` checks that `scheme(dark)` gives the page color for `background` and `surface`, and the
   card color for `surfaceContainer`, in dark and in light.
4. Each existing test passes. If a test reads a segment control by its Material type, change it to the tray.

## Checks

1. `MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env
   'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh` passes. Run one
   Gradle build at a time. Run `./gradlew --stop` after the last build.
2. `grep -rnE 'SegmentedButton|TabRow' app/src/main` finds nothing.

## Acceptance Criteria

### Mechanical

1. `SuiteShapesTest` passes (ADR 0012 mechanical criterion 1, for the values of this task).
2. The grouped color test passes (ADR 0012 mechanical criterion 2).
3. The scheme test passes (ADR 0012 mechanical criterion 3).
4. The search of Check 2 finds nothing (ADR 0012 mechanical criterion 6).
5. `scripts/check.sh` passes.

### Visual

A person must examine these items on an emulator, in dark and in light. Report each item as open until a person does
that check.

1. Each page is black in dark and `#F2F2F7` in light.
2. **Live**, **Library**, the Search scopes and the browse tabs show the tray, with the lit selected segment and no
   underline.
3. **Search** shows the rounded search field with the search icon.
4. TalkBack reads each segment with its label, its position and its selected state.

## Rules For The Implementer

- Write prose and comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree and report the changed files, the test results and each
  question.
- Do not make an architecture decision. If a step does not fit the code, stop and report.
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files at the end.

## Implementation Report

The code uses the grouped colors, the shared tray and the rounded search field.
The tray measures each label at the selected weight.
Each segment has the same width when the tray scrolls.
The tray has a TalkBack group and segment positions.
The screen models keep their selections.

Background changes:

- `Theme.kt`: the root `Surface` uses `MaterialTheme.colorScheme.background`.
- `PageHeader.kt`, `PageScaffold`: the page and bar use `MaterialTheme.colorScheme.background`.
- `PageHeader.kt`, `HeaderGlow`: the glow veil uses `MaterialTheme.colorScheme.background`.

`TintedButtonLook.fill` keeps the token background plate of musicindex ADR 0131 R-ACT-14.
That function computes a button fill, not a page background.
The token values and the two copies of `tokens.json` have no changes.

The Material control names do not occur in `app/src/main`.
The broad search `SegmentedButton|TabRow` finds the binding type `LiveTabRow`.
Those results do not name Material controls.

Visual checks remain open:

1. A person must examine the page colors in dark and light themes.
2. A person must examine all four trays and their selected segments.
3. A person must examine the search field and its search icon.
4. A person must examine the segment labels, positions and selected states with TalkBack.

No architecture question is open.

Mechanical checks:

- The specified `scripts/check.sh` command passed with exit status 0.
- All 411 JVM unit tests passed, with no failures, errors or skipped tests.
- `SuiteShapesTest` passed its one test. `SuiteColorsTest` passed its five tests.
- Android lint passed.
- The search for Material control names found no matches.
- `git diff --check` passed.
- The shared STE checker found no errors in this report.
- `./gradlew --stop` stopped the Gradle daemon after the gate.

The gate log is in `build/look-task-001-check.log`.

Operator choice, 2026-12-16 (main session, after the first emulator shots): the shots showed the top bars and the
rows of a plain list in the card color on the page color. The main session revised ADR 0012 R-LOOK-1 item 2 and
criterion 3, so `surface` and `surfaceContainerLowest` give the page color. The Search trays got 8 dp of space
above them, because the tray touched the search field. The main session ran the gate again after these changes.
No commit was made. The `.git` folder has no changes from this task.
