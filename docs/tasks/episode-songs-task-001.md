# Episode Songs Task 001: The Boosts Of The Songs Of An Episode

Status: done. The check of a payment for a song that plays to its end stays open for a person.

An on-demand episode with value time splits pays the song that plays. This is packet 1 of the plan
`docs/plans/2026-12-25-episode-songs.md` of Rainbrook, with rules 1 to 8. Packet 2 changes the shown song, **Previous**
and **Next**.

Owners: Rainbrook ADR 0047 §Auto-boost of an on-demand item, §The value of an on-demand item, §The signals and §Manual
boost. The musicindex owners are ADR 0114 R-AMOUNT-4 and ADR 0146 R-BOOSTSONG-2 and R-BOOSTSONG-3. The crate work is
`docs/tasks/episode-songs-task-001.md` of musicindex-lib. The pin is `f2f36a9fcbf1c3084f271e46e7d1f3d49f632b3c`, and
`vendor/musicindex-ffi` is already built from it.

The example is commit `e06ad31` of `../xcode/rainbrook`: `Rainbrook/Core/EpisodePlaySongs.swift`,
`Rainbrook/BoostModel.swift`, `Rainbrook/BoostSheet.swift` and `Rainbrook/RadioPlayer.swift`. Use its behavior.

## Terms

- **Split**: one `podcast:valueTimeSplit` of the episode.
- **Song visit**: the time from the entry into a song to the exit. The counter gives each visit its own play identity.

## Work

1. **Runner.** Run the effects of `EpisodeSongs` with `ListRunner`, through a new `ListBinding` adapter. The adapter closes
   the crate object in `close`. The binding object has a lock, so the main thread reads its results directly. A position
   must change the crate state before the next line of the caller reads it. Do not use the object after its close.

   The runner publishes a view after each event, so the adapter gives a view value that changes when a read ends, for
   example a counter. Do not send `AppPaused`, because the audio continues in the background.
2. **Node options.** The service can run with no activity, thus `SearchModel` cannot give the options. For each episode with
   songs, read `nodeOptionsUrl(base)` one time, as `SearchModel` does. After a failure, use `nodeOptions(0u, ByteArray(0))`.
   Send `NodeOptions` before `Open`.
3. **Songs of a play.** Put the logic in the new class `boost/EpisodePlaySongs.kt`. For each play, it holds the
   `EpisodeSongs` and the song visits that wait. It gives these results:
   - the ranges for the counter
   - the manual result for a position: a target with its show and its note, reading, or failed
   - the payment of a song visit, after the read of that song ends
   - the heart inputs for the current song
4. **Start.** `AutoBoostModel.startOnDemandPlay` makes the songs after the value read, when `value.splits` is not empty. A
   null result of `newEpisodeSongs` keeps the behavior of today. Give the ranges to the service one time. The service
   sends `OnDemandEvent.Songs(itemId, ranges)` to the counter, only when the play is still current.
5. **Moments.** `OnDemandPlays.update` gives a list. `PlaybackService.demand` gives each `SongLeft` and each `Left` to the
   model, in sequence, for each event. The model gets the play identity of the episode from before the update, because the
   moment of a song has the identity of the visit.
6. **Position.** Give each player position and each seek to the songs, also a seek during a pause. A listener
   seek gives a `Seek` event. Before it, send `Played` with the old position, if the count runs and the old position is of
   the same item. Calculate the manual target again at the same time.
7. **Auto-boost of a song.** For `SongLeft(split, moment)`, give `moment.playId` to `songPayment`:
   - `Known`: use `boostDecideOnDemand` with the payload, and `isKnownSong = true` for the permission. The override target
     is the release target of the play, as today. Before the release read ends, use `boostOnDemandTarget`.
   - `Reading`: keep the moment. Ask again after the read, also when the play ended before that.
   - `Unknown` and `Failed`: no auto-boost.
   Read the settings, the amount, the sender and the day at the moment. If the local day changed during the wait, make no
   payment. The title and the artist in the history and in the result line are those of the song. Each visit can pay.
8. **Auto-boost of the episode.** When the play has a minimum of one song range, the `Left` moment makes no decision, no
   status text and no result line. This rule also applies when the value read ends after the `Left` moment.
9. **Heart and line.** When the play has song ranges, use the count and the length of the `currentSong` of the counter
   view. `isKnownSong` comes from the state of the song, and "has value" comes from its read. A song that is reading has
   the value null. With no known song, the amount is `NotPermitted`. The play identity of the heart mark is the identity
   of the song visit. Each new visit calls `heartMark.playStarted`.
