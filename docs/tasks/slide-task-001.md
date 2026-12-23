# Task slide-001: The Slide Actions Of A Track Row

Date: 2026-12-20. Source: the orchestrator session. Owner: musicindex ADR 0152
(`~/build/musicindex/docs/adr/0152-the-slide-actions-of-a-track-row-in-the-phone-apps.md`), R-SLIDE-1 to R-SLIDE-6.

## Goal

Each track row shows the slide actions that the lib function `trackRowActions(TrackRowInput)` gives. The ⋯ menu of
the row shows the `menu` list of the same result. The app shows only what the function gives, and runs each action
with its existing code (R-SLIDE-5 item 3).

## Work

### 1. The pin

1. `scripts/build-musicindex-ffi.sh` line 19: set `lib_revision=48e2c66d87ddfa213db74fd41f8fe74847a2c18c`. Add
   `api/cases/download/track-actions-cases.json` to `case_files` (line 69).
2. `AGENTS.md`: change the binding revision in the Wallet item from `bdee525...` to
   `48e2c66d87ddfa213db74fd41f8fe74847a2c18c`.
3. Run `MUSICINDEX_LIB=$HOME/build/musicindex-lib scripts/build-musicindex-ffi.sh`. The binding then has
   `trackRowActions`, `TrackRowInput`, `TrackRowPlace`, `TrackRowAction`, `TrackRowItem` and `TrackRowActions`
   (see `~/build/musicindex-lib/ffi/src/download.rs` from line 121, and `api/src/download/track_actions.rs`).
4. Add a unit test `TrackActionsCasesTest` that runs the case file through the binding, as
   `~/build/musicindex-lib/ffi/tests/kotlin/download/DownloadCases.kt` function `checkTrackActions` does. Give the
   path of the case file with a system property in `app/build.gradle.kts`, as the other case files do (for example
   `libraryPodcastCases`).

### 2. The slide row

1. Make one shared composable in `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt`. It takes a
   `TrackRowActions`, a function that runs a `TrackRowAction`, and the row content.
   - A slide to the right shows the `leading` items. The first item is nearest to the leading edge.
   - A slide to the left shows the `trailing` items. The first item is nearest to the trailing edge.
   - A tap on a shown item runs its action and closes the slide.
   - A full slide runs `leadingFull` or `trailingFull`. When the value is null, a full slide only opens the buttons.
   - An item with `destructive = true` uses the error color of the theme. The other items use the primary color.
   - The label of each item is the `label` of the crate. Do not add a string resource for it.
   - Each item is a TalkBack custom action of the row (`customActions` in the semantics), with the crate label
     (R-SLIDE-4 item 2).
   - With no leading items and no trailing items, the composable shows only the content, with no gesture.
2. Use the Compose foundation `AnchoredDraggableState` or the Material 3 `SwipeToDismissBox`. Select the one that can
   keep the buttons open. Do not copy the gesture code for each row.

### 3. The rows

Make the `TrackRowInput` of each row from its place, its `LibraryItemState` of the binding (the same state that the
row icon of ADR 0126 shows), `selecting` from `LibrarySelection` or the page selection, `playable` and
`privateFeed`. Use the slide on these rows:

| Row | File | Place |
| --- | --- | --- |
| Release page tracks and private release tracks | `ui/PageScreen.kt` (about lines 147 and 214), `ui/FeedPageScreen.kt` (about lines 132 and 147) | `LIST` |
| Public playlist page tracks | `ui/FeedPageScreen.kt` (about line 144) | `LIST` |
| Personal playlist tracks | `ui/PersonalPlaylists.kt` (about line 209) | `PLAYLIST` |
| Search track rows and episode rows, and the Library **Tracks** and **Episodes** rows | `ui/SearchRow.kt` (about line 311) and the Library code that uses it | `LIST` |
| **Up Next** rows | `ui/UpNextSheet.kt` (about line 129) | `UP_NEXT` |

1. An **Up Next** row gets its state from `rememberRowState(LibraryItem.Track(item.feedGuid, item.trackGuid,
   item.group))` in `ui/SearchRow.kt` (about line 108). Use the same function for each other row that has no state
   today. With no `LocalLibraryRows`, the state is `NotInLibrary`.
