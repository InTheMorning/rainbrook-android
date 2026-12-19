# Page Reverse Task 002: The Reverse Order Of The Crate

- Owner: musicindex ADR 0054 R-LIST-13 item 7 and R-LIST-14, Rainbrook ADR 0048 item 35, musicindex ADR 0117 R-CORE-1
  item 4.
- Request: the orchestrator, 2026-12-18. musicindex-lib 1d6df54 moves the 8-track limit, the order and the name into
  the crate.
- Pin: musicindex-lib `3307be602dbfe58ae6c372bbf34fbc69e1df28d7`, which includes 1d6df54.

## Files

- Change: `page/PageHeaderText.kt`, `page/PageScreenState.kt`, `ui/PageHeader.kt`, `ui/FeedPageScreen.kt`,
  `ui/PageScreen.kt`, `ui/PersonalPlaylists.kt`, `ui/ArtistNameScreen.kt`, `strings.xml`, `PageHeaderTextTest.kt`,
  `PageSelectionUiTest.kt`, `PageQueueTest.kt`, `PageScreenStateTest.kt`, `ListRunnerTest.kt`, `AGENTS.md` and
  `docs/tasks/page-reverse-task-001.md`.

All paths of `app/src/main/java/` start with `org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page actions of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `pageActions` takes the track count and gives `REVERSE_ORDER` only to a page with Reverse. |
| Reverse toggle of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `pageReverseItem` gives the word, the accessible name and the pressed state. |
| Track order of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `pageTrackOrder` gives the index of each row in the shown order. |
| Page menu items | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` takes the `PageReverseItem` of the crate. |

## Design

1. `TrackOrder` and the four strings of the reverse names are removed. `rowOrder` in `PageHeaderText.kt` converts
   the `pageTrackOrder` result to row indexes.
2. `PageMenu.shown` keeps each item that the app has. The crate removes Reverse below 8 tracks and from a personal
   playlist.
3. The feed page gives its header kind and its row count to `pageReverseItem` and `rowOrder`. The private release
   page uses the kind release and its track count.

## Acceptance Criteria

Mechanical:

1. `PageHeaderTextTest.theMenuKeepsTheReverseOfTheCrate`: the menu keeps Reverse at 8 tracks and has no Reverse at 7
   tracks or on a personal playlist. `rowOrder` gives all rows in the opposite order.
2. `PageSelectionUiTest.reverseOrderReversesTheRowsAndShowsItsState` passes with the names of the crate.
3. `scripts/check.sh` passes.

Visual: none. The menu and the rows do not change.

## Note

The pin also includes musicindex-lib 3307be6. `ListRunnerTest` gives the group of each open event in
`feed-page-cases.json` to `FeedPageEvent.Open`. The app opens each page in the group music until
`docs/tasks/podcast-search-task-002.md`.
