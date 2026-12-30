# Release Credit Task 001: The Artist Name Opens The Name Page

Owner: musicindex ADR 0143 R-LINKSTATE-2 item 5.
Status: done on 2026-12-30.

## Goal

A tap on the artist name in the header of a public release page opens the page of that name when the name has no artist
feed.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Header link | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt | It opens the target of `PageSubtitle.link`. |
| Row route | reuse | app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt | It maps the name target to `Page.ArtistName`. |
| Name page | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/ArtistNameScreen.kt | It lists the releases of a name key. |

## Rules

1. The binding gives the target and the key. The app makes no key.
2. The binding gives a search when the name page does not list the release. The app then starts the search.
3. The app code does not change. The binding revision `31177c7` gives the new target.

## Acceptance criteria, mechanical

1. `PageSelectionUiTest` proves that the name target opens `Page.ArtistName` and starts no search.
2. `PageSelectionUiTest` proves that a search target starts the search and opens no page.
3. `ListRunnerTest` compares the subtitle target of the feed page cases of the binding revision.

## Acceptance criteria, visual

None. The header does not change its look.