2. `UpNextSheet.kt`: replace the `SwipeToDismissBox` that removes the row with the new slide. A full slide to the
   left gives `REMOVE_FROM_UP_NEXT`. Keep the drag on the handle and the existing accessibility move actions.
3. The personal playlist keeps its drag on the trailing handle (`ui/ListReorder.kt`). The slide must not start on the
   handle.
4. The ⋯ menu of each row in the table shows the `menu` items of the same result, in that sequence, with the crate
   labels. Change `LibraryTrackMenu` in `ui/FeedPageScreen.kt` to take the `TrackRowActions` and the action
   function. Keep the menu items that the crate does not give and that the row has today only if the crate result has
   no item for them.
5. The actions use the existing code:
   - `PLAY_NEXT` and `ADD_TO_QUEUE`: the existing **Play Next** and **Add to Queue** code with its short pill.
   - `ADD_TO_PLAYLIST`: the existing **Add to Playlist…** sheet.
   - `COPY_RSS_URL`: the existing copy code, if the row has one.
   - `ADD_TO_LIBRARY`, `REMOVE_FROM_LIBRARY`: the existing Library add and removal, with the undo pill.
   - `DOWNLOAD`, `REMOVE_DOWNLOAD`: the existing download code of `DownloadMenuItems`.
   - `REMOVE_FROM_PLAYLIST`: the existing **Remove from Playlist** code with the undo pill.
   - `REMOVE_FROM_UP_NEXT`: `QueueEvent.RemoveUpNext`, with the undo pill that the sheet shows today.
6. A remove asks for no confirmation (R-SLIDE-3 item 3).
7. While **Select** is active, the crate gives no actions, so the row has no slide.

### 4. The tests

Add Robolectric Compose tests in `app/src/test/java/org/rainbrook/rainbrook/ui/TrackRowSlideTest.kt`:

1. A row with `LIST` and `NOT_IN_LIBRARY` has the custom actions **Play Next**, **Add to Queue**, **Add to Library**
   and **Download**.
2. A swipe to the right on that row shows **Play Next** and **Add to Queue**. A full swipe to the right runs
   `PLAY_NEXT`.
3. A swipe to the left shows **Add to Library** and **Download**. A full swipe to the left runs no action.
4. A row with `UP_NEXT`: a full swipe to the left runs `REMOVE_FROM_UP_NEXT`.
5. A row with `selecting = true` has no custom actions.

Use `performTouchInput { swipeRight() }` and `swipeLeft()`. Use the harness in `ui/SemanticsHarness.kt` of the unit
tests if it fits.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Track row actions | reuse | /home/citizen/build/musicindex-lib/api/src/download/track_actions.rs | The crate gives the menu and the slides. |
| Slide row | new | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRowSlide.kt | Searched app/src/main for SwipeToDismiss, anchoredDraggable and swipeable. Only UpNextSheet.kt has a slide, and it removes the row and shows no buttons. The new composable replaces it. |
| Track menu | extend | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | `LibraryTrackMenu` takes the crate menu. |
| Reorder drag | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/ListReorder.kt | The drag stays on the handle. |
| Up Next sheet | extend | app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt | The slide changes to R-SLIDE-3. |

## Acceptance Criteria

Mechanical:

1. `TrackActionsCasesTest` passes with each case of `track-actions-cases.json`.
2. The tests of `TrackRowSlideTest` pass.
3. The existing tests pass. Change an existing test only when it asserts the old Up Next slide or the old menu items.
4. `scripts/check.sh` passes.

Visual:

1. A playlist track row slid to the left shows **Remove from Playlist** in the error color and **Download**.
2. A release track row slid to the right shows **Play Next** and **Add to Queue**.

## Rules For The Delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree. Change only the files of this task.
- Do not add a Kotlin rule that selects an action, a label or a sequence. The crate gives them.
- Find the `LibraryItemState` of each row with `rememberRowState` (section 3 item 1). Stop and report only when a row
  has no feed GUID and no track GUID to make a `LibraryItem`. Do not make an architecture decision.
- Put temporary files in `build/`, not in `/tmp`.
- Run the focused tests with:
  `GRADLE_USER_HOME=$PWD/build/gradle-home env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline testDebugUnitTest --tests 'NAME'`
