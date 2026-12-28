# Live Task 005: The Look Of My Stations

- Status: part 1 done on 2026-12-28. The visual criteria are open for a person. Part 2 is `docs/tasks/live-task-006.md`.
- Date: 2026-12-28
- Owner: musicindex ADR 0140 R-STATION-5 and R-STATION-1 items 4 and 6 (musicindex `d134cf1`)
- Mockup: `../musicindex-research/research_notes/ui-design/mockups/my-stations/iphone-a.png`, the first two frames.
  Where the frame and the rule are different, the rule applies.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.
- Limits: do not commit. Do not start an emulator. Put no file of more than 100 MB in `/tmp`, and delete your temporary
  files. Do not change ADRs or `AGENTS.md`. The main session does that.

## Goal

A row of **My Stations** shows a cover, the name, one state line and ⋯. The plus is in the header of **Stations**. The
row of **Podcasts** loses the empty band below the show name.

This is part 1. The texts "Next:" and "Stream" come from musicindex-lib in part 2. The bell of the show page also waits
for a value of musicindex-lib. Do not write these texts and do not add that bell.

## Files to read

- `app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt`, `LivePodcastRow.kt`, `StationEditorScreen.kt`, `CardRows.kt`,
  `AppFrame.kt`, `TrackArtwork.kt`, `TrackRows.kt`, `Tray.kt`, `AccentIconButton.kt`
- `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt`

## Files to change

- The files above, except `TrackArtwork.kt`, `TrackRows.kt`, `Tray.kt` and `AccentIconButton.kt`
- `res/values/strings.xml` and `res/values-fr/strings.xml`
- Tests in `app/src/test/java/org/rainbrook/rainbrook/`: `PlaybackStateTest`, `ui/PodcastsFirstViewUiTest`, `ui/LivePushUiTest`,
  `ui/ReportContentTest`, `ui/ListButtonColorTest`, `ui/TalkBackSemanticsTest`, `ui/LivePodcastRowTest`
