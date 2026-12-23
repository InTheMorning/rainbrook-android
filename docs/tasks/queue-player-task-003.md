# Task queue-player-003: Up Next, Play Next, Add To Queue, The End Action And The Playback Log

Date: 2026-12-11. Source: the orchestrator session, brief
`research_notes/client-apps/queue-and-player-android-brief.md` in `~/build/musicindex-research` at commit `92ee270`,
work items 4 and 5. Do this task after queue-player-002
(`docs/tasks/queue-player-task-002.md` at commit 51d3175).

Owners: Rainbrook ADR 0034 (the queue), ADR 0022 (the playback log) and ADR 0048 items 39 to 48 and 59. musicindex
ADR 0139 R-NOTICE-2 and R-NOTICE-4 (the undo pill and the short pill). [ADR 0004](../adr/archive/0004-design-b-the-tabs-the-library-and-the-back-behavior.md)
R-NAV-6 item 6: the queue is only the **Up Next** sheet of the player. [ADR 0007](../adr/0007-a-removal-shows-the-undo-pill.md)
gives the undo pill of the app.

The example is the iPhone app at `~/build/xcode/rainbrook` (commit `226681e`). Read these files first:
`Rainbrook/QueueView.swift`, `Rainbrook/ReorderRow.swift`, `Rainbrook/MoreSheet.swift`, `Rainbrook/BrowserPages.swift`
(lines 190 to 480 and 690 to 720), `Rainbrook/LibraryView.swift` (lines 100 to 340), `Rainbrook/PlaybackSettingsView.swift`
and `Rainbrook/PlaybackLogView.swift`. Read the binding at `ba3536a` with
`git -C ../musicindex-lib show ba3536a:ffi/src/player.rs` and `...:ffi/src/api.rs`, or the generated Kotlin in
`vendor/musicindex-ffi`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue owner | reuse | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | `PlaybackCenter` in the package `player`, from task 002. |
| Undo state and texts | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It keeps the one `PillModel` of the app. It gets the Up Next removal and the short pill. |
| Undo pill | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt | A short pill has no **Undo** button, because `Pill.undo` has no value. |
| Page reader | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt | `pages.readRelease` gives the tracks of a Library row. |
| Row menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | The menu of the state icon gets **Play Next** and **Add to Queue**. |
| Page rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | The track menu and the header get the two actions. |
| Settings rows | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `SettingsRows` gets **Playback**. Diagnostics gets **Playback log**. |
| Up Next sheet | new | app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt | Searched ui/ and the iPhone app. The app has no queue screen and no reorder list. |

## Goal

1. **Up Next** on the player screen opens the queue sheet: the current item, Up Next, the remaining context and the
   history.
2. Up Next items move and go. **Clear** removes each Up Next item. A removal and **Clear** show the undo pill, and
   **Undo** puts the items back.
3. **Play Next** and **Add to Queue** are on the rows and pages that have them on the iPhone. Each shows the short pill.
4. Settings has **Playback** with **At end of queue**. Settings > Diagnostics has **Playback log**.

## Design

### The Up Next sheet

- The player screen shows an icon button **Up Next** (`queue_music` or `list` of Material Symbols) in its top app bar
  when the queue has a current item (`PlayerView.swift` line 103).
- The button opens a `ModalBottomSheet` that fills the screen height, with the title **Up Next** and the button
  **Done**. Back closes the sheet first. The open state of the sheet is not saved in `NavState`.
- The list has these sections, in this sequence, as `QueueList` in `QueueView.swift` does:
  1. The current item, with no header.
  2. **Up Next**, with **Clear** in the header when the section has items. With no item, the text
     **Play Next and Add to Queue put a track here.**
  3. **Playing from**, and the context title below it when it has a value. The items after `contextPosition`.
  4. **History**, newest first.
- A row shows the cover, the title, the artist and the duration, as the track rows of the page do.
- An Up Next row:
  - A swipe to the start removes the row (`SwipeToDismissBox`). The row sends `RemoveUpNext(listOf(index))`.
  - A drag handle at the start, with the content description **Reorder**, moves the row. A long press on the handle
    starts the drag. The row sends `MoveUpNext(listOf(from), to)` at the end of the drag, with the `to` value of the
    Swift `moveUpNext` (the index before the move, as `onMove` gives it).
  - TalkBack: custom actions **Move up**, **Move down** and **Remove**, as the accessibility adjustment of
    `ReorderRow.swift`.
