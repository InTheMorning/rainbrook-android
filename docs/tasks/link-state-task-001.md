# Task link-state-001: The Four Link States Of musicindex ADR 0143

Date: 2026-12-12. Owner: musicindex ADR 0143 (R-LINKSTATE-1 to 4). The file is
`~/build/musicindex/docs/adr/0143-the-four-link-states-have-shared-words-and-one-marker.md`. The lib work is
musicindex-lib `docs/tasks/api-task-032.md` with its orchestrator choices. The binding is musicindex-lib `f44a634`.

Status: ready. The orchestrator gated `f44a634` and sent it on 2026-12-12.

## Goal

Each place that shows a link of a person or a page shows the link state that the lib gives. The app keeps no copy
of the words or of the state logic (musicindex ADR 0117 R-CORE-1). The artist publisher page and the curator page
show their works in two sections: the listed works and the claims.

## Rules For The Implementer

1. Move `lib_revision` in `scripts/build-musicindex-ffi.sh` to `f44a63479fe21c4ff7a88b0b106940a40fdbefb6`.
2. The marker comes from `linkStateView(state).marker`: `FILLED`, `HOLLOW`, `HOLLOW_WITH_CLAIM` or `NONE`. Do not
   derive the marker from `hollow` alone. `hollow == false` does not mean a filled dot: the state `NAME` has no dot.
3. A row with no link state (a release, a playlist or a track row, and a publisher row where the lib gives `null`)
   keeps the dot and the ring of `dot` and `hollow` as now.
4. A row with a type word from the lib (search, artist browse, Library artist rows) already has the state word in
   its type word (R-LINKSTATE-2 item 2). It gets the marker only, and no second word.
5. The release credit line shows the marker word. When the state is not `CONFIRMED` and not `NAME`, it shows
   `linkStateView(state).label` in the muted text color (`MaterialTheme.colorScheme.onSurfaceVariant`). A work row
   on a publisher page or a curator page shows the marker and `linkStateView(state).label` for each state, also
   `CONFIRMED`. Thus a confirmed works row is not only a filled dot (R-LINKSTATE-3 item 2). The orchestrator gave
   this instruction on 2026-12-12. When lib gives `PageWork` its own row text, the row shows that text.
6. The release credit line shows no dot now. It keeps no dot and shows the word only (R-LINKSTATE-3 item 4).
7. The accessibility hint of each marker is `linkStateView(state).helpText` (R-LINKSTATE-2 item 3).
8. `SearchListRowTarget.Search(query)` is new (R-LINKSTATE-2 item 4). Each `when` on the target handles it. A tap
   selects the Search destination and submits the query with `SearchModel.submit`. It opens no entity page and
   pushes no `Page`.
9. The heading of the claims section is `linkStateView(LinkState.CLAIM).label`. The listed works have no heading
   word of their own beyond the existing section style of the page.
10. The dot color of a work on an artist publisher page is `RowDotColor.ARTIST`. On a curator page it is
    `RowDotColor.CURATOR`.
11. The release page shows the state only on the header credit line, as in Rainbrook for iPhone.
12. Write no Kotlin copy of a lib rule: no selection of rows by direction, no duplicate removal, no state from
    counts. The lib gives `FeedPageView.works`, `PageSubtitle.state`, `SearchListRow.linkState`,
    `ArtistBrowseRow.linkState` and `LibraryArtistRow.linkState`.

## Places

| Place | Composable | Model | Lib value |
| --- | --- | --- | --- |
| Release credit line | `ui/FeedPageScreen.kt` (`header.subtitle`) | `page/FeedPageModel.kt` | `PageSubtitle.state`, `PageSubtitle.link` |
| Artist publisher page and curator page | `ui/PageScreen.kt` (now a stub with Follow only) | `page/FeedPageModel.kt`, `page/PageModels.kt` | `FeedPageKind.ARTIST_PUBLISHER`, `FeedPageKind.CURATOR`, `FeedPageView.works`, `FeedPageView.header` |
| Search rows | `ui/SearchRow.kt` (`SearchRow`, `EntityRowContent`) | `search/SearchModel.kt` | `SearchListRow.linkState`, `typeWord` |
| Artists browse rows | `ui/BrowseTabs.kt` (`ArtistBrowseRow`) | `search/ArtistBrowseModel.kt` | `ArtistBrowseRow.linkState`, `subtitle` |
| Library Artists rows | `ui/LibraryRoot.kt` | Library view | `LibraryArtistRow.linkState`, `typeWord`, `hollow` |
| Row target | `search/RowRoute.kt` and its callers in `SearchRoot.kt`, `BrowseTabs.kt`, `FeedPageScreen.kt` | `ui/AppFrame.kt` (`searchModel`) | `SearchListRowTarget.Search` |