- New: `app/src/test/java/org/rainbrook/rainbrook/ui/StationRowTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Section header | extend | app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt | `CardHeader` gets an optional action at its end. |
| Station row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | `StationListRow` and `StationMenu` keep their names. |
| Cover | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackArtwork.kt | It has a placeholder argument. |
| Playing mark | reuse | app/src/main/res/drawable/equalizer_default.xml | A track row uses the same glyph. |
| Station that plays | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | `playingStationId` gives the id. |
| Segmented control | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt | `fitLabels` gives each segment the width of its label. |
| Undo pill of a deletion | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `removedStation` shows it. |

## Rules

1. The section header **Stations** has a plus at its end: `add_default` in the accent color, the spoken name
   `add_station`, and a target of 48 by 48 dp. It opens the empty editor. The glyph aligns with ⋯ of the rows. The header
   text keeps its position and its distance from the tray, so the gap test of `PodcastsFirstViewUiTest` stays correct.
2. `AddStationRow`, the help line (`stations_help`), the station address, **From a feed** (`station_from_feed`), the check
   mark, the play glyph, the bell and the failure text go away from the station list. Delete each string with no use in
   the two languages. The last station row, and the row of the empty list, has the round corners at the bottom.
3. Each row has a cover of 44 dp and the separator `COVER_SEPARATOR`. A station from a feed with no image shows
   `MarkPlaceholder` in the feed color, as a live row does. A typed station shows `sensors_default` in
   `onSurfaceVariant`, in the center of a square with the fill `surfaceContainerHighest`.
4. ⋯ is the only control of the row, in `onSurfaceVariant`, with the spoken name `more_named` and a target of 48 dp. The
   name wraps and is not cut. At each text size, the cover, the text and ⋯ stay in one line of the row.
5. The second line, in the style `bodyMedium` and the color `onSurfaceVariant`, shows the first state that applies:
   **Playing**, then **Live now** with its dot (`LiveNowLabel`, for `showsLiveDot`), then **Off air** for
   `StationState.OffAir`. With no such state, the row has no second line and keeps a height of 56 dp or more.
6. **Playing** is a new string `station_playing`: "Playing", French "En lecture". It shows for the station that gives sound
   now. Extend the frame: `AppFrame` gets a value that is true only for `PlaybackState.Playing`, and `LiveRoot` gets the id
   from `playingStationId` with that value. The present callers of `playingStationId` keep their result. A pause, a wait
   for the connection, a failure, a live item and a queue item give no playing station. The selected station of the crate
   is not the source of this state.
7. The playing station has its name in the accent color, with `equalizer_default` (14 dp, accent color, no spoken name)
   before it. A station with `OffAir` that does not play has its name in `onSurfaceVariant`.
8. A tap on the row plays the station, as now, and only with `canPlay`. The row is a button with the name and the state.
   It is no longer a radio button.
9. ⋯ of a station from a feed opens a menu with **Go to Show**, **Delete Station** and the report, in this sequence.
   **Go to Show** is a new string `go_to_show`, French "Aller à l’émission". It opens `Page.Podcast(feedGuid, null, name)`
   for the group podcast and `Page.Release(feedGuid, name)` for the group music. **Delete Station** has the color `danger` of
   `SuiteColors`.
10. ⋯ of a typed station opens its editor directly, with no menu. The editor of a stored station has **Delete Station** below
    the fields, in the color `danger`, with a target of 48 dp. It deletes the station, closes the editor and shows the undo
    pill. The editor of a new station does not have it. A second tap does nothing while the deletion runs. An error of
    the deletion shows as the error of **Save** does.
11. The tray of **Live** uses `fitLabels = true`, as each other tray with text that can be too wide.
12. In `LivePodcastRow`, the visible space of the show link is the height of its text plus 4 dp above and 4 dp below. Its
    target keeps a minimum of 48 by 48 dp. The target goes equally over the space above and below. The controls of the
    third line are in front of it, so each keeps its full target of 48 dp. This rule replaces `LINK_OVERLAP` at each
    text size. The text of the link does not cover other text or a control, also when the name wraps.

## Mechanical criteria

1. `PlaybackStateTest`: only `Playing` gives the playing station of rule 6.
2. `StationRowTest`: for each of **Playing**, **Live now**, **Off air** and no state, the row has the correct second line.
   A playing station that is also live has only **Playing**. No row shows the address of a stream or a failure text.
3. `StationRowTest`: the row with a push center has two click targets only, the row and ⋯, and no switch.
4. `StationRowTest`: ⋯ of a typed station calls the edit action and opens no menu. ⋯ of a feed station gives the three
   entries in sequence. **Go to Show** gives the correct page for each group.
5. `StationRowTest`: at a width of 328 dp and font scales of 1.0 and 2.0, ⋯ is in the row and has 48 dp or more.
6. A test of the editor: **Delete Station** sends the deletion one time, calls the pill callback and closes the editor.
   A new station has no **Delete Station**.
7. `PodcastsFirstViewUiTest`: the header plus opens the editor. No row **Add Station** and no help line shows.
8. `LivePodcastRowTest`: at font scales of 1.0 and 2.0 the show link has a target of 48 dp or more, each control gets a
   tap at its full target, and the gap between the title and the third line is not more than the text height of the link plus
   16 dp at a font scale of 1.0.
9. These commands pass, with the environment
   `GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`:
   `./gradlew :app:testDebugUnitTest --tests '*StationRowTest' --tests '*PodcastsFirstViewUiTest' --tests '*LivePushUiTest'`
   and the same command for the other changed tests and `LanguageTest`. Use the in-process Kotlin compiler:
   `-Pkotlin.compiler.execution.strategy=in-process`. The main session runs the full gate.

## Visual criteria

A person judges these items in dark, in light and at a font scale of 2.0:

1. **My Stations** agrees with the first frame, apart from the rules above.
2. The open menu agrees with the second frame.
3. A row of **Podcasts** has no empty band below the show name.
