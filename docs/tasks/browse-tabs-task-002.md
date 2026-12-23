# Task browse-tabs-002: The Browse Tab Tracks

Date: 2026-12-11. Owner: Rainbrook ADR 0050 (`~/build/xcode/rainbrook/docs/adr/0050-the-browse-tabs-of-search.md`),
mainly items 16 and 17. musicindex ADR 0117 R-CORE-1 item 4 puts the rules of the list in musicindex-lib.
The operator approved the mockup `research_notes/client-apps/screenshots/browse-tabs/1-android.png` in
musicindex-research. Task browse-tabs-001 made the tabs **Releases** and **Artists**.

## Goal

1. Search shows the browse tab **Tracks** after **Artists** when the node states the capability `recent_tracks`.
2. The tab shows `RecentTracksList` of musicindex-lib `65e63df`. It loads more rows until the node has no more rows.
3. The labels of the three tabs are readable at the largest text size. A separate task changes the list rows
   (Rainbrook ADR 0044 item 51).

## Rules For The Delegate

- Read Rainbrook ADR 0050 items 1 to 20 before you start. Look at the mockup.
- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If this design does not work, stop and report.
- Do not add a dependency. Do not change `docs/`, `AGENTS.md`, `vendor/` or a different repository. The gate writes
  `vendor/`.
- The crate owns the rows, the second line, the image, the target and the pages (item 20). Do not calculate one of them
  in Kotlin. Do not divide the subtitle.
- Do goal 1 and goal 2 only. The main session does goal 3 with the emulator.
- Run the gate at the end. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Files To Read

- `search/BrowseTab.kt`, `search/SearchModel.kt`, `search/ListRunner.kt`, `search/RowRoute.kt`.
- `page/ArtistNamePageModel.kt`.
- `ui/BrowseTabs.kt`, `ui/RecentFeedItems.kt`, `ui/SearchRoot.kt`, `ui/SearchRow.kt`, `ui/AppFrame.kt`.
- `search/SearchModelTest.kt`, `search/ListRunnerTest.kt`, `search/NodeOptionsCasesTest.kt`.
- `app/build.gradle.kts` and `scripts/build-musicindex-ffi.sh`.
- `api/src/recent_tracks.rs` and `ffi/tests/kotlin/api/ApiCases.kt` of `~/build/musicindex-lib` at `65e63df`.

The app paths start at `app/src/main/java/org/rainbrook/rainbrook/`. The tests are in `app/src/test/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Request runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It gets `RecentTracksBinding`. |
| Browse tab values | extend | app/src/main/java/org/rainbrook/rainbrook/search/BrowseTab.kt | It gets **Tracks** and the tabs of a node. |
| Search model | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | It owns the runner of each browse list. |
| List end | extend | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | The loading circle and the failure with **Try Again** become one function for the three tabs. |
| Load near the end | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/RecentFeedItems.kt | `NeedAtEnd` asks for more rows. |
| Row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` shows the dot, the second line, the art and the duration. |
| Row target | reuse | app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt | `page()` gives the page of the target. |

## Design

### The binding

- `scripts/build-musicindex-ffi.sh`: set `lib_revision=65e63df`. Add `api/cases/recent-tracks-cases.json` to the case
  files. In `app/build.gradle.kts`, add the property `musicindex.recentTracksCases` and its input file.
- `ListRunner.kt`: add `RecentTracksBinding(list: RecentTracksList)`, as the other bindings.
- `ListRunnerTest.kt`: replay the case file through the runner, as the test does for the recent feeds. Compare each
  field of the view, as `ApiCases.kt` does.
- `NodeOptionsCasesTest.kt`: compare `artist_newest` and `recent_tracks` too.

### The tabs

- `BrowseTab` is `Releases, Artists, Tracks` in that sequence. Two pure functions are in the same file:
  - `browseTabs(options: NodeOptions?)` gives the tabs of the node. Without `recentTracks`, or before the options
    arrive, it gives **Releases** and **Artists**.
  - `shownBrowseTab(selected, tabs)` gives `selected` when it is in `tabs`, else **Releases** (item 17).
- `SearchModel` has `browseTabs: StateFlow<List<BrowseTab>>`. When the options arrive, it sets the tabs and applies
  `shownBrowseTab` to the selected tab. `selectBrowse` also applies `shownBrowseTab`.

### The list

- `SearchModel` owns one `ListRunner` for `RecentTracksList`, as it owns the runner of the recent feeds. The background
  pause, `onCleared` and the saved filter apply to it. An unchanged filter sends no event.
- The list opens when the person selects **Tracks** for the first time. It stays open while the app runs.
- `retryTracks()` sends `Open`. `needTrackRows(shown)` and `releaseTrackRows(need)` have the form of the functions for the
  recent feeds. The next page function gives `LoadMore` only when `canLoadMore` is true, the state is Idle and the list
  has no more than `shown` rows. A failure thus stops the requests.

### The screen

