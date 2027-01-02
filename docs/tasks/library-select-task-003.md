# Library Select Task 003: Gray And Removed Rows In The Selection

Rule owner: Rainbrook ADR 0044 item 17. A gray track cannot be selected. A row that leaves the list or becomes gray
leaves the selection. The iPhone correction is commit `51b1f1d` of `~/build/xcode/rainbrook`.

Status: done on 2027-01-01. The nine new screen tests fail without the change.

## The Faults

1. Each `selectable` set of tracks includes gray tracks: the Library segment **Tracks**, `FeedPageScreen`,
   `PrivateReleaseScreen`, the saved show page in `PageScreen.kt` and `PersonalPlaylistScreen`.
2. No code removes an id from `LibrarySelection.selected` when its row leaves the list or becomes gray. The selection
   bar of each page counts the id. The Library bar does not count it, but the row is selected again when it returns.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Selection state | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibrarySelection.kt` | Add `keep(ids)`. |
| Page selection controls | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PageSelection.kt` | Add the composable that calls `keep`. |
| Gray rule | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt` | `playBlock` of the binding and `library.showExplicit` give the reason. |

## The Change

- Add `LibrarySelection.keep(ids: Set<String>)`. It keeps only the selected ids that are in `ids`. It does not change
  `isActive`, and it returns the same object when nothing changes.
- Add `@Composable internal fun KeepSelection(selection: MutableState<LibrarySelection>, ids: Set<String>?)` in
  `PageSelection.kt`. A `LaunchedEffect(ids)` calls `keep` when `ids` is not null. Null means that the list is not
  loaded. The effect must also run at the first composition: the person can change the explicit setting or lose a row
  while a different tab shows, and the screen then restores its selection.
- A track id is selectable only when its play block is null. Use `row.playBlock` on `FeedPageScreen` and
  `playBlock(track.isExplicit, showExplicit)` on the other screens.
- Call `KeepSelection` on each of the five screens with these ids:
  - Library root: `selectable`, and null while the shown list of the segment (`releases`, `rows.artists` or
    `rows.tracks`) is empty. `rememberPageSelection` gives a `MutableState`; keep it in a `val` for the call.
  - `FeedPageScreen`: `selectable` and the ids of the rows with `pending` true, because a pending row has no item yet.
    Null while `state.rows` is empty.
  - `PrivateReleaseScreen`: null while `release` is null.
  - Saved show page: null while `show` or `episodes` is null.
  - `PersonalPlaylistScreen`: null while `playlist` is null.
- Cite Rainbrook ADR 0044 item 17 one time in the comment of `KeepSelection`. Write no other long comment.

## Acceptance Criteria

All are mechanical.

1. `LibrarySelectionTest`: `keep` removes an id that is not in the set, and `isActive` stays true.
2. `LibrarySelectionUiTest`: in **Tracks** with one explicit track and the setting off, the gray row is not enabled,
   and **Select all** does not count it.
3. `LibrarySelectionUiTest`: a selected track that the Library removes leaves the count, and it is not selected
   after it returns.
4. `PageSelectionUiTest`: the gray row is not enabled and **Select all** does not count it on the release page, the
   private release page, the saved show page and the personal playlist page.
5. `PageSelectionUiTest`: a selected row that becomes gray leaves the count of the selection bar. Use the release page
   (change `playBlock` of the state) and one page that reads `library.showExplicit`.
6. `PageSelectionUiTest`: a selected track of a private release that leaves the release leaves the count, and the
   selection stays active.

Extend the `library()` helpers of the tests. Do not add a new test class. Each new test must fail without the change.

## Limits For The Delegate

- Change only the files of the table, `LibraryRoot.kt`, `FeedPageScreen.kt`, `PageScreen.kt`, `PersonalPlaylists.kt`
  and the three test files. Do not change the vendor folder or `AGENTS.md`.
- Do not commit. Write comments in Simplified Technical English (`~/.agents/skills/asd-ste100/SKILL.md`).
- Put temporary files in `build/`, not in `/tmp`, and delete them at the end.
- Run only the three test classes. The main session runs the gate. If Gradle cannot start in your sandbox, say so.
