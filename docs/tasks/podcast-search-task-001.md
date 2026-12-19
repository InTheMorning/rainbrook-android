# Podcast Search Task 001: The Scope Podcasts In Search

Owner: musicindex ADR 0149 (musicindex `df1da12`). This task is the Android part of R-PODSEARCH-1 and
R-PODSEARCH-2. The crate part is musicindex-lib `69a9ce4` (lib task `docs/tasks/api-task-047.md`).

Source: a message from the orchestrator session on 2026-12-18.

Status: done on 2026-12-18, with the scope off in the app (§Open Points item 1).

## Files

- New: `app/src/test/java/org/rainbrook/rainbrook/search/PodcastSearchCase.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/ui/SearchPodcastUiTest.kt`.
- Change: `scripts/build-musicindex-ffi.sh` (the pin), `search/SearchModel.kt`, `search/SearchSections.kt`,
  `search/RowRoute.kt`, `ui/SearchRoot.kt`, `strings.xml`, `AGENTS.md`, `SearchModelTest.kt`,
  `SearchSectionsTest.kt` and `ListRunnerTest.kt`.
- `ListRunnerTest` gives the option `podcasts` explicitly. The Kotlin record sets `true` when the option is absent,
  but the case file reads an absent option as `false`.

All paths of `app/src/main/java/` start with `org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Search list of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `SearchList` gives the scope, the rows, the count, the section and the 404 rule. |
| Scope tabs and count | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | The tray shows each scope of `view.scopes` with its count. |
| Search row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRoot.kt | `SearchRow` shows the type words "Show" and "Episode" of the crate. |
| All sections | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchSections.kt | `allSections` adds the section Podcasts after the music sections. |
| Search model | extend | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | The parameter `podcasts` sets `SearchListOptions.podcasts`. |
| Row route | extend | app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt | `Show` and `Episode` give no page now. |
| Podcast answer | new | app/src/test/java/org/rainbrook/rainbrook/search/PodcastSearchCase.kt | Searched the test folders on 2026-12-18. No test reads a podcast answer. The helper reads the answer of the lib case file. |

## Design

1. The pin moves to musicindex-lib `69a9ce4`. The binding gives `SearchListScope.PODCASTS`, the targets `Show` and
   `Episode`, `SearchListAllView.podcasts` and `SearchListOptions.podcasts`.
2. The tab "Podcasts" follows "Labels" and shows the count of the crate (R-PODSEARCH-1 items 1 and 4).
3. "All" shows the section "Podcasts" after the music sections, with the rows of `all.podcasts`
   (R-PODSEARCH-1 item 3).
4. After a 404 the crate removes the scope and gives `all.podcasts == null`. When the selected tab goes away, the
   screen goes back to "All" (R-PODSEARCH-2 item 1).
5. In "All", the list error of the podcast request does not show. The tab "Podcasts" shows it
   (R-PODSEARCH-2 item 2).
6. `SearchModel` takes `podcasts`, with the default `false`. The app uses the default (§Open Points item 1).

## Acceptance Criteria

Mechanical:

1. With `podcasts = false`, the model sends no podcast request and has no scope Podcasts
   (`SearchModelTest.theAppSendsNoPodcastRequest`).
2. With the podcast answer of the lib case, the scopes are Releases, Tracks, Artists, Labels and Podcasts. The rows
   have the type words "Show" and "Episode" and the targets `Show` and `Episode`, and the last section of "All" is
   Podcasts (`podcastsGiveAShowAndAnEpisodeAfterTheMusicScopes`).
3. A 404 removes the scope and the section, and a new search sends no podcast request
   (`aPodcast404RemovesTheScopeAndTheSection`).
4. A status 500 gives the list error in Podcasts only (`aPodcastFailureStaysInThePodcastScope`).
5. `allSections` puts Podcasts last and leaves it out with no rows or no scope
   (`SearchSectionsTest.podcastsFollowTheMusicSectionsAndAreAbsentWithNoScope`).
6. The screen shows the section heading "Podcasts", the episode row and the tab "Podcasts 2+". The tab shows "Show"
   and "Episode". A 404 shows no text "Podcasts" (`SearchPodcastUiTest`). With the section removed from
   `allSections`, this test fails.
7. `scripts/check.sh` passes.

Visual (a person): the visual check of ADR 0149. It is open until the scope is on (§Open Points item 1).

## Open Points

1. Operator choice by the orchestrator on 2026-12-18: `SearchListOptions.podcasts` is `false` in the app, so a
   person sees no row that opens nothing. The crate has no page in the group podcast: `FeedPageEvent.Open` has no
   medium group. The orchestrator sent that change to musicindex-lib. After it, the app turns the option on, sends
   `Show` and `Episode` to the page, and adds the tap test and the screenshots.
2. The F-Droid build reads musicindex-lib from its remote. The release needs `69a9ce4` pushed.
