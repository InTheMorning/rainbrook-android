# Podcast Search Task 003: The Medium Group Of A Queue Item And A Library Record

- Owner: musicindex ADR 0149 R-PODSEARCH-1 item 5 and R-PODSEARCH-5. The stored form is the operator choice of
  2026-12-19 in musicindex-lib `docs/tasks/api-task-050.md` §Decisions.
- Request: the orchestrator, 2026-12-19.
- Pin: musicindex-lib `d7b317d6fc78295bc5f4083da8ef430cfb8314b2`. It holds two changes:
  - `4c7f1af`: the second line of `privateReleaseRow` has no type word. The app shows the type word from its own
    field.
  - `d7b317d`: `QueueItem`, `LibraryRelease`, `LibraryTrack`, `FeedPageItem`, `FeedPageView` and
    `FeedPageLibraryTrack` have the field `group: MediumGroup`. It is not optional. It is the first argument of a
    Kotlin constructor call by position.

Status: done. The walk of 2026-12-19 met visual items 1 and 2.

## Files

- Change: `scripts/build-musicindex-ffi.sh` (the pin line, done by the main session), `AGENTS.md` (the pin line,
  main session), `ui/SearchRow.kt`, `ui/LibraryTiles.kt`, `ui/LibraryRoot.kt`, `ui/LiveRoot.kt`,
  `library/LibraryRowModel.kt`, `library/LibraryItemState.kt`, `ui/PersonalPlaylists.kt`, `ui/PageScreen.kt`,
  `page/PageScreenState.kt`, `PlaybackService.kt`, and each other main or test file that makes one of the six
  records.
- Tests: the unit tests that make one of the six records, and a test file for criterion 3 and 4.

All paths of `app/src/main/java/` start with `org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Medium group of the crate | reuse | vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `MediumGroup` and the new `group` fields. Do not write a second group type. |
| Page open of the crate | reuse | app/src/main/java/org/rainbrook/rainbrook/page/PageModels.kt | `readRelease(feedGuid, group)` gives the group to `FeedPageEvent.Open`. |
| Library page route | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SearchRow.kt | `libraryReleasePage` gets the group and gives `Page.Podcast` for the group podcast. |
| Podcast page | reuse | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `Page.Podcast(feedGuid, trackGuid, title)` opens a feed in the group podcast. |
| Library item | reuse | app/src/main/java/org/rainbrook/rainbrook/library/LibraryItemState.kt | `LibraryItem.Release` and `LibraryItem.Track` already have an optional group. |

## Steps

1. Private release rows (lib `4c7f1af`): `LibraryReleaseRow` in `ui/SearchRow.kt` and the release tile in
   `ui/LibraryTiles.kt` give `row.typeWord` for a private release too. Use the second line of the binding with no
   change. Delete the comment "The crate second line of a private row holds the type word". The iPhone app does the
   same (`Rainbrook/LibraryView.swift`, `typeWord: release.typeWord`). Do not change the private track rows.
2. Each record that the app makes gives its correct group. Do not use `MediumGroup.MUSIC` as a default:
   - A record made from a `LibraryTrack` or a `LibraryRelease` copies its `group` (for example
     `LibraryTrack.playItem()` in `ui/PersonalPlaylists.kt` and the `FeedPageItem` of `LibraryRowModel.upNext`).
   - A record made from a page copies `FeedPageView.group` or `FeedPageItem.group`.
   - A private feed record is in the group music, because a private feed has no podcast group in the crate. Write
     a comment that says this where the code gives `MediumGroup.MUSIC`.
   - A test record gives the group that its test needs.
3. The add of a queued item to the Library reads its page with `FeedPageEvent.Open` and `group = item.group`. Find
   the code path from the Up Next sheet or the player to `LibraryRowModel` and give the group of the `QueueItem` to
   the `LibraryItem` and to `readRelease`. The `readRelease(guid)` calls of `LibraryRowModel.playlist` and
   `addTracks` give the group of their item.
4. The artist read and the page open of a Library release or track use `release.group` or `track.group`:
   - `libraryReleasePage(feedGuid, title, group)` gives `Page.Podcast(feedGuid, null, title)` for the group podcast.
     Change each caller in `ui/LibraryRoot.kt` and `ui/SearchRow.kt`.
   - The `LibraryItem` of a Library row or tile gets the group of its record.
   - Each `readRelease` of a Library record gives the group of the record.
5. The player song: the song that the player shows for a queue item keeps the group of its `QueueItem`. If the app
   opens a page or reads an artist from the song, it uses that group.
6. `LiveTabRow.group`: the page open of a Live row that cannot play (`ui/LiveRoot.kt:214`) gives `Page.Podcast` for
   the group podcast.

## Acceptance criteria

### Mechanical

1. `scripts/check.sh` passes with the pin `d7b317d`.
2. No main file gives `MediumGroup.MUSIC` as a default for a record that has a group of its own. Checked by the
   review of the diff.
3. A unit test: a podcast `QueueItem` added to the Library reads its page with the group podcast.
4. A unit test: `libraryReleasePage` of a podcast Library release gives `Page.Podcast`, and the add or Up Next of a
   podcast Library release reads its page with the group podcast.
5. A unit test: a private release row gives the type word of `row.typeWord`, and its second line has no type word.

### Visual

These items are a part of the walk at the end of task talkback-001.

1. Library Rows and Tiles with a private release: the type word shows one time, with the dot, and the second line
   shows only the credit.
2. The Library page open of a podcast show: the page is the podcast page with episodes.

## Checks

```bash
GRADLE_USER_HOME=$PWD/build/gradle-home MUSICINDEX_LIB=$HOME/build/musicindex-lib \
  MUSICINDEX_ASSETS=$HOME/build/musicindex-assets \
  env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
