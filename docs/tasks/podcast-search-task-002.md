# Podcast Search Task 002: The Podcast Page And The Scope Row

- Owner: musicindex ADR 0149 R-PODSEARCH-1 items 5, 7 and 8, ADR 0051 R-SEG-1 and R-SELECT-1.
- Request: the orchestrator, 2026-12-18. musicindex-lib 3307be6 gives `FeedPageEvent.Open` with a medium group and
  `rowTargetPageOpen`. musicindex-lib b32b414 gives "1 episode" and "N episodes" in the footer of these pages.
- Operator choice of 2026-12-18: on a phone, the six scopes are one row that scrolls sideways. Each segment has the
  width of its own label and count, and the row moves the selected segment into view (R-PODSEARCH-1 item 7).
- R-PODSEARCH-1 item 8 (orchestrator, 2026-12-18): an edge with a segment out of view shows a fade of 32 dp from the
  tray fill to transparent. A row that fits the width shows no fade.
- Pin: musicindex-lib `b32b41419cecf19cebe762eae945c4df4c1d6304`.

## Files

- Change: `navigation/NavState.kt`, `search/RowRoute.kt`, `search/SearchModel.kt`, `page/FeedPageModel.kt`,
  `page/PageModels.kt`, `ui/AppFrame.kt`, `ui/Tray.kt`, `ui/SearchRoot.kt`, `AGENTS.md`,
  `docs/tasks/podcast-search-task-001.md`, `SearchModelTest.kt`, `SearchPodcastUiTest.kt`, `PageModelsTest.kt`,
  `RowRouteTest.kt` and `NavStateTest.kt`.

All paths of `app/src/main/java/` start with `org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Page open of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `rowTargetPageOpen` gives the kind, the track and the group of a show row and an episode row. |
| Feed page model | extend | app/src/main/java/org/rainbrook/rainbrook/page/FeedPageModel.kt | The model takes a full `FeedPageEvent.Open`. The old constructor stays for the music pages. |
| Feed page screen | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | A show page and an episode page use the release page screen. |
| Page route | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `Page.Podcast` keeps the feed, the track and the title, and the saved stack keeps it. |
| Tray | extend | app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt | `fitLabels` gives each segment its own width when the row does not fit, scrolls to the selected segment and shows the edge fade. |

## Design

1. `SearchModel` has no podcast option. The node options give `true`, and a 404 answer removes the scope.
2. A show row gives `Page.Podcast(feedGuid, null, title)`. An episode row gives `Page.Podcast(feedGuid, trackGuid,
   title)`. `PageModels` makes the row target again and gets the open event from `rowTargetPageOpen`, so the crate
   selects the kind, the track and the group.
3. The podcast page uses `FeedPageScreen` with the feed GUID of the show. The crate gives the items in ⋯, and the
   page shows **Download** and the **Auto-boost** override as a release page does. **Download** of a show page
   downloads the show, and **Download** of an episode page downloads its rows (`pageDownloadItems`).
   Operator choice, 2026-12-19: a podcast episode can download as a track does.
4. `Tray` with `fitLabels`: when the labels fit the row, the segments keep equal widths. When they do not fit, each
   segment has the width of its label with the label space on each side. A change of the selection scrolls the row
   until the selected segment is fully in view. The Live, Library and Browse trays do not change.
5. The edge fade is a box of 32 dp above the row, with the test tag `tray-fade-start` or `tray-fade-end`. It shows
   only while the scroll position is not at that edge. The `fill-soft` token is transparent in part, so the fade
   color is `fill-soft` over the page background. With the token alone, the segment text shows through the fade.

## Acceptance Criteria

Mechanical:

1. `SearchModelTest.podcastsGiveAShowAndAnEpisodeAfterTheMusicScopes`: the show row and the episode row give their
   `Page.Podcast`.
2. `SearchPodcastUiTest.allHasThePodcastSectionAndTheTabShowsAShowAndAnEpisode`: a tap on the show row and on the
   episode row opens the two pages.
3. `PageModelsTest.podcastPagesReadThePodcastGroup`: a show page and an episode page send each request to
   `/podcast/v1/feeds/s`. The episode page shows "Episode one", and the two footers show "1 episode, 10 min".
4. `SearchPodcastUiTest.theScopeRowMovesPodcastsIntoView`: at a width of 320 dp, Podcasts is outside the view at the
   start, and All is in view. After the selection, the Podcasts segment is fully in view, and its label has one line
   with no overflow. With the scroll removed from `Tray`, this test fails.
5. `RowRouteTest` and `NavStateTest` include `Page.Podcast`.
6. `SearchPodcastUiTest.theScopeRowMovesPodcastsIntoView`: at the row start, `tray-fade-end` exists and
   `tray-fade-start` does not exist. After the selection of Podcasts, `tray-fade-end` does not exist.
   `SearchPodcastUiTest.aRowThatFitsShowsNoFade`: at 900 dp, neither fade exists. With the end fade shown at all
   times, the two tests fail.
7. `scripts/check.sh` passes.

Visual (a person examines the screenshots in
`~/build/musicindex-research/check-apks/podcast-search-001/`):

1. In Light and Dark, the scope row at its start and at its end has the look of ADR 0051 R-SEG-1 and R-SELECT-1.
2. A show page shows the show title and its episodes. An episode page shows the footer with the episode count.
3. In Light and Dark, the row start (the files with `-fade`) shows a fade at the end edge, from the tray fill to
   transparent.

## Open Points

1. The visual criteria are open for a person. The emulator shots of 2026-12-18 are in the folder above.
   `build/emulator/podcast-search-shot.sh` makes them.
2. Closed: the row with no sign that it scrolls is now R-PODSEARCH-1 item 8, the edge fade.
