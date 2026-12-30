# Task artist-name-page-001: The Page Of An Artist Name With No Feed

Date: 2026-12-10. Owner: Rainbrook ADR 0050 item 19 (`~/build/xcode/rainbrook`, commit `38d0f6d`). The orchestrator
session of the suite selected the list and its query. The record of that choice is in musicindex-research,
`research_notes/client-apps/browse-tabs-plan.md`, section "Records And Open Points".

## Goal

1. A tap on an artist name in **Library**, **Artists**, opens a page with the releases of that name. Today, a tap on
   such a row does nothing (`ui/LibraryRoot.kt`, `LibraryArtistRoute.Name`).
2. The page reads `RecentFeedsList` with `artistKey` and `medium = "music"`. The newest release is first (musicindex
   ADR 0053 R-LIST-9).
3. A node without the capability `artist_newest` ignores `artist_key` and gives all releases. On such a node, the page
   sends no request and shows the text "musicindex is not available".

These items are not in this task:

- The browse tabs of **Search**.
- The Live section of the iPhone page. `docs/tasks/artist-live-task-001.md` owns it.
- The cover and the type word in the header.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If this design does not work, stop and report.
- Do not add a dependency. Do not change `docs/`, `AGENTS.md`, `scripts/`, `vendor/` or a different repository.
- Do not write a parser for the capabilities of the node.
- Run the gate at the end. Give its last lines in the report:
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Request runner | reuse | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `ListRunner`, `RecentFeedsBinding` and `RowNeed` do all the work of the list. |
| Open page models | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt | It keeps one model for each open page and pauses it. |
| Saved filter | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SavedFilterStore.kt | `catalogFilter(text, options)` of the binding gives the filter, as in `SearchModel`. |
| Filter note | reuse | app/src/main/java/org/rainbrook/rainbrook/search/FilterNote.kt | `shownNote()` gives the note. |
| Navigation state | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | It gets one page. |
| Release row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRow` shows the recent releases in `ui/SearchRoot.kt` already. |
| Follow button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageScreen.kt | Move the button to one composable that the two screens use. |
| Artist name page model | new | app/src/main/java/org/rainbrook/rainbrook/page/ArtistNamePageModel.kt | Searched `page/` and `search/` of the app. `FeedPageModel` accepts only a feed GUID, and `SearchModel` has one recent list with no artist key. |

## Design

### Navigation

Add `Page.ArtistName(val key: String, val name: String)`. `encode()` writes `artistName`, the key and the name.
`decode()` reads them. The version text stays `nav3`.

### Model

New `page/ArtistNamePageModel.kt`:

- Constructor: the artist key, `ListHttp`, `StateFlow<NodeOptions?>`, the saved filter `StateFlow<String>`,
  `artistNewest: (NodeOptions) -> Boolean`, the clock, the scope, the two dispatchers and `initiallyPaused`. Use the
  order and the names of `FeedPageModel`.
- `views` is the view flow of a `ListRunner` with `RecentFeedsBinding(RecentFeedsList("https://api.musicindex.org"))`.
- `supported: StateFlow<Boolean?>`. Null means that the node options did not arrive.
- After the options arrive, and only if `artistNewest(options)` is true, send `RecentFeedsEvent.Filter` with the saved
  filter, and then `RecentFeedsEvent.Open(RecentFeedsQuery(key, "music", null))`. Set `supported` to true on the events
  dispatcher after these two events, so that the screen does not show the empty text before the list opens.
- If `artistNewest(options)` is false, set `supported` to false. Open no list. A subsequent filter change or `retry()`
  also sends no request.
- A change of the saved filter text sends one `Filter` event. The same text sends no event, because a `Filter` event
  opens the first page again.
- `needRows(shown)` and `releaseRows(need)` use `RowNeed`, as `SearchModel` does. The internal function
  `nextRecentPage(view, shown)` gives `LoadMore` only when `canLoadMore` is true, the state is `ListState.Idle` and
  `rows.size <= shown`. It gives null after a failure.
- `retry()` sends the same `Open` event again. The crate then repeats only the failed request.
- `pause()`, `resume()` and `close()` do the same as in `FeedPageModel`. `close()` also stops the wait for the options
  and the collection of the saved filter.

`PageModels` keeps `FeedPageModel` and `ArtistNamePageModel` in one map through a small interface `OpenPage` with
`pause()`, `resume()` and `close()`. Add `artistName(page: Page.ArtistName): ArtistNamePageModel`. `PageModels` gets the
saved filter flow and the function `artistNewest`. `AppFrame` gives `savedFilter.text` to `PageModels.create`. In
`create`, the function is `{ false }` in this step. The main session replaces it with the field of the binding when the
pin moves.

### Screen

New `ui/ArtistNameScreen.kt`:

- `TopAppBar` with the name and the Back button, and the Follow button with
  `Follow(FollowKind.ARTIST_NAME, page.key, page.name)`, as in `PageScreen`.
- One `LazyColumn` with these items in sequence: the Follow button, the filter note, the heading `scope_releases` with
  the semantics `heading()`, the rows, and the end of the list.
- A tap on a row opens `Page.Release(row.feedGuid, row.title)`.
- The last row asks for more rows with a `DisposableEffect`, as `NeedRows` in `ui/SearchRoot.kt` does. An empty list
  that can load more has an item that asks with `shown = 0`.
- While `supported` is null or the state is `Loading`, show a `CircularProgressIndicator` after the rows.
- For `ListState.Failed`, show its text and a **Try Again** button (`try_again`) after the rows.
- For `supported == false`, show the new string `index_not_available`, "musicindex is not available". Show no button
  and no empty text.
- When the list is `Idle`, has no rows, cannot load more and `supported` is true, show `no_results` with the name.

`ui/LibraryRoot.kt`: a tap on `LibraryArtistRoute.Name` opens `Page.ArtistName(key, name)`. Use a complete `when` with no
`else`.

## Operator choices

These choices of the main session are open for the operator:

- The empty page shows the present text "No results for" and the name. It adds no new word.
- The page has the plain header of the Curator page of today. The full header comes with the content of the Curator and
  artist pages.
- `index_not_available` repeats the crate text `UNAVAILABLE_TEXT`, because the crate gives that text only through a list
  that sent a request. The word has its row in the glossary of musicindex.

## Acceptance Criteria

Mechanical, with tests in `page/ArtistNamePageModelTest.kt`, `page/PageModelsTest.kt` and `navigation/NavStateTest.kt`:

1. `NavState` encodes and decodes `Page.ArtistName` with a comma, a line break and an empty name.
2. The first request of a page has `artist_key` and `medium=music` in `/v1/feeds/recent`.
3. Before the options arrive, the model sends no request, and `supported` is null.
4. With `artistNewest` false, the model sends no request, also after `retry()` and a filter change.
5. The saved filter is in the first request. A new filter text sends one new first request. The same text sends none.
6. `needRows` continues past a page with no new row, and stops after a page that failed. `retry()` then sends only the
   failed request.
7. `PageModels` gives the same model for one open page, pauses it in the background and closes it with its page. After
   the close, an options value or a filter change sends no request.
8. The gate passes.

A page fixture needs `"meta":{"api_version":"v1","node_pubkey":"node"}`, or the crate rejects it. See
`search/SearchModelTest.kt` for the fixtures and the dispatchers.

Visual, by the main session on the emulator and then by the operator:

- The page agrees with the other title pages in Light and Dark.
- For "abi muir", the page shows 7 releases with the newest release first.
- After a release opens and closes, the page keeps its scroll position.

## Result Of The Agent Checks

The main session did these checks on the emulator on 2026-12-10, with the live node:

- The page shows the 7 releases of "abi muir" in Light, in Dark and with a font scale of 1.5.
- With a display density of 640 and a font scale of 1.3, the list scrolls. The same rows show before and after a release
  opens and closes.
- The first walk gave 94 lines in the crash log of the emulator. The text was not saved, so the process and the cause are
  not known. The second walk, four repeated short walks and the scroll walk gave no line in the crash log.

The check of the visual criteria by the operator is open.

## Dependency

The page ships with the musicindex-lib commit that has `NodeOptions.artist_newest` (api task 021). The main session
moves the pin (ADR 0001 R-ANDROID-8) and makes the commit after that.
