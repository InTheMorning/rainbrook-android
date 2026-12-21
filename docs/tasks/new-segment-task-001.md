# Task new-segment-001: The Library Segment New

Owner: musicindex ADR 0155 (R-NEW-1 to R-NEW-10), at musicindex commits `78786a4` and `3d5cdb6`. The binding is
musicindex-lib `1113e47c6a86ba6c2a082ec49cd2c7e6ac9d9577` (api tasks 072 and 073). The orchestrator session sent the
task on 2026-12-20.

Read first:

- `~/build/musicindex/docs/adr/0155-the-phone-library-shows-new-items-from-follows.md`
- `~/build/musicindex-lib/docs/tasks/api-task-073.md` (Decisions, Review Fixes, Open Points)
- `~/build/musicindex-lib/docs/tasks/api-task-072.md` (decision 12: the Live tab change)
- The generated binding `vendor/musicindex-ffi` (it is built at the pin). Read `NewView`, `NewSection`, `NewRow`,
  `NewRowKind`, `LibraryEvent.Played`, `LibraryEvent.MarkHeard`, `LibraryEvent.UndoMarkHeard`,
  `LibraryEvent.Clock(dayStartSecs)`, `LibraryModel.isNewTrack`, `RemovedItem.HEARD`, `TrackRowPlace.NEW`,
  `TrackRowAction.MARK_HEARD`, `FollowKind.RELEASE`, and `LiveTabEvent` and `LiveTabView` (no `artistKeys`, no
  `newReleases`).
- `~/.agents/skills/drunk-user-design/SKILL.md`

The pin in `scripts/build-musicindex-ffi.sh` and `AGENTS.md` is already changed. Do not change it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library segments and tray | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | The segment `New` comes from the binding list. |
| Library root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | The list of the segment New. |
| Library content | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | The events Played, MarkHeard and UndoMarkHeard, the pill, the read at Library open. |
| Library binding clock | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `LibraryBinding.clock` gives `dayStartSecs`. |
| Track row slides | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | The action `MARK_HEARD` and its glyph and color. |
| Track rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | The blue dot on a page row of a new track. |
| Page header menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | The item Follow on a release page. |
| Tab bar | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | The badge on the Library tab. |
| Live root and model | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | The section New from your artists goes away. |
| Play time | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | The play time of the track that plays goes to `LibraryEvent.Played`. |
| Undo pill | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | The pill "Marked as heard". |

## Work

1. The binding break. Make the app compile at the pin. Remove `artistKeys` from each `LiveTabEvent` in
   `live/LiveModel.kt`, and remove the section **New from your artists** from `ui/LiveRoot.kt` and its strings
   (R-NEW-9). Add the branches for each new enum variant.
2. The segment **New** (R-NEW-1). The binding gives the segment list with `NEW` first. The tray label is "New", and
   "New N" when `view.lists.new.count` is more than 0 (for example "New 4"). The list shows each `NewSection` with its
   `headingText` as a section heading, then its rows. Each row shows the cover (`imageUrl`, through the one cover
   loader), `title`, `subtitle` and a blue dot (`#0A84FF`, about 10 dp) at the trailing edge (R-NEW-7 item 1). The
   row semantics use `accessibilityLabel` of the crate (R-NEW-7 item 5), and the dot has no own semantics. A tap
   opens the page of `pageOpen` (R-NEW-4 item 8). Use the code that already opens a page from a `FeedPageEvent.Open`
   or from a feed GUID; do not write a second copy. With count 0, show an empty state: the title "No New Items" and
   the text "New releases and tracks from what you follow show here." The segment has no Select, no Rows and Tiles
   switch, no sort and no Show filter.
3. The rows and their actions (R-NEW-10, review fix 8 of api task 073).
   - A row of kind `TRACK`: call `trackRowActions` with `TrackRowPlace.NEW` and the download state of the track, as
     the Library Tracks rows do. Use `TrackRowSlide` and the ⋯ menu for the result.
   - A row of the kinds `RELEASE`, `PLAYLIST` and `CURATOR`: use `row.menu` (only `MARK_HEARD`) for the ⋯ menu, and
     a slide to the left with only **Mark as Heard**; a full slide does it.
   - **Mark as Heard** has the Material glyph `hearing` and the gray `#636366` (R-NEW-10 item 3). In ⋯, the same
     glyph shows beside the word, in the text color of the menu. It is also a TalkBack custom action of the row.
   - **Mark as Heard** sends `LibraryEvent.MarkHeard(row.id)` and shows the undo pill of `RemovedItem.HEARD` with the
     count 1. The pill text and button word come from the binding ("Marked as heard", "Undo"). The undo sends
     `LibraryEvent.UndoMarkHeard(row.id)`. Use the existing pill path of `LibraryContent` (`PillModel`, the timer,
     `restoreEvents` or its equal); do not add a second pill path.
4. The tab badge (R-NEW-7 item 3). The Library tab shows a badge with `count` when it is more than 0, and no badge
   at 0. The content description of the badge is `badgeLabel` of the crate.