The artist publisher page and the curator page keep the Follow button. They show the header of the lib
(`FeedPageView.header`, through the existing `PageHeader` code of `FeedPageScreen.kt`). Play on the header of an
artist page plays the listed works with the existing path of `page/ArtistNamePageModel.kt` (39cd63c "Play each
release of an artist"). If that path cannot take a list of feed GUIDs with no change of its design, show no Play,
and stop and report it.

## Files

Read:

- `AGENTS.md`
- `~/build/musicindex/docs/adr/0143-the-four-link-states-have-shared-words-and-one-marker.md`
- `~/build/musicindex-lib/docs/tasks/api-task-032.md`
- `~/build/musicindex-lib/ffi/src/publisher.rs` (`LinkState`, `LinkMarker`, `LinkStateView`, `linkStateView`)
- `~/build/musicindex-lib/ffi/src/api.rs` (`PageWork`, `PageWorks`, `PageSubtitle`, `SearchListRowTarget`)
- The files in the table above

Change:

- `scripts/build-musicindex-ffi.sh` (the pin only)
- The files in the table above, `ui/PageHeader.kt` if the credit line needs it, and `app/src/main/res/values/strings.xml`
  only for a string that the lib does not give
- New: one small marker composable in `ui/` (for example `ui/LinkMarker.kt`), and its pure function for the tests
- Tests in `app/src/test/java/org/rainbrook/rainbrook/`

Do not change: musicindex-lib, `docs/adr/`, `AGENTS.md`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Row with a dot | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `EntityRowContent` draws the filled dot and the ring. It takes the link marker. |
| Feed page model | extend | app/src/main/java/org/rainbrook/rainbrook/page/FeedPageModel.kt | It opens the two publisher kinds and exposes `works`. |
| Page header | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | The publisher pages show the ADR 0142 header of the lib. |
| Row route | extend | app/src/main/java/org/rainbrook/rainbrook/search/RowRoute.kt | It gets the case `Search`. |
| Search submit | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | `submit(value)` starts the search of a state 4 name. |
| Play of each release | reuse | app/src/main/java/org/rainbrook/rainbrook/page/ArtistNamePageModel.kt | Play of the listed works of an artist page. |
| Link state functions | reuse | /home/citizen/build/musicindex-lib/ffi/src/publisher.rs | `linkStateView` gives the label, the help text and the marker. |

## Acceptance Criteria

Mechanical:

1. A unit test of the marker function: each of the four states gives the marker, the label and the help text of
   `linkStateView`, and `NAME` gives no dot. A row with no state gives the old dot and ring.
2. A `FeedPageModel` test: an `ARTIST_PUBLISHER` page exposes `works.listed` and `works.claims` of the lib, and
   the conflict row of the lib case is in neither list. Use the shape of the case `artist-publisher-works` in
   `~/build/musicindex-lib/api/cases/feed-page-cases.json`.
3. A unit test of the route function: the target `Search(query)` gives a search for the query and no `Page`.
4. A test: a `PageSubtitle` with a state gives the word of rule 5, and with `CONFIRMED` or `null` it gives no word.
5. `scripts/check.sh` passes.

Visual, by the main session on the emulator first, and then by the operator:

- In Light and Dark: an artist publisher page with a state 1, a state 2 and a claim row, and its claims section.
- The word "claim" is readable next to the ring.
- A search row and an Artists browse row of each state that the live node gives.

## Report

List each changed file, the test names, and each point where you stopped. Do not commit. Do not push. Write prose
and comments in STE (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). Put files over 100 MB in `build/`, not in
`/tmp`. Delete your temporary files. Run Gradle with
`env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process'` and run `./gradlew --stop` at the end.

## Open Points

1. Open for the operator: the heading of the claims section is the lib label "Claim". musicindex.org uses
   "Claims".
2. Open for the operator: a work row of state 2 shows the label "Role from the release" in the muted color.