- `BrowseTabs.kt` shows the tabs of `browseTabs`. The label of the third tab is `scope_tracks`.
- **Tracks** is a `LazyColumn` with the filter note, the rows and the list end. A row is `EntityRow` with the title, the
  complete subtitle, the fallback value, the image, the dot `RowDotColor.TRACK to false` and the duration. A tap opens
  `target.page()`. The key of a row is its `id`.
- Put the loading circle and the failure with **Try Again** in one function. The three tabs use it.
- `AppFrame.kt` keeps one `LazyListState` for each `BrowseTab` in a map, as `lists` does for the destinations. The map
  replaces `releasesState` and `artistsState`. A second tap on the **Search** destination scrolls the visible tab to
  its top.
- A new saved filter puts the list of the tab at its top, as `SearchRoot` does for **Releases**.

## Operator choices

These choices of the main session are open for the operator:

- From a font scale of 1.5, each tab has the width of its label. With equal widths, the label **Releases** broke into
  two lines at a font scale of 2.0. Below 1.5, the tabs have equal widths, as in the mockup.

## Acceptance Criteria

Mechanical, with tests:

1. With `recent_tracks`, the model gives **Releases**, **Artists** and **Tracks** in that sequence. Without it, and after
   a failed options request, the model gives **Releases** and **Artists**.
2. `shownBrowseTab` gives **Releases** for **Tracks** when the node has no capability. `selectBrowse(Tracks)` without the
   capability keeps **Releases** and sends no request to `/v1/recent-tracks`.
3. The list sends no request before the person selects **Tracks** for the first time. A second selection sends no
   request.
4. After **Tracks**, a search text and an empty text, the model gives **Tracks**.
5. The list loads its second and third page through `RowNeed` and stops at the last page. A failed page stops the loads,
   and a retry sends only the failed request.
6. A changed saved filter goes to the list. The same filter sends no event.
7. The background pause applies to the list.
8. The case file `recent-tracks-cases.json` passes through the binding and the runner.
9. The gate passes.

Visual, by the main session on the emulator first, and then by the operator:

- **Tracks** agrees with the mockup in Light and Dark.
- **Tracks** scrolls past the first page with no stop.
- After a page opens and closes, after a tab change and after a search, each tab has its scroll position.
- The labels of the three tabs are on one line at the largest text size. The rail and the rows do not cover each other.
- A tap and a drag on the rail go to the correct letter. The person can then scroll up with no jump of the rows.
- **Releases** scrolls past 200 rows with no stop.

## Result Of The Agent Checks

The main session did these checks on the emulator on 2026-12-11. The node states `recent_tracks` from that day, so the
rows are live answers. Two checks used made answers of a test proxy: the node without the capability, and a failure with
status 500.

- **Tracks** shows in Light and Dark, as in the mockup. The line below the selected tab has the width of the text, as in
  task browse-tabs-001.
- **Tracks** loaded 6 pages of 200 rows with no stop. With the saved filter `artist:HeyCitizen`, it showed its last row
  and sent no more requests.
- In each of the three tabs, the same rows showed before and after a page, a tab change and a search.
- Without the capability, Search showed **Releases** and **Artists**. A restart after **Tracks** showed **Releases**.
- A failure showed **Try Again** and sent one request. **Try Again** loaded the rows.
- A tap on the rail went to `M`, `Z` and `#`. A drag went to `S`. A scroll up then showed the earlier rows in sequence.
- **Releases** sent 9 page requests during a long scroll, with no stop.
- At a font scale of 2.0, each tab label is on one line, and the rail and the rows do not cover each other.
- The crash logs are empty.

Open checks:

- Android showed "Rainbrook isn't responding" two times: after a tap on an artist, and during fast flings of **Tracks**.
  It did not occur again in 18 artist pages and 19 fling tests. `not-responding-task-001.md` has the later result.
  - The one saved trace is from the flings. The main thread was in the text layout of a row, with 3.65 s of processor
    time since the app start. Its state was `D` in `folio_wait_bit_common`, which is a wait for a page of memory. The
    trace shows one moment, so it does not prove a disk wait of 5 s.
  - The trace of the artist case does not exist. Each start of the test emulator deletes its data.
  - Ten of the fling tests had an empty file cache (`drop_caches` immediately before 40 flings). The dialog did not
    occur. Four were **Tracks** and two were **Releases** with commit `e7cc7ce`. Four were **Releases** with the build
    of `50bb49d`, which has the same code as `5e18eb6`.
  - In the six tests of `e7cc7ce`, the main thread had 25 to 33 new page reads from the disk. The "some" total of
    `/proc/pressure/io` increased by 19 to 55 ms. The total of `/proc/pressure/memory` increased by 2 microseconds
    or less. The slowest 1 % of the frames took 125 to 200 ms or more.
  - In three of the four tests of `50bb49d`, a fling opened a page, so only one test is complete. It had 26 page
    reads, 19 ms of "some" pressure and 150 ms for the slowest 1 % of the frames. These values agree with
    **Releases** of `e7cc7ce`. Thus the late frames are older than **Tracks**. This proves nothing about the dialog.
  - An empty file cache alone did not cause the fault. A slow disk or a high load of the host computer is possible,
    but no test shows it.
- The spoken words of TalkBack are not checked.
- The check of the visual criteria by the operator is open.
