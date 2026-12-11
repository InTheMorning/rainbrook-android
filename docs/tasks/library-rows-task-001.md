# Task library-rows-001: One Library State Icon In A Fixed Column

Date: 2026-12-11. Source: the orchestrator session, and [the port plan](../plans/library-rows-port-plan.md) section 2.
Owners: musicindex ADR 0126 R-LIBRARY-1 to R-LIBRARY-5, Rainbrook ADR 0044 items 15, 51 and 52, and ADR 0006 of this
app (the icon source). Task [library-rows-002](library-rows-task-002.md) adds the undo pill. The operator does not get
an APK that has only this task.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| List row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` gets the icon column and the duration column. |
| Library owner | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It gives the GUIDs of the saved items. |
| Page reader | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt | It reads one release page with no screen. |
| Duration text | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PlayTimeText.kt | The column width uses the same text. |
| State icon | new | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryStateIcon.kt | Searched ui/, library/ and musicindex-lib. No icon has the seven states. Rainbrook has it in Swift. |
| Row actions | new | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt | Searched library/, page/ and search/. No class adds an item from a row with no open page. |

## Goal

1. Each release row and each track row of Search, of its browse tabs and of the Library shows the state icon of its
   item. Artist, label, curator and playlist rows show no state icon.
2. The sequence at the end of a row is the state icon and then the duration (Rainbrook ADR 0044 item 51).
3. The icon has one frame of 48 dp in each state, with a tap and with no tap. The symbol is 24 dp, in the center.
4. The duration has one column width in a list, aligned at the right. A row with no duration in that list keeps the
   width. A list with no duration has no column. Rainbrook selects the width from the longest duration of the list, with
   a minimum of `10:00`, and replaces each digit with `0`. Do the same.
5. The count "2 of 3" is at the left of the ring, and the ring stays in the center of its frame.
6. From a font scale of 1.8 (`wrapsRowText`), the duration is below the second line and there is no duration column. The
   icon frame stays at the right edge, in the same position for each row.
7. A tap on the plus adds the item. When the row is in Search, the app reads the release page first. The plus stays until
   the add ends. A second tap during the read does nothing.
8. When the add fails, the failure text shows below that row. It is the text of the page (`ListState.Failed.text`), else
   `R.string.index_not_available`. The next tap on a state icon removes the text.
9. A tap on the check opens a menu with **Remove from Library** (`R.string.library_remove`).

## Design

- `LibraryItemState` is a sealed interface in `library/LibraryItemState.kt`: `NotInLibrary`, `InLibrary`, `Queued`,
  `Downloading(fraction: Float)`, `Partly(count: Int, total: Int)`, `Downloaded` and `Failed`. The app has no downloads,
  so the app code gives only the first two. The drawing and the layout test use each one. Do not add a download action.
- `LibraryStateIcon(state, onClickLabel, onClick: (() -> Unit)?)` draws the symbol:
  - `NotInLibrary` `add_circle_default`, `InLibrary` `check_circle_default`, `Downloaded` `arrow_circle_down_fill1`,
    `Failed` `error_default`. These drawables are in the tree.
  - `Queued` is a dashed circle, and `Downloading` and `Partly` are rings. A `Canvas` draws them in the 24 dp symbol, with
    a stroke of 2 dp and an outer diameter of 20 dp. `Downloading` has a faint full ring, the
    arc of the progress from the top, and a small square in the center. `Partly` is a full ring with no square.
  - Colors: `onSurfaceVariant` for `NotInLibrary`, `SuiteColors.warning(dark)` for `Failed` and `primary` for the others.
  - The TalkBack text is the word of musicindex ADR 0126 R-LIBRARY-3 as a string resource: "Not in Library", "In Library",
    "Queued", "Downloading, 40 percent", "2 of 3 downloaded", "Downloaded" and "Download failed". `library_in` exists.
    The click labels are "Add to Library" (`library_add`) and "More" (`more`).
  - The icon is a separate TalkBack element from the row.
- `LibraryItem` is a sealed interface: `Release(feedGuid)` and `Track(feedGuid, trackGuid)`.
- `LibraryContent` gives `saved: StateFlow<SavedItems>`, with the set of release feed GUIDs and the set of track GUIDs of
  `LibraryView.releases` and `LibraryView.allTracks`. Calculate it on the `events` dispatcher.
  `SavedItems.state(item)` gives `InLibrary` or `NotInLibrary`.
- `PageModels` gets a suspend function that opens a release `FeedPageModel` outside the `models` map. It waits for the
  first view that satisfies a condition, and it always closes the model. The lifecycle observer pauses and resumes it.
- `LibraryRowModel` is a `ViewModel` with the saved items, `add(item)`, `remove(item)` and one
  `failure: StateFlow<RowFailure?>` (the item and its text, or no text for the default text). The read ends in one of
  these conditions: the page can add the item, the page is `Failed`, or the page is `Idle` with a header.
- For `LibraryRowModel`, a release needs `canAddRelease`. A track needs a page row with its item, and a page that is not `Failed`.
  The add goes through `LibraryContent.add`. Extend `LibraryContent.add` to return `false` when `libraryAddItems` throws.
- A `CompositionLocal` in `ui/` gives the `LibraryRowModel` to `EntityRow`. `AppFrame` provides it. `EntityRow` gets a
  parameter `item: LibraryItem? = null`. A second `CompositionLocal` gives the duration column text of the list.
  Each list with durations provides it: the Tracks browse tab, the Search results and the Library lists.
- `SearchListRow`: a row with entity `TRACK` is `Track(feedGuid, entityId)`. A row with entity `FEED` and the target
  `Release` is `Release(feedGuid)`. Examine `SearchRowEntity` in `vendor/musicindex-ffi/kotlin` for the names.
- Do not change the release page (`FeedPageScreen.kt`) or the queue.
- Main session choice: the release rows of the page of an artist name also show the icon, because they use the same
  list function as Search (`recentFeedItems`). musicindex ADR 0126 R-LIBRARY-1 item 1 gives the icon to each release row.

## Acceptance Criteria

Mechanical:

1. A Robolectric test composes the real `EntityRow` content in an activity and reads the window position of the icon
   symbol. The center is the same for each of the seven states, with and without a tap. The durations are 3:05, 12:40 and
   no duration. It does this at the font scales 1.0 and 2.0. The icon touch target is 48 dp. Use no new
   dependency. If that cannot work, stop and report.
2. The column text of 185 s and 760 s is `00:00`, of 185 s only is `00:00`, of 3,700 s has the form of that time, and of
   no duration is null.
3. `SavedItems.state` gives `InLibrary` for a saved release, a track of a saved release and a single track.
4. An add from a row with no open page reads the page, writes the item to the Library and closes the page model. A second
   add during the read sends no second request.
5. A failed page gives a failure for that item and no Library change. A page that cannot add also gives a failure.
6. Each `SearchListRow` entity gives the correct `LibraryItem` or null.
7. The gate passes.

Visual:

1. In a Search list and a Library list with two or more states, the icons are on one vertical line, in light and dark.
2. At the font scale 2.0, the icons are on one vertical line and the row text is complete.
3. A failure text is clear and belongs to its row.

## Limits For The Delegate

Write the code and the tests. Do not change files in `docs/`, `AGENTS.md`, `scripts/` or other repositories. Do not commit.
Each comment is in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`), and only where the
code cannot say it. Keep the code small. Check with this command and correct each error, also a lint warning:
`env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --console=plain testDebugUnitTest lintDebug`

## Result

Date: 2026-12-11. A ChatGPT delegate wrote the code and the tests. The main session corrected them and ran the checks.

- Each mechanical criterion passes. The layout test uses the native graphics mode of Robolectric, because the legacy
  mode does not measure a text width.
- The independent review found three defects, and they are corrected. A release row of Search had no icon, because its
  `feedGuid` is null. An addition that still read its page could put back a removed item. The layout test did not
  measure the text.
- The emulator showed visual criteria 1 and 2 in the **Tracks** tab of Search, in light and dark and at the font scale
  2.0. A Library list shows only one state, because the app has no downloads. Thus visual criterion 1 stays open for the
  Library.
- Visual criterion 3 is open.
