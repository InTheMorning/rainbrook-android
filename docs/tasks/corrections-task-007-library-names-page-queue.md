# Corrections Task 007: The Library Names Of The Field Panel And The Queue Of A Feed Page

Owner:

- musicindex ADR 0118 R-QUERY-7 item 2 and ADR 0112 R-QUERY-19 items 2 and 3
- musicindex ADR 0117 R-CORE-1

Source: a message from the orchestrator session on 2026-12-22. The lib part is `docs/tasks/api-task-085.md` in
`~/build/musicindex-lib` at `f6d58b8`.

Status: complete.

## Files

- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `search/SearchModel.kt`, `search/FieldPanelRows.kt`,
  `ui/SearchRoot.kt`, `library/LibraryContent.kt`, `library/LibraryRowModel.kt`, `page/PageQueue.kt`,
  `page/PageScreenState.kt`, `page/PageModels.kt` and `ui/FeedPageScreen.kt`. Also change `res/values/strings.xml`,
  the file that makes `SearchModel` and the tests of these files.
- Do not change other files.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library names | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `LibraryModel.fieldNames` gives the names. |
| Page queue | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `pageQueue` gives the items and the start. |
| Field panel rows | extend | app/src/main/java/org/rainbrook/rainbrook/search/FieldPanelRows.kt | The panel already shows the names of the node with their source. |
| Playable candidates | reuse | app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt | `playableCandidates` tells which audio the player can play. |

## Design

1. **The Library names.** After `artist:` and `release:`, the panel shows the rows of `LibraryModel.fieldNames` for the
   prefix of `SearchFieldList.names`. The conditions are those of the node names: no field error. `host:` has none.
2. The Library rows come before the node rows. They show with no typing pause, because they need no request. Thus the
   node rows do not move them. They also show when the node does not answer.
3. A Library row shows the source "Library", and TalkBack reads "NAME, Library". A node row keeps "Music Index". A
   Library name and an equal node name stay two rows. The key of each row in the list is different: use the `id` of
   the binding, which starts with `Library:`.
4. The names change when the prefix changes and when the Library view or the saved filter changes. A late result for an
   old prefix does not show. The app does not call the binding on the main thread.
5. `LibraryContent` gives the function, because it owns the model and replaces it with a change of the node.
   `SearchModel` gets it as an input, as it gets `onLibrarySearch`, so that a unit test can replace it.
6. **The queue.** `pageQueue(rows, rowId)` replaces the selection, the sort and the start position in `PageQueue.kt`.
   Delete the code that it replaces. The app class `PageQueue` keeps the cover source and the title. Use an import alias
   or a full name for the record of the binding, which has the same name.
7. **An item that the player refuses.** The player refuses an item with candidates when `playableCandidates` gives none.
   For each queue that plays or goes to **Up Next**, set the `item` of such a row to null before the call. These are:
   - the start from a row, the start from the first track, and the shuffle
   - Play Next and Add to Queue of a page header and of a release row
   - the play list of an artist page

   There is one exception: the selected row keeps its item, so a tap on it shows the failure text of the player. The use
   for a playlist, a download and one explicit track keeps each item.
8. **A page with no playable item.** `queueFromStart` and `shuffledQueue` give null, and the callers do nothing. The page
   state then has `canPlay` false, so the binding decides how the Play button shows.

## Acceptance Criteria

Mechanical, each with a unit test:

1. After `artist:` and after `release:`, the panel shows the Library names with the source "Library", before the node
   names. After `host:` it shows none.
2. A Library name and an equal node name are two rows with different keys.
3. The Library names show before the end of the typing pause and when the node request fails.
4. A change of the prefix removes the old names. A change of the Library view gives new names.
5. A refused item before the selected row is not in the queue, and the start position is that of the selected track.
6. A selected row with a refused item stays in the queue at the start position.
7. A page with no playable item gives null for the start and the shuffle, and `canPlay` is false.
8. The items for a playlist and a download keep a refused item.

There is no visual criterion. The main session looks at the panel in the next emulator check.

## Rules For The Delegate

- Do not commit. Do not push. Leave the change in the working tree.
- Write each comment in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Do not run `scripts/check.sh`. Run the unit tests that you changed with the Gradle command of the main session.
- Put no file of more than 100 MB in `/tmp`. If a point needs a decision, stop and report it.
