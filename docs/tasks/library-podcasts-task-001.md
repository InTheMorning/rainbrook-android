# Task library-podcasts-001: The Podcasts Segment Of The Library

Date: 2026-12-20. Source: the orchestrator session.

Owner: musicindex ADR 0151 R-LIBPOD-1 to R-LIBPOD-7
(`/home/citizen/build/musicindex/docs/adr/0151-the-phone-library-keeps-podcasts-in-their-own-segment.md`).
The binding is at musicindex-lib `bdee52543c481a5f0b0e1f9c0cd1970143016f3e`. Its task file is
`/home/citizen/build/musicindex-lib/docs/tasks/api-task-065.md`. Do not change the pin, `vendor/` or the lib.

Orchestrator choice, 2026-12-20: the first open of the Library shows Releases. ADR 0151 gives the sequence of the
segments, not the segment of the first open.

## Goal

The Library has five segments: Artists, Releases, Tracks, Playlists and Podcasts. Podcasts has the two views Shows and
Episodes. A show row opens a Library show page with the saved episodes of that show.

## The Binding

Read `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` for these names:

- `LibraryListsView.segments`: the five segments in their sequence. Show them in that sequence.
- The releases, tracks and artists lists hold only the group music now.
- `LibraryListsView.podcasts`: `LibraryPodcastsView` with `views`, `view`, `shows` (`LibraryShowRow`), `episodes`
  (`LibraryTrack`), `showsEmpty` and `episodesEmpty`.
- `PodcastView` is Shows or Episodes. Send `LibraryEvent.PodcastView(view)` when the person selects a view.
- `LibraryShowRow` has `feedGuid`, `title`, `artist`, `artworkUrl`, `isSavedShow` and `episodeCount`.
- `LibraryModel.showEpisodes(feedGuid)` gives the episodes of the show page.

## Work

1. `app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt` has its own `LibrarySegment` enum with four
   values. Show the segments of `LibraryListsView.segments` in their sequence, with Podcasts last. The saved segment
   and each `when` on the segment must work with Podcasts.
2. `ui/LibraryRoot.kt`: give the segment row the form of the Search scope row (`Tray` with `fitLabels = true`, as in
   `ui/SearchRoot.kt` near line 281). The row scrolls sideways when the labels do not fit, and it moves the selected
   segment into view.
3. Podcasts shows a two-segment control, Shows and Episodes, from `podcasts.views`, with `podcasts.view` selected.
   Shows lists the `LibraryShowRow` rows. Episodes lists the episode tracks with `PlaylistTrackRow`, as the Tracks
   segment does. Keep the order of the crate. Do not filter, merge or sort a Library list in the app. Add no sort or
   view control to these views (R-LIBPOD-6 item 3, R-LIBPOD-7).
4. A tap on a show row opens a Library show page in the Library stack. Use the private release page as the example:
   a page of stored tracks with the page header. The page lists `showEpisodes(feedGuid)`. Keep the header actions that
   a podcast page has now.
5. Empty words, in `app/src/main/res/values/strings.xml`, shown only when the crate flag is true:
   - Shows: "No shows yet. Add a show or an episode from Search."
   - Episodes: "No episodes yet. Add an episode from a show page."
6. Delete each app filter of the podcast group from the Library lists, if one exists. The crate does that now.
7. Update the Library lines of `AGENTS.md` (the Library root line near "The Library root shows the release, artist,
   track and public follow lists") with one sentence for the Podcasts segment and its ADR.

## Tests

Use the fixed data in `app/src/test/resources/` copied from `api/cases/library-podcast-cases.json` (the build script
copies it; find it with `find app -name library-podcast-cases.json`), or build a `LibraryModel` from events as
`app/src/test/java/org/rainbrook/rainbrook/library/LibraryCasesTest.kt` does. Add Compose tests in
`app/src/test/java/org/rainbrook/rainbrook/ui/` for:

1. Podcasts is the fifth segment.
2. The music segments show no podcast row.
3. Shows and Episodes show the rows in the order of the crate (Episodes newest first).
4. A show row opens the show page with its episodes.
5. A playlist keeps an episode.
6. At a width of 320 dp, no segment label is cut, and a selection of Podcasts moves it into view.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Segment row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/Tray.kt | `Tray` with `fitLabels` already scrolls and measures the labels. |
| Library root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LibraryRoot.kt | The fifth segment and its two views. |
| Track row | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | `PlaylistTrackRow` shows the episodes. |
| Library segment | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryModel.kt | The segment Podcasts. |

## Acceptance Criteria

Mechanical:

1. The six tests of §Tests pass.
2. `scripts/check.sh` passes.

Visual:

1. Artists shows no host of a show. Podcasts > Shows, Podcasts > Episodes and a show page show the saved items.
2. At 320 dp, the segment row shows no cut label.

## Rules For The Delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree.
- If a list or an order must change in the crate, stop and report it. Do not change it in the app.
- `/tmp` is a RAM disk. Put large files in `build/`.
- Run the focused tests with:
  `GRADLE_USER_HOME=$PWD/build/gradle-home env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline testDebugUnitTest --tests 'NAME'`