- **Clear** sends `ClearUpNext`.
- A tap on a row does nothing. The iPhone rows have no tap action.

### The undo pill of Up Next

- `LibraryContent` keeps the one `PillModel`. It gets `removedFromUpNext(items: List<IndexedQueueItem>)` and
  `addedToUpNext(place: UpNextPlace, tracks: Int)`.
  - `removedFromUpNext` sends `PillEvent.Removed` with `Removal(RemovedItem.TRACK, title of the first item, count)`.
    It keeps the removed items in place of the kept Library view. Make the kept value a sealed type with the two
    cases: a Library view and the removed Up Next items.
  - `UndoEnd.PutBack` of Up Next items calls a function that the app frame gives. The function sends
    `QueueEvent.RestoreUpNext(items)` to `PlaybackCenter` on the main thread.
  - `addedToUpNext` sends `PillEvent.AddedToUpNext(place, tracks, now)`. It does not end the undo.
- A `Removed(items)` result of `RemoveUpNext` or `ClearUpNext` calls `removedFromUpNext(items)` when the list has items.
- The undo pill shows on the sheet also, above its bottom edge. Use the same `UndoPill` function.

### Play Next and Add to Queue

The two actions make new queue items with `PlaybackCenter.newItems` and send `PlayNext(items)` or `AddToQueue(items)`.
Then they call `addedToUpNext` with the number of items. With no playable item, the actions are disabled.

- Release and playlist page track rows: the `more_vert` menu gets **Play Next** and **Add to Queue** before the Library
  item. The menu shows on each page row with a playable item, also on a playlist page. Each action sends the item of
  the row.
- Release and playlist page header: a **More** icon button after the other actions, with **Play Next** and
  **Add to Queue**. Each action sends `state.queue()`, the playable tracks in page sequence.
- Library and Search rows of a Library item: the menu of the state icon (state **In Library**) gets **Play Next** and
  **Add to Queue** before **Remove from Library**. `LibraryRowModel` gets `upNext(item: LibraryItem, place: UpNextPlace)`.
  It reads the page with `pages.readRelease`. A track sends the page item with the same feed GUID and track GUID. A
  release sends `queue()` of the page. A read failure shows the row failure text, as `add` does.
- The iPhone has swipe actions and a context menu on the page rows. The app has the menu only. Report this in
  `## Result`.

### Settings > Playback

- `SettingsRows` gets `Page.Playback` before `Page.SavedFilter`. The row **Playback** opens the page in the Settings
  stack.
- The page has the title **Playback** and one group **At end of queue** with three radio rows. The labels come from
  `queueEndActionLabel`. Below the group, the text **What plays after the last track of the queue.** A selection writes
  the action through `QueueSettingsStore` at once.

### Settings > Diagnostics > Playback log

- The Diagnostics page gets the row **Playback log** below the probe line. It opens `Page.PlaybackLog` in the Settings
  stack.
- The page shows `PlaybackLog.text()` lines, oldest first, in a monospace font in a `SelectionContainer`. With no entry,
  the text **No events yet.**
- The top app bar has **Share** (an `ACTION_SEND` intent with the text) and **Clear** (`LogEvent.Clear`). Each is
  disabled when the log is empty.

### Texts

Add each new text to `app/src/main/res/values/strings.xml`. The labels of the end action and the pill texts come from
the binding. Do not write them in `strings.xml`.

## Rules For The Implementer

- Read `~/.agents/skills/asd-ste100/SKILL.md` and `~/.agents/skills/drunk-user-design/SKILL.md` first. Write each
  comment in ASD-STE100.
- Change only the files of this task. Do not commit. A delegate does not commit.
- Write no queue rule in Kotlin. The crate gives each index, each move and each restore.
- Each control has a touch area of 48 dp or more and a TalkBack label.
- If a choice is not in this file or in the iPhone code, and it changes the screen, stop and report it.

## Acceptance Criteria

Mechanical:

1. A unit test of `LibraryContent`: a removal of two Up Next items gives the pill text `Removed 2 tracks`. **Undo**
   calls the restore function with the two items and their indexes. A later `addedToUpNext` keeps the undo.