10. **Manual boost.** The target comes from `EpisodeSongs.boost(position, playId, language)` when the play has songs.
    - `Reading`: **Boost** is not active.
    - `Failed`: **Boost** stays active, so the listener can open the sheet. The open of the sheet sends `SheetOpened`.
    - The sheet keeps the position of the time when it opened. While it has no target, it shows no title and an indicator
      with `loadingLabel()`, and **Send** is not active. It gets the target after the read. After that, the target of the
      sheet does not change. After a second failure, it shows no indicator.
    - The sheet shows the note of the result, with `politeLiveRegion()`.
    - The state survives a configuration change, as today. The end of the play does not close or change the sheet.
11. **Episode part.** Give `payload.episodePart` to `boostManualPreview` and to each other call that has this parameter.
12. **Record.** The context of an episode boost uses the show of the `EpisodeSongs` result, also when it is null. It does not
    use the live item, the kept show payload or the station. A song boost of a station does not change.
13. **Life of a play.** Remove and close the songs of a play after its `Left` moment and after its last waiting visit. A sheet
    that is open and has no target keeps the songs until it closes.
14. **Texts.** A model keeps a code and not a finished text, because the language can change (`AGENTS.md`). The note of the
    sheet comes from the binding in the language of the labels. Add no new shown word.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Effect runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `ListRunner` runs each `ListEffect`. It has no adapter for `EpisodeSongs`. |
| Songs of one play | new | app/src/main/java/org/rainbrook/rainbrook/boost/EpisodePlaySongs.kt | Searched `app/src/main` and musicindex-lib. `EpisodeSongs` has no transport and holds no waiting visit. |
| Boost model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | It has one value for each play. |
| Playback objects | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | It makes the boost model with its requests. |
| Player service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It expects one counter result. |
| Boost sheet | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt | It has no note and no wait. |
| App frame | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | It opens the sheet only with a target. |

## Acceptance criteria (mechanical)

Tests in `app/src/test/java/org/rainbrook/rainbrook/boost/EpisodePlaySongsTest.kt` prove items 1 to 7 with a test HTTP
function and the real binding. Tests in `AutoBoostModelTest` prove items 8 to 12. Write the tests before the code.

1. The songs send the node options before the open. One batch request reads two songs.
2. A position in a known song gives a target with an episode part. A position between the songs gives the episode.
3. An unknown song gives the episode and the note.
4. A song that is reading gives no target. After the answer, the same position gives the target.
5. A visit that ends during the read gives its payment after the answer, also after the play ended.
6. A failed read gives the failed state. The open of the sheet reads it again, and the target comes.
7. A visit of an unknown song or a failed song gives no payment.
8. Two songs give two payments with different block GUIDs and two history entries with the song titles. The `Left` moment
   of that play gives no payment and no result line.
9. The context of an episode boost gives the show of the episode when a station show is kept, and no show for null.
10. The heart uses the count of the visit. `AutoBoostHeartMark` keeps the error mark for the next visit, and the visit
    after that removes it.
11. A visit from the day before gives no payment.
12. The sheet keeps its target after a position change. A sheet with no target gets it after the read.
13. Each earlier test passes. Change an earlier test only where the binding changed.

## Visual checks

On the emulator by the main session, then by a person on a phone, with Episode 164 of Homegrown Hits:

1. The heart fills during a song, stays full to its end, and starts again with the next song.
2. The boost sheet shows the title of the song and the recipients of the song and of the show.
3. In split 6, the sheet shows the note and the recipients of the show.
4. A person only: a song that plays to its end gives one payment and one history entry with the title of the song.

## Choices of the iPhone session, open for the operator

- After a failed read, **Boost** stays active and **Send** is gray.
- An episode with songs gives no result text at its end.
- A song visit with a failed read gives no auto-boost.
- When the read fails again while the boost sheet is open, the sheet shows no text about the failure.

## Rules for the delegate

- Read `AGENTS.md`, `/home/citizen/.agents/skills/asd-ste100/SKILL.md` and
  `/home/citizen/.agents/skills/drunk-user-design/SKILL.md`. Write comments in Simplified Technical English.
- The binding is in `vendor/musicindex-ffi/kotlin`. Do not edit `vendor/`, `docs/`, `AGENTS.md`, `scripts/` or `../`.
- Run the focused unit tests, then all unit tests of the debug variant, with
  `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process'` before `./gradlew`. Run one Gradle build at a time.
- Do not commit. Do not put large files in `/tmp`. If a step is not possible, stop and report it.