GRADLE_USER_HOME=$PWD/build/gradle-home ./gradlew --stop
```

## Rules For The Delegate

- Write each comment in Simplified Technical English. The skill is
  `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree and report it.
- Do not change `~/build/musicindex-lib`, `scripts/build-musicindex-ffi.sh`, `AGENTS.md` or `vendor/`.
- Do not write a Kotlin copy of a crate rule (musicindex ADR 0117 R-CORE-1).
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files. Run `./gradlew --stop`
  after each build. Run one build at a time. Do not start an emulator.
- If a step needs a design choice that this file does not give, stop that step and report it.

## Result

- Step 1: `LibraryReleaseRow` and `LibraryReleaseTile` give `row.typeWord` for each release.
- Steps 2 and 4: each record copies the group of its source. `PageScreenState` has the field `group`.
  `libraryReleasePage(feedGuid, title, group)` gives `Page.Podcast` for the group podcast. No main file gives
  `MediumGroup.MUSIC`.
- Step 3: the app has no Library control in the Up Next sheet or in the player. The test
  `LibraryRowModelTest.queuedPodcastItemAddsFromThePodcastGroup` makes the call that such a control must make.
- Step 5: the player and the Up Next sheet open no page and read no artist from the song. No change.
- Step 6: a Live row that cannot play opens `Page.Podcast` for the group podcast.
- Tests: `LibraryRowModelTest.queuedPodcastItemAddsFromThePodcastGroup`,
  `LibraryRowModelTest.storedPodcastReleaseReadsItsPageInThePodcastGroup`,
  `PrivateLibraryRowsTest.libraryPodcastReleaseOpensThePodcastPage` and `PrivateReleaseTypeWordTest`.
- Open: `addTracks` reads a page that is not in the Library in the group of the source page. A track target of the
  crate has no group. A selection with tracks of two groups can read a podcast page in the group music.
  Orchestrator decision of 2026-12-19: the fix goes into the crate, and the app adds no lookup. The new pin needs
  tests and no new walk.
- Pin `5326448e165e90d1654c12a0cc7e1b46a6d69e39` closes the open item. `LibraryAddTarget.ReleaseFeed` and
  `LibraryAddTarget.Track` have the group of the record. The app gets each page open from `libraryAddPageOpen`
  and `libraryAddTrackPageOpens` (musicindex ADR 0117 R-CORE-1). A Track target reads one track page: a feed
  request and a track request. Test: `LibraryRowModelTest.podcastAddTracksItemOpensItsPageInThePodcastGroup`.
- Orchestrator choice of 2026-12-19: a page selection of more than one track uses `libraryAddTrackPageOpens` and
  `libraryAddTracks`, as the queue add does. It reads one release page for each feed and group. A selection of one
  track uses `LibraryAddTarget.Track` and `libraryAddPageOpen`. Tests:
  `LibraryRowModelTest.pageSelectionResolvesOneReleaseAndAddsBothTracks` and
  `LibraryRowModelTest.pageSelectionOfTwoFeedsReadsOneReleasePageForEachFeed`.
- Pin `e1586f4b113d73a2db08c8a6f90877837e7a3c07`: `FeedPageEvent.Open` and `boostTrackValueUrl` need the group.
  The pages of a release, a playlist, a curator and an artist give the group music. A Library record with no group
  gives the group music. The app has no track value read. The test `BoostTrackValueUrlTest` gives the group of a
  queue item to `boostTrackValueUrl`.
- Pin `49bf3f0397242ba21f8738ea96cbe5abf7f11e2e`: `libraryAddTracks` makes each track from the page row with the same
  group, feed GUID and track GUID. It uses the selected item only when the page has no such row. The binding does not
  change. Test: `pageSelectionWithNoItemCandidateUsesThePageRow` in `LibraryRowModelTest`.

## Walk

The main session did the walk on 2026-12-19 on the emulator. The shots are in
`~/build/musicindex-research/check-apks/rainbrook-android-walk-2026-12-19-shots/`.

- Visual 1: met after a fix. A row with no credit showed "Show ·". `EntityRow` in `SearchRow.kt` now shows the
  separator only when the credit is not empty. Test: an assertion in `PrivateReleaseTypeWordTest`.
- Visual 2: met. The Library page of a podcast show is the podcast page with episodes.
- Crate defect, sent to the orchestrator: after a restart of the app, a podcast show that the Library stored with
  "Show" reads "Album". The cause is in `musicindex-lib/api/src/library/mod.rs` at lines 736 and 773.