2. A unit test: `addedToUpNext(NEXT, 1)` gives the pill text `Plays next`, with no undo.
3. A unit test of `NavState`: `SettingsRows.rows` is **Playback**, **Saved filter**, **Diagnostics**.
4. `scripts/check.sh` passes. Run it with
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`.

Visual (the main session does the walk on the emulator):

1. **Play Next** on a page row puts the track first in Up Next. **Add to Queue** puts it last. Each shows the short pill.
2. A swipe on an Up Next row removes it and shows the undo pill. **Undo** puts it back at the same index.
3. **Clear** and **Undo** give the same Up Next.
4. A drag on the handle moves a row.
5. **At end of queue** keeps its value after a restart.
6. The playback log shows the events of a play.

## Result

The player opens the full-height Up Next sheet when the queue has a current item.
The sheet shows the current item, Up Next, the remaining context and history.
The sheet has swipe removal, Clear, a drag handle with an insertion line, and TalkBack actions.
The sheet uses the existing undo pill.
The binding owns each queue move, removal and restore.

LibraryContent keeps a Library view or the removed Up Next items for undo.
The app frame restores Up Next items on the main thread.
The short pill preserves the pending undo through the binding.
Play Next and Add to Queue use new queue item IDs.
Library and Search rows read the release page before they send items.
A failed read shows the row failure text.

The page rows and headers have the two queue actions.
The app has menus on page rows.
The iPhone also has swipe actions and a context menu on those rows.

Settings has Playback before Saved filter and Diagnostics.
Playback writes each end action selection when the listener selects a row.
Diagnostics opens the playback log, with text selection, Share and Clear.
The binding supplies the end action labels, the log text and the pill text.
The queue words cite `musicindex/docs/glossary.md`, the local play queue entry of Rainbrook ADR 0034.

Extended components: PlaybackCenter, LibraryContent, LibraryRowModel, NavState, SettingsRows, AppFrame, PlayerScreen, SettingsScreens, SearchRow and FeedPageScreen.
The new screen component is UpNextSheet.
UndoPill, QueueSettingsStore, PageModels and the binding are reused.
The existing documentation folders did not change.
No document moved, no folder was created, and no root document changed.

Changed files:

- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt`
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryRowModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt`
- `app/src/main/res/drawable/drag_handle_default.xml`
- `app/src/main/res/drawable/queue_music_default.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryRowModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/library/LibraryUndoTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`
- `docs/tasks/queue-player-task-003.md`

Checks:

- The required gate exited 0. All 189 unit tests passed, with no failures, errors or skipped tests.
- The tests check the removal text, restored items and indexes, and undo after a short pill.
- The tests check the short pill text, its timer and its missing Undo button.
- Row tests check the two queue actions for releases and tracks, their sequence, and read failures.
- Navigation tests check the Settings row sequence, saved pages and Back through Diagnostics.
- The base component guard, documentation link check and whitespace check passed.
- The STE checker reported dictionary findings for technical terms. Confirmed paragraph and vocabulary errors were corrected.
- The first gate failed because a test expected the removal pill during the short pill.
  The corrected test waits for the short pill timer to stop before it uses Undo.

The first failure was:

```text
LibraryUndoTest > upNextRemovalKeepsIndexesAndUndoThroughAnAddition FAILED
java.lang.AssertionError: expected:<Pill(number=1, text=Removed 2 tracks, undo=1, endsAtMs=10000)> but was:<Pill(number=2, text=Plays next, undo=null, endsAtMs=3000)>
```

Command: `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`.
Last gate log: `/tmp/queue-player-003-check-2.log`.
The output ended with:

```text
BUILD SUCCESSFUL in 1m 10s
57 actionable tasks: 16 executed, 41 up-to-date
Configuration cache entry reused.
==> All checks passed
```

The session installed the APK on the emulator and inspected the Up Next sections with a stored queue fixture.
Screenshots: `/tmp/queue-player-003-up-next.png` and `/tmp/queue-player-003-player.png`.
The emulator exited with code 139 in two attempts.
The second emulator run used less memory and disabled Vulkan.
Emulator logs: `/tmp/queue-player-003-emulator.log` and `/tmp/queue-player-003-emulator-2.log`.

All six visual checks remain open.
The session could not complete the interaction checks before the emulator exited.
No commit was made.
The session did not change the `.git` folder.
