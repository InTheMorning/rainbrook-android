# Task wallet-011: The Auto-Boost And The Manual Boost Of An On-Demand Play

Date: 2026-12-19. The owners are these items:

- Rainbrook ADR 0047 §Auto-boost of an on-demand item items 1 to 9, §The value of an on-demand item items 1 to 6,
  §Manual boost (the paragraph about a queue track) and §The signals.
- Rainbrook ADR 0048 item 12 (Boost is not active with no payable target), item 52 (the boost sheet) and item 56
  (the rows of **Auto-boost**, with the auto-boost line).
- musicindex ADR 0149 R-PODSEARCH-5 item 4: the value URL of an item uses the group of the item.
- musicindex ADR 0117 R-CORE-1: each rule is in musicindex-lib. The app writes no Kotlin copy of a rule and makes no
  URL.

The Rainbrook ADR files are in `~/build/xcode/rainbrook/docs/adr/`.

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 4
part 4. [Task wallet-006](wallet-task-006.md) open point 1 and [task wallet-009](wallet-task-009.md) task writer
choice 1 deferred this part until the lib gap L10 closed. Lib `e1586f4` (the pin) closes L10 with
`boostTrackValueUrl` and `boostReadTrackValue`.

Status: done on 2026-12-19, with tests only. The visual items stay open for the last walk series.

## Goal

1. When a queue track starts a play, the boost model reads the value of the play and the feed title of the item.
   The two reads use the group of the item.
2. At the boost moment of the play, the model decides and pays one auto-boost through the lib decision, and adds a
   history entry.
3. While the play continues, the manual target is the play, with the payload of the value read.
4. The heart and the auto-boost line show the state of the play.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| On-demand rules | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At the pin: `boostTrackValueUrl`, `boostReadTrackValue`, `boostDecideOnDemand`, `boostOnDemandTarget`, `boostOverrideAmount`, `boostThresholdSeconds`, `autoBoostHeart`, `autoBoostLineBefore` and `autoBoostLineAfter`. |
| Private feed value | reuse | /home/citizen/build/musicindex-lib/ffi/src/library.rs | `isPrivateKey` and `privateValuePayload(track, playId)`. |
| Play count | reuse | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `demand(event)` sends each `OnDemandEvent` to `PlaybackCenter.plays` and gets `OnDemandResult.Left(moment)`. `startDemand()` starts a play. |
| Node base URL | reuse | app/src/main/java/org/rainbrook/rainbrook/search/SearchModel.kt | `NODE_BASE_URL`. The lib makes the value URL from it. |
| HTTP GET | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/HttpUrlConnectionTransport.kt | `get(url, accept, timeoutSeconds, abort)` gives an `HttpResult` with the status and the body. |
| Feed title read | extend | app/src/main/java/org/rainbrook/rainbrook/page/FeedPageModel.kt | `readFeedTitle` opens the release page with the group MUSIC. Add a group parameter. The crate page read makes the URL. |
| Boost model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | It owns the payments, the reserved sats, the limits, the paid blocks, the song record, the heart mark, the history and the manual target. Add the play values and the on-demand path. |
| Boost center wiring | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | It makes the model. Give it the value read, the feed title read with a group and the library tracks. |
| Heart view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt | It shows the fill, the amount and the mark only for a station source. The model heart now covers a queue play. |
| Boost sheet | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt | Add the auto-boost line as the first row of **Auto-boost**. |
| Model tests | extend | app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt | The helper `model()` and the fakes of the settings, the limits and the history. |

## Steps

1. `page/FeedPageModel.kt`: add `group: MediumGroup` to `readFeedTitle`. It opens
   `FeedPageEvent.Open(FeedPageKind.RELEASE, feedGuid, null, group)`. The station song path keeps MUSIC. The orchestrator
   message of 2026-12-19 says that lib adds a feed read function with a group. Change to that function when a pin
   brings it. Until then, the crate page read makes the URL, and the app makes none.
