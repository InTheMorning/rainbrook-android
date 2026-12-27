# Task settings-cards-002: The Fields, The Menus And The Quality Settings Of The Settings Pages

- Status: done on 2026-12-27. The visual criteria stay open for a person.
- Date: 2026-12-27
- Owning decisions: ADR 0012 R-LOOK-2, Rainbrook ADR 0020
  (`../xcode/rainbrook/docs/adr/0020-stream-quality-and-hls-live-offset.md`), musicindex ADR 0165 R-SELECT-7
- Operator choice, 2026-12-27, as the orchestrator session relayed: the Android app looks like the iPhone app
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.

## Goal

The pages below **Settings** show their fields and their choices as the iPhone app shows them. **Playback** gets the
settings **Stream quality** and **HLS buffer**.

## Files to read

- iPhone, read only: `../xcode/rainbrook/Rainbrook/NodeSettingsView.swift`, `BoostsSettingsView.swift`,
  `AutoBoostSettingsView.swift`, `DailyLimitPicker.swift`, `PlaybackSettingsView.swift` and `Core/StreamQuality.swift`
- `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt`, `NodeSettingsScreen.kt`, `BoostSettingsScreens.kt` and
  `SettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/StreamResolver.kt`, `PlaybackService.kt` and `player/QueueSettingsStore.kt`

## Work

### 1. The text fields

- A new composable `CardTextField` in `CardRows.kt`. The row has the label at the start and the value at the end, with
  no outline and no fill. The value is aligned to the end. A tap on each part of the row starts the edit.
- The parameters include the placeholder, the unit after the value, the error, the keyboard options, the actions and
  the test tag. The placeholder and the unit have the secondary text color.
- TalkBack reads one edit field with the label as its name, and its error. The visible label has no second semantics.
- The error is below the label and the value, in the same row, in the error color, with `politeLiveRegion()`.
- From a font scale of 1.8, the label is above the value, and the value is aligned to the start.
- **Message** has more than one line. Its value wraps.
- Use it for the fields of **Node**, **Boosts** and **Auto-boost**. **Saved filter** has no label, thus its field uses
  the full row, with no outline. No `OutlinedTextField` stays in the pages below **Settings**.
- The sheets, the dialogs and the station editor do not change. **Auto-boost settings** of the boost sheet shows the
  content of the page, so it gets the new rows.
- Each commit on focus loss, each IME action and each check of the present fields stays.

### 2. The menus

- A new composable `CardMenuRow` in `CardRows.kt`: the title, an optional help text below it, the current value at the
  end and the glyph `unfold_more_default`. A tap opens a `DropdownMenu`. The current entry has a check mark.
- TalkBack reads the title and the value, with the role `DropdownList`. The menu entries give their selected state.
- **Playback**: **At end of queue** is one row with its help text. The card has no header and no footer.
- **Auto-boost**: **Daily limit** is one row with the present choices. **Custom** shows the field below the row, as now.
  The footer stays. No `RadioButton` stays on these two pages.

### 3. Stream quality and HLS buffer

- `QueueSettingsStore` gets two settings, in the present preferences file:
  - `rainbrook.streamQuality` with `high`, `medium` or `low`. The default is `medium`, also for an unknown value.
  - `rainbrook.hlsBufferSeconds` with 10, 30, 60 or 90. The default is 30, also for an unknown value.
- A new enum `StreamQuality` has the maximum bandwidth: none, 120,000 and 64,000 bits each second. The value replaces
  `StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH` in the call of `newQuality` and in the maximum bitrate for a URL with no
  variants. High gives no maximum.
- The live offset of a new HLS item is the buffer setting. Remove the comment "The app has no HLS buffer setting".
- The player gets a `DefaultLoadControl` with a minimum and a maximum buffer of 90 seconds for streams. The other two
  times keep the Media3 defaults. The present maximum of 50 seconds stops the load before a buffer of 60 or 90 seconds is
  full. The live offset limits the buffer of a live stream, because a server has no audio after its live edge.
- A change applies at the next Play. It does not change the item that plays. A recovery of the same play keeps the
  quality of that play and uses a new buffer value only at the next Play.
- **Playback** shows the two rows below **At end of queue**, in the card of **Chime while connecting**. All four rows are
  in one card, in the sequence of the iPhone page.
- The value of the row **Playback** in the Settings root is the selected quality. It changes at once.
- The texts and the French texts are those of `../xcode/rainbrook/Rainbrook/Localizable.xcstrings`. Use a plural for
  the seconds.

### 4. The error of Node

- The error and the text after a save show below the card with **Save** and **Reset**, at the same position, as a footer.
  The error has the error color. The page moves the text into view when it is out of view. The page does not scroll to
  the top.

### 5. The undo pill, for the main session

- The main session does this item after the ChatGPT run. ChatGPT does not do it.
- The text of `UndoPill` has a maximum of two lines at a usual text size, so a show name is not cut at 360 dp. The iPhone
  pill also uses more than one line. A long text keeps the ellipsis at the end of the second line.
- musicindex ADR 0139 R-NOTICE-2 item 9 gives one line at a usual text size. The orchestrator session asked for the
  second line on 2026-12-27, and it must change item 9.

The Settings root does not change in this task. ADR 0012 R-LOOK-2 item 7 owns its look, and the orchestrator session has
the question for the operator.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Card rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt | The field row and the menu row are new forms of a card row. |
| Settings store | extend | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | It keeps the other settings of **Playback**. |
| Stream selection | extend | app/src/main/java/org/rainbrook/rainbrook/StreamResolver.kt | It has the maximum bandwidth of the usual quality. |
| Stream quality | new | app/src/main/java/org/rainbrook/rainbrook/player/StreamQuality.kt | Searched ~/build/musicindex-lib and app/src/main. The crate takes the maximum as an argument. |

## Acceptance criteria, mechanical

1. A UI test finds each field of **Node**, **Boosts** and **Auto-boost** by its label, edits it and reads its error.
2. A UI test opens the two menus, selects an entry and reads the new value. **Custom** shows its field.
3. A test of the store gives the default for no value and for an unknown value.
4. `StreamResolverTest` gives the variant and the maximum bitrate for High, Medium and Low.
5. A test proves the live offset of an HLS item for each buffer value.
6. A UI test finds the error of **Node** below **Reset**.
7. A search finds no `OutlinedTextField` and no `RadioButton` in `NodeSettingsScreen.kt`, `BoostSettingsScreens.kt` and
   `SettingsScreens.kt`.

## Checks

Run the focused unit tests with the Gradle command below. The main session runs the full gate.

`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache testDebugUnitTest --tests CLASS`

Do not commit. Do not change ADRs or `AGENTS.md`. Keep temporary files of more than 100 MB in `build/`, and delete your
temporary files at the end.

## Acceptance criteria, visual

The main session makes the emulator images. A person judges them.

1. **Node**, **Boosts**, **Auto-boost** and **Playback** agree with the iPhone pages, in light and dark.
2. At a font scale of 2.0, no text or control is cut.
