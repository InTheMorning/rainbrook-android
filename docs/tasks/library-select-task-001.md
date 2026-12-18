# Library Select Task 001: The Selection Mode Of The Library

Owner: Rainbrook ADR 0044 items 17 to 24 (the iPhone selection), ADR 0013 R-NAV-13 item 3 and R-NAV-8 item 3, and
ADR 0006 (the icon source).

Source: a message from the orchestrator session on 2026-12-18. **Select** in the Library root did nothing. The
orchestrator calls this a defect, and asks for the iPhone behavior of `Rainbrook/LibraryView.swift`,
`Rainbrook/SelectionBar.swift` and `Rainbrook/LibraryActions.swift` in **Rows** and in **Tiles**.

Status: done on 2026-12-18.

## Files

- New: `app/src/main/java/org/rainbrook/rainbrook/library/LibrarySelection.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt`, the drawables `check_circle_fill1.xml`,
  `radio_button_unchecked_default.xml`, `download_default.xml`, `file_download_off_default.xml` and
  `delete_default.xml`, `app/src/test/java/org/rainbrook/rainbrook/library/LibrarySelectionTest.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/ui/LibrarySelectionUiTest.kt`.
- Change: `LibraryRoot.kt`, `LibraryTiles.kt`, `SearchRow.kt`, `TrackRows.kt`, `LibraryContent.kt`, `strings.xml`,
  `app/build.gradle.kts`, `AGENTS.md`, `LibraryUndoTest.kt`, `EntityRowLayoutTest.kt` and
  `LibraryTileLayoutTest.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Selection state | new | app/src/main/java/org/rainbrook/rainbrook/library/LibrarySelection.kt | Searched `app/src/main/java/` for a selection, `selected` and a check mode, and found none. It does the work of the iPhone `ListSelection`. It is screen state of the app, not client logic, because each app keeps its screens (musicindex ADR 0117 R-CORE-4). |
| Library removal and its undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `remove` takes a list of events and gives one pill with a count. `removeDownloads` and `downloadTracks` take a list of tracks. |
| Count text | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `boostCountText` gives the count of the bar, as `ActionMessageText.count` of the iPhone does. |
| Library rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | The rows get a selection slot. In the selection, the circle replaces the state controls. |
| Library tiles | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryTiles.kt | The tiles get the same selection slot. |
| Selection bar | new | app/src/main/java/org/rainbrook/rainbrook/ui/LibrarySelectionBar.kt | Searched `app/src/main/java/` for a bottom action bar, `BottomAppBar` and a selection bar, and found none. |

Defect correction, found in this task: **Select** showed in **Playlists** when the segment had public rows. The
iPhone **Playlists** has no selection. **Select** does not show in **Playlists**.

Defect correction, found in this task: `LibraryTileLayoutTest` failed in about half of the gate runs when
`EntityRowLayoutTest` ran before it. Two causes:

- The destroy of the activity posts Compose work to the static `AndroidUiDispatcher.Main`. Robolectric deletes the
  posted messages after the test, but the dispatcher keeps its flags. Then no Compose coroutine runs in a subsequent
  test of the same sandbox. Each of the two tests now runs the main looper after the destroy.
- The native runtime of Robolectric initializes its JNI class table without a lock. Two decodes at the same time can
  stop the JVM. The tile test now decodes one image on the test thread before the covers load.

Follow-up, asked by the orchestrator on 2026-12-18: the test helper `closeComposeActivity` in
`app/src/test/java/org/rainbrook/rainbrook/ui/ActivityTeardown.kt` does the destroy and the looper run. Each
Robolectric test that makes a Compose activity ends with it: `AutoBoostHeartSemanticsTest`, `EntityRowLayoutTest`,
`LastBoostSettingsTest`, `LibraryTileLayoutTest`, `ManualBoostSemanticsTest` and `WalletModelRecreateTest`. The gate
passed three times in a row with the helper.

## Design

1. **Select** shows only while the segment has rows (R-NAV-13 item 3). A tap starts the selection. In the selection,
   the button shows **Select all**. When each selectable row is selected, it shows **Clear** (items 17 and 18).
2. Each row and each tile shows a circle. A selected item shows the filled check circle. A tap on the item changes its
   selection. The item has the semantics of a check box with the selected state.
   - An item that cannot be selected shows the circle as not available, and a tap does nothing. A release with no
     tracks and an artist with no feed cannot be selected.
   - In the selection, the state icon and **More** do not show.
   - The item has one TalkBack stop. Its label is the title and the second line of the row. The row text inside the
     item has no TalkBack text of its own.
3. In **Rows**, the circle is at the start of the row. In **Tiles**, the circle is on the top start corner of the
   cover, so that the cover stays a square of the column width. The circle has a disc of the card color behind it. The
   disc shows on each tile, also on a tile with no cover (follow-up of the orchestrator on 2026-12-18).
4. **Add Private Feed…** does not show in the selection.
5. The selection bar is at the bottom of the Library root, above the mini player. It shows **Done** and the count
   text, for example "2 releases". Then it shows the icons **Download**, **Remove Download** and **Remove from
   Library**. Each icon always shows, is not available when it does not apply, and has a 48 dp target. The Library
   bar has no Add icon (items 19 to 21).
   - **Download** applies when a selected track can download.
   - **Remove Download** applies when a selected track has a download.
   - **Remove from Library** applies when the selection is not empty. It has the danger color.
6. A selected artist stands for its Library items: each release and each single track of its feeds (item 23).
7. Each action ends the selection (item 24). A removal shows one undo pill with the first title and the count.
8. The back action ends the selection (R-NAV-8 item 3). A change of segment or of **Show** ends the selection.

The selection state is in the app, not in musicindex-lib. The iPhone keeps `ListSelection` in its app, and this task
does the same. This choice is open for the orchestrator.

## Acceptance Criteria

### Mechanical

1. `LibrarySelectionTest`: `toggle` adds and removes a selectable id and ignores an id that is not selectable.
   `toggleAll` selects each selectable id, then clears. The title changes from **Select all** to **Clear**. `end`
   clears the selection.
2. `LibrarySelectionUiTest`, in **Rows** and in **Tiles**:
   - Each item has a toggleable state and a label with its title. A tap on an item changes its state from off to on.
   - A release with no tracks is not enabled. A tap does not change its state.
   - The bar shows the count text and the icons with their enabled states. The test has no download center, so
     **Download** and **Remove Download** are not available.
   - When each item can be selected, the test fails. This mutation was run on 2026-12-18, and both tests failed.
   - **Remove from Library** removes the selected releases, shows one pill with the count and ends the selection.
3. `LibraryUndoTest`: a selection of two tracks gives the pill "Removed 2 tracks", and one undo puts back the bytes of
   the Library file. A selected artist removes each release and each single track of its feeds.
4. `scripts/check.sh` passes.

### Visual

1. A person examines the shots of the selection in **Rows** and in **Tiles** on an emulator.
2. In **Tiles**, the circle is on the cover and is clear on a light cover and on a dark cover.

## Open

- **Select** in the heading row of a track list on a page (item 17) is not in this task.
- The new icon meanings go to the orchestrator (musicindex ADR 0147 R-ASSETS-3 item 6).
- The unit tests now use `createComposeRule` of `compose-ui-test-junit4`. `app/build.gradle.kts` adds it as a test
  library.