2. `boost/AutoBoostModel.kt`:
   - Change the constructor parameter to `readFeedTitle: suspend (String, MediumGroup) -> String?`. The station song
     path (`SongFeedTitles`) gives MUSIC.
   - Add the constructor parameter `readTrackValue: suspend (url: String, playId: String) -> BoostTrackValue?`. The
     default gives null. `PlaybackCenter` gives a function that runs `get` on the IO dispatcher, and gives
     `boostReadTrackValue(body, playId)` only when the status is 200.
   - Add the constructor parameter `libraryTrack: (feedGuid: String, trackGuid: String) -> LibraryTrack?`. The
     default gives null.
   - Add a private class `PlayValue(payload: RelayValuePayload?, release: BoostOverrideTarget, releaseName: String)`
     and a private record of each play: the play id, the `QueueItem`, the read job and the value (null until the read
     ends).
   - Add `startOnDemandPlay(playId: String, item: QueueItem)`. A second call with the same play id does nothing.
     - When `isPrivateKey(item.feedGuid)`: find the track with `libraryTrack`. The payload is
       `privateValuePayload(track, playId)`, or null when no track exists or the call fails. The release name is the
       release title of the track, or `item.title`. Keep the value at once.
     - Else: start two reads at the same time. One is `readTrackValue(url, playId)` with
       `url = boostTrackValueUrl(NODE_BASE_URL, item.feedGuid, item.trackGuid, item.group)`. A null URL gives no value
       read. The other is `readFeedTitle(item.feedGuid, item.group)`. The payload is the payload of the value read, but
       null when the feed title read gives null. This is the iPhone rule (`BoostModel.swift:307-345`). The release name
       is the feed title, or `item.title`.
     - The release target is `boostOnDemandTarget(item.feedGuid)`.
     - When the read ends, keep the value and call `refresh()`.
   - Add `currentPlay(play: CurrentPlay?)`. It keeps the play that plays now. A new play id calls
     `heartMark.playStarted(id)`.
   - Add `onDemandMoment(moment: PlayMoment)`. Find the record of `moment.playId`. With no record, do nothing. Wait for
     the read job. Then:
     - The amount is `boostOverrideAmount(overrides.read(), true, value?.release, null, settings.amountSats)`.
     - The decision is `boostDecideOnDemand(settings.isEnabled, amount, value?.payload, paidBlocks, limit, day,
       moment, settings.minimumPlaySeconds, songRecord or null)`, with the limit and the day as in `decide`.
     - Use the same pay path as `decide`, with the title and the artist of the item. Do not copy `decide`. Move its
       body after the decision into one private function that the two paths call. A Never amount and a NotPermitted
       amount go to the decision, because `boostDecideOnDemand` gives their skip reason.
     - A skip, and a payment with no wallet, set the line `item.title + ". " + text`. A payment sets the line
       `autoBoostLineAfter(item.title, sats, recipient names of the payload, result)`. The heart mark uses the play
       id of the moment.
     - Remove the record of the play.
   - Add `autoBoostLine: StateFlow<String?>`. While a play has no result line, it is `autoBoostLineBefore` with the
     same inputs as the heart. For a station source it is `autoBoostLineBefore` with the inputs of `stationHeart`. A
     new play removes the result line.
   - `refresh()`: while a current play exists, the heart is `autoBoostHeart(settings.isEnabled, amount, hasValue,
     playedSeconds, boostThresholdSeconds(durationSeconds, settings.minimumPlaySeconds), reduceMotion)`. `hasValue`
     is null until the read ends, else `payload != null`. Else the heart is `stationHeart`.
   - `refresh()`: while a current play exists, the manual target is
     `ManualBoostTarget.OnDemand(item.title, item.artist.orEmpty(), payload)` when the payload is not null. Else
     there is no manual target. The station conditions do not apply.
   - `manualOverrideTargets` of an on-demand target of the current play gives the release target of the play value,
     with the release name. It gives no station row.
   - `sessionEnded()` keeps the play records. A stop of the app drops them (ADR 0047 §Auto-boost of an on-demand
     item item 9).
3. `PlaybackService.kt`:
   - `startDemand()`: after the Start event, call
     `boost.startOnDemandPlay(PlaybackCenter.plays.view().current.playId, item)` when a current play exists.
   - `demand(event)`: after each event, call `boost.currentPlay(PlaybackCenter.plays.view().current)`. For
     `OnDemandResult.Left`, also call `boost.onDemandMoment(result.moment)`.
4. `player/PlaybackCenter.kt`: give the model the value read, the feed title read with the group, and
   `libraryTrack`. The library tracks come from the `LibraryContent` of the activity. Add
   `var libraryTracks: () -> List<LibraryTrack> = { emptyList() }` that `MainActivity` sets (task writer choice 1).
5. `ui/AutoBoostHeart.kt`: show the fill, the amount, the mark, the pulse and the accessibility value of the model
   heart for a queue play too. The model gives the empty heart when no play and no station candidate exist.
6. `ui/BoostSheet.kt`: when `autoBoostLine` is not null, show it as the first row of **Auto-boost**.

Each log line has no title, no artist and no message.

## Acceptance criteria

### Mechanical

Each criterion is a unit test in `AutoBoostModelTest` unless it names a different file.

1. A podcast item reads the value URL
   `https://api.musicindex.org/podcast/v1/feeds/F/tracks/T?include=payment_routes`, and the feed title read gets
   `MediumGroup.PODCAST`. A music item reads the `/v1/` URL and gets MUSIC.
2. A private key item reads no URL. Its payload comes from `privateValuePayload` of the library track.
3. When the feed title read gives null, the play value has no payload, and the moment skips with the no-value reason.
4. A moment after the minimum play time, with a payable value and auto-boost on, pays once with the override amount
   of the release target, records the spent sats and adds one AUTO history entry with the title and the artist of
   the item.
