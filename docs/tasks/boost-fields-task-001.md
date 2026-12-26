# Boost Fields Task 001: The Position, The Feed URL And The App Version

- Owner: Rainbrook ADR 0047 §The payment and musicindex ADR 0146. The rules of the crate are in
  `~/build/musicindex-lib/docs/tasks/boost-fields-task-001.md`.
- Binding: musicindex-lib `f12efea`. The main session changes the pin and builds `vendor/musicindex-ffi`.
- Operator choice, 2026-12-26, relayed by the orchestrator session: the boost record gets the bLIP-10 fields `ts`, `url`
  and `app_version`.
- Status: done.

## Goal

The app gives the version, the feed and the playback position to the binding for each boost. The binding selects the
keys of the record. The app makes no record and no URL rule of its own.

## Files to read

- `~/.agents/skills/asd-ste100/SKILL.md` for each comment and test message
- `boost/AutoBoostModel.kt`, `boost/BoostShowSource.kt`, `boost/EpisodePlaySongs.kt`, `player/PlaybackCenter.kt` and
  `BuildValues.kt` of the app
- `BoostSender`, `BoostContext`, `BoostFeed` and `PlayFeed` in the generated Kotlin binding of `vendor/musicindex-ffi`
- `~/build/musicindex-lib/ffi/tests/kotlin/boost/BoostCases.kt`, for the new keys of the case file

## Files to change

- `boost/AutoBoostModel.kt`, `boost/BoostShowSource.kt`, `boost/EpisodePlaySongs.kt`, `player/PlaybackCenter.kt`,
  `page/FeedPageModel.kt`, `ui/AppFrame.kt` and `ui/BoostSheet.kt`
- The tests `AutoBoostModelTest`, `BoostRecordCasesTest`, `BoostPayerRunnerTest`, and each test that makes one of the
  changed types

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Boost record | reuse | vendor/musicindex-ffi | `BoostPayer.pay` makes the record. |
| Feed read | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | `playFeed` gives the `PlayFeed` of a feed GUID and a group. |
| Feed cache | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt | `SongFeedTitles` keeps the title of each feed GUID. It becomes `BoostFeeds` and keeps the `PlayFeed`. |
| App version | reuse | app/src/main/java/org/rainbrook/rainbrook/BuildValues.kt | `BuildValues.current.version`. |

## Steps

1. The model gets the version as a constructor parameter with the default `BuildValues.current.version`. One private
   function makes each `BoostSender`. Do not trim the message or the name, because the crate does that.
2. Rename `SongFeedTitles` to `BoostFeeds`. It keeps a `PlayFeed` for each feed GUID. It has these functions:
   - `title(guid)` gives the title of the feed.
   - `feed(guid)` gives `BoostFeed(guid, url)`, or null when the cache has no URL.
   - `keep(guid, feed)` puts a feed in the cache that the model read for a different purpose. A null feed has no effect.
   - `payload(payload)` starts a read as now, but also for a payload with `podcastName` and for each payload kind with a
     feed GUID.
3. The read of `BoostFeeds` is `playFeed` of the model. Delete `readFeedTitle` and its code in `PlaybackCenter`, if no
   other code uses it. A private key gives no request, because `playFeedUrl` gives null. The present rule stays: one
   request for each feed GUID, and a new request only at the next payload after a failed read.
4. Give the feed read of a queue play and of a live item to `keep`.
5. A song of an episode: when the current song changes, and when its value read ends, give its payload to
   `BoostFeeds.payload`. Send a maximum of one request for each visit to a song, also when the request fails.
   `EpisodePlaySongs` gets a small function that gives the payload of a known song.
6. `context(...)` gets the position as a parameter with no default. It gives the feed of `payload.feedGuid` from
   `BoostFeeds`. A boost does not wait for a feed read. With no URL, `feed` is null. Do not give a feed for a private key.
7. The position:
   - A station and a live item give null.
   - An auto-boost of a track or a full episode gives the position of the play at the boost moment. Take it before the
     wait for the value read.
   - An auto-boost of a song in an episode gives null.
   - A manual boost from the episode sheet gives `EpisodeBoostSheet.position`, but null when the payload is a song.
     Extend `EpisodeBoostRecord` only if this is necessary.
   - A manual boost of a track or a full episode gives the position when the sheet opened (Rainbrook ADR 0047 §The
     payment). `onDemandRecord` gives the show, the position and the feed title of that moment to the sheet. A track
     that ends or a station that starts does not change them.
8. `BoostRecordCasesTest` reads the new keys of the case file as optional keys, as `BoostCases.kt` does.

## Acceptance criteria

All criteria are mechanical.

1. `BoostRecordCasesTest` passes with the case file of the new revision.
2. A manual boost and an auto-boost of an index track have `app_version`, `url` of the feed read and `ts`. The test
   reads the record that `BoostPayer` gives.
3. A boost of a station and of a live item has no `ts`. A live item has the `url` of its feed read.
4. A boost of a song in an episode has the `url` of the feed of the song, not of the show, and no `ts`. If the read of
   the feed fails, the record has no `url`, and the boost occurs.
5. A manual boost of an unknown song in an episode has the `url` of the show and the `ts` of the open sheet.
6. A boost of a private track has no `url`, and the record text does not contain the private feed key.
7. A track sheet that stays open keeps its position and its show after the track ends and after a station starts.
8. A feed read that fails for a song of an episode gives one request in one visit, also after many position changes.

## Checks

Run this command from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches \
  'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' \
  ./gradlew --console=plain --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests '*Boost*'
```

- Do not commit. Do not run `scripts/check.sh`. Do not change a different repository.
- Put temporary files of more than 100 MB in `build/`, not in `/tmp`.

## Results

- The boost tests and `scripts/check.sh` pass.
- The review found that the position came from the moment of Send, and that a station that started changed the show.
  The sheet now keeps the two values from its opening.
- A play of a private feed gives no URL, also when its payload has the GUID of a public feed.

Open points:

1. While a version of the item plays, the position comes from a different recording (musicindex ADR 0165). The owner of
   that record decides if the record then has no position.
2. The feed read sends one request with no wait after the status 429.
3. After a failed read, each new payload of the same feed sends a request again.
4. A payload that arrives during the feed read of its live item or queue item can cause a second request.

Not examined: an emulator, a phone, the release APK and a real payment.