5. The dot on page rows (R-NEW-7 item 2). A track row of a release page or of a playlist page (`ReleaseTrackRow`,
   `PlaylistTrackRow`) shows the same blue dot at its trailing edge while `newTrackGuids` of the view has its GUID,
   and the row semantics add ", New" after the row text. Read the set from the Library view; do not call
   `isNewTrack` in a loop on the main thread.
6. **Follow** on a release page (R-NEW-2 item 3). In the ⋯ menu of a public release page, add the item after
   **Add to Playlist**: **Follow** when the release is not followed, and **Following** with a check glyph when it is.
   A tap sends the follow or the unfollow of `Follow(FollowKind.RELEASE, feedGuid, title)` through the existing
   follow path of `LibraryContent` (the `FollowCircleButton` path). The crate gives no menu item for this yet; mark
   the code with a comment that names musicindex ADR 0155 R-NEW-2 item 3 and says that it goes when `pageActions`
   gives the item.
7. The play time (R-NEW-6, R-NEW-8 item 3). While an on-demand track of the queue plays, give the play time to the
   Library: `LibraryEvent.Played(trackGuid, playedMs, durationMs)`, with the milliseconds of play since the last
   `Played` event of that track. Send it at each pause, at each item change, at the stop of the session and at
   least each 10 seconds while it plays. Count only time in the playing state (the existing `AudioClock` counts only
   playing time; use it or the code that already does this). A station and a live item send nothing. `durationMs`
   is the duration of the media item when it is known, else null.
8. The reads (R-NEW-8 item 4). The app sends `ReadFollowedFeeds` with `refresh = false` at app start and each time
   the Library tab opens. The crate stops a read less than 15 minutes after the last one, so the app does not count
   the time. Keep the present read at a change of the follows.
9. The clock (api task 073 decision 3). `LibraryBinding.clock` gives `dayStartSecs`: the start of the current local
   day in Unix seconds, from `java.time` with the system time zone. Give it a parameter for the tests, as
   `unixSeconds` has.
10. The follows save. `LibraryContent` already sends `AppPaused` at `ON_STOP`, and `LibraryBinding.update` saves each
    `SaveFollows` effect. Do not add a second save path. A future pin makes `AppPaused` give `SaveFollows`.
11. Strings: add each new word to `strings.xml`. The words that the crate gives come from the crate.

## Tests (Robolectric, mechanical)

Add them where the present UI tests of the Library and the pages are (for example `LibraryPodcastsUiTest`,
`PageSelectionUiTest`, `TrackRowSlideTest`, `LiveModelTest`). Use fixed data through the binding events, as those
tests do.

1. The Library shows "New" as the first segment, the rows of a fixed New view, the dot and the tab badge. A tap on a
   track row opens its release page, and that page shows the dot on the track.
2. A slide to the left on a New row shows one button with the label **Mark as Heard**. A tap removes the row and
   shows the pill **Marked as heard** with **Undo**. **Undo** brings the row back.
3. **My Stations** has no section **New from your artists**.
4. A release page ⋯ shows **Follow**, and after a tap it shows **Following**.
5. The play time: a unit test that a pause after some playing time sends `Played` with that time, and that a
   station sends nothing.
6. `LibraryBinding.clock` gives the `dayStartSecs` of a fixed time zone.

If a fixed New view is hard to make through events, load a `follows.json` with `newItems` (api task 072 decision 7)
and a `library.json` that has the release and tracks, through `LibraryEvent.Load`. The case file
`~/build/musicindex-lib/api/cases/new-items-cases.json` has examples of these files.

## Checks

- Compile and run the unit tests: `GRADLE_USER_HOME=$PWD/build/gradle-home MUSICINDEX_LIB=$HOME/build/musicindex-lib
  MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process'
  ./gradlew testDebugUnitTest`.
- `scripts/check.sh` must pass. The main session runs it again.
- `scripts/check.sh` refuses an icon name with a circle (musicindex ADR 0154 R-GLYPH-1).
- Do not commit. Do not change `AGENTS.md`, `scripts/build-musicindex-ffi.sh` or anything in `.claude/`.
- Write prose and comments in ASD-STE100 (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- `/tmp` is a RAM disk. Put build output under `build/`. Stop the Gradle daemon at the end (`./gradlew --stop`).

## Visual criteria (for a person)

1. The New list with the headings, the covers and the dots.
2. The Library tab badge.
3. The slide button: one gray button with the ear glyph.
4. The pill "Marked as heard".
5. The release page ⋯ with **Follow** and **Following**.
6. **My Stations** with no section **New from your artists**.

## Operator And Orchestrator Choices

- Orchestrator choice, 2026-12-20: the item **Follow** of a release page is an app item until `pageActions` gives
  it. Then the app item goes.
- Orchestrator choice, 2026-12-20: the follows save at the stop of the app comes from `AppPaused` of a future pin.
  The app adds no save path.