5. A second moment of the same play id pays nothing.
6. A moment of a play shorter than the threshold pays nothing, and sets the line `title + ". " + skip text`.
7. Before the read ends, the heart and the line get `hasValue` null. After the read, the manual target is
   `ManualBoostTarget.OnDemand` with the payload. A value with no payload gives no manual target.
8. `manualOverrideTargets` of the on-demand target gives one release row with the feed title.
9. The station tests of `AutoBoostModelTest` pass with no change to what they assert.
10. `scripts/check.sh` passes.

### Visual

These items need a person. They stay open for the last walk series of the operator rule of 2026-12-19.

1. A queue track fills the heart while it plays, and the heart shows the amount.
2. After the track ends, the heart mark and the result line show the result.
3. **Boost** is active during the play when the track has a payable value, and the boost sheet shows the title, the
   artist, the line and the release override row.

## Task writer choices

1. The service model has no library. `PlaybackCenter.libraryTracks` is a function that `MainActivity` sets from its
   `LibraryContent`. When no activity exists, a private key item has no payload. This is the same result as the
   iPhone app with no library.
2. The value read is a constructor function and not a class, so a unit test gives a fake with no HTTP.

## Open points

1. ADR 0047 §The value of an on-demand item item 6: the route of an episode song is not selected. An episode song
   uses the item value only.

## Rules for the implementer

- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Write each comment in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not change the lib, the binding or `scripts/build-musicindex-ffi.sh`.
- `/tmp` is a RAM disk. Put temporary files in `$TMPDIR`. Delete them at the end. Stop each Gradle daemon that you
  started.
- Run the focused tests with this command:

  ```bash
  GRADLE_USER_HOME=$PWD/build/gradle-home MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline :app:testDebugUnitTest --tests '*AutoBoostModelTest'
  ```

- Then run the gate with `scripts/check.sh` and the same environment. Report each failure with its output.

## Result

- `PlaybackService` sends `OnDemandEvent.Pause` and not `Leave` when a station or a live item starts from a queue
  track, and when the service stops. ADR 0047 §Auto-boost of an on-demand item items 8 and 9 give this: these are
  not boost moments.
- The heart view has no station parameter. The model gives the heart of the queue play, the heart of the station
  candidate, or the empty heart of the lib.
- The auto-boost line is the first row of **Auto-boost** on the boost sheet, for a station and for a queue play.
- Main session review choices: a skip line comes only from `boostSkipText`, as in the iPhone app. The empty heart
  comes from `autoBoostHeart`. The line on the sheet is text, not a button.
- Pin musicindex-lib `9f562dcbac9d91b516f4a6c402763ec64de6b9ee` (orchestrator message of 2026-12-19). The feed read
  of a queue play uses `boostTrackValueFeedUrl(NODE_BASE_URL, feedGuid, group)` and no longer uses the page read. No
  URL means a private key, and the app makes no read. The app decodes the title from `data.title` of the answer, as
  the iPhone app decodes `FeedResponse`. A failed read gives no payload. `readFeedTitle` of the station song path
  opens the release page in the group MUSIC, as before this task. This closes the former open point 1.
- Pin musicindex-lib `2070a656056cf4ee2d1008b2cc0aacb4010a84af`: `boostReadTrackValueFeed(bytes)` decodes the feed
  answer. The model gives it the body only when the status is 200. A null result gives no payload. The title comes
  from the result. The app decoder of `data.title` is deleted. Test: `feedAnswerGivesThePayloadOnlyWithStatus200AndADataObject`.
- Pin musicindex-lib `432806d32359448fa5c8321c0adfa64f5ed2d4e3`: the feed read of a play uses `playFeedUrl` and
  `readPlayFeed(body)`. The gate stays the same: the status is 200 and the result is not null. The model member that
  reads the feed has the name `fetchPlayFeed`, because the binding now has the name `readPlayFeed`. The title comes
  from `PlayFeed.title`. The model does not keep `websiteUrl`, `npub` or `feedUrl`, because the Android player has no
  info menu (ADR 0048 items 49 to 51).

## Walk

The main session did the agent walk on 2026-12-20 at `76abb49` on the emulator, with Auto-boost on and a test
wallet. The track was "Inner Stillness" by Haleen. The shots are in `build/emulator/shots/`.

- Visual 1: met. The heart shows 100 at the start and fills while the track plays. Shots `w27-sheet` and
  `w28-fill-35s`.
- Visual 2: met for the agent check. After the end, the heart has the result mark, and the line of the boost sheet
  reads "The boost failed. No payment was sent.", because the test wallet has no relay. Shot `w41-sheet`. The
  result colors stay open for the operator (wallet-task-010 choice 3).
- Visual 3: met. **Boost** is active during the play. The boost sheet shows the title, the artist, the line "100
  sats when this song ends" and the row **For this release**. Shot `w29-sheet-up`. The override sheet of the play
  shows the three choices. Shot `w30-override`.
- While the value read runs, **Boost** of the mini player is not active. Shot `w27-mini-start`.
