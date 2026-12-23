# Task wallet-006: The Auto-boost Trigger, The Pairing And The Heart

Date: 2026-12-13. The owners are these Rainbrook ADR items:

- ADR 0047 §The trigger, §The switch back, §Where auto-boost applies, §Overrides items 3 and 5, §The signals items
  1 to 8, §The pairing, §The limits and §The minimum play time.
- ADR 0038 items 4 to 8, ADR 0018 §The value snapshot and §The replay on connect, and ADR 0024 §The Chapter Change.
- ADR 0048 item 39.

These items also bind this app. The files are in `~/build/xcode/rainbrook/docs/adr/`.

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 4,
part 3. Task wallet-004 (`docs/tasks/wallet-task-004.md` at commit 51d3175) is part 1.
Task wallet-005 (`docs/tasks/wallet-task-005.md` at commit 51d3175) is part 2.

Musicindex ADR 0117 R-CORE-1 puts each rule in musicindex-lib. This task writes no Kotlin copy of a rule.

Status: the task can start for the station path. The lib revision stays `c0f36ff`, which the orchestrator accepted on
2026-12-13. The on-demand path waits for the lib gap L10 (open point 1).

## Goal

1. The app reads the relay value feed of a station or a live item. Each payload goes into the lib pairing with its
   audio time.
2. The lib trigger gets each ICY text, each Socket.IO song key and each selected relay track. A completed candidate
   gets a lib decision at its boost moment.
3. The player screen shows the auto-boost heart of a station or a live item: the fill, the amount below the heart,
   and the TalkBack value (ADR 0047 §The signals items 1 to 3, 6 to 8).
4. The app keeps the daily song record in a file, and gives it to the lib decision.

This part pays nothing. Slice 5 adds the payment, the pulse at the send, the red mark and the records that a payment
adds (task writer choice 1).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Auto-boost rules | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At lib `c0f36ff`: `BoostTrigger`, `BoostPairing`, `boostPairingCapacity`, `boostRunningPlayedSeconds`, `autoBoostHeart`, `boostDecide`, `boostOverrideAmount`, `boostSkipText`, `DailySongRecord`, `dailySongIdentity` and `dayKey`. |
| Relay value decoders | reuse | /home/citizen/build/musicindex-lib/ffi/src/relay.rs | `decodeLiveValue`, `decodeMetadataSnapshot`, `relayBlockType`, `relaySongKey`, `SocketIoSongKeys` and `remoteValueTrack`. |
| Station identity | reuse | /home/citizen/build/musicindex-lib/ffi/src/stream.rs | `displayDelayMilliseconds` is in `relay.rs`. `DisplaySession.view()` gives `relayTrack` and `valueEnded`, the selected track for the trigger. |
| Event stream client | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/RelayAdapter.kt | `EventStreamAdapter` runs the display feed now. The value feed is a second instance with its own `RelayEventStreamConfig`. |
| Socket.IO client | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | The `SocketIoAdapter` listener in `startSource` decodes the state now. Add the song key and the value payload to that listener. |
| Playback service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It owns the player events, the ICY texts, `DisplaySession`, the relay start and stop, and the 1-second `playTick`. |
| Main thread center | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | The activity and the service share it on the main thread. It holds the auto-boost model, as it holds `OnDemandPlays`. |
| Atomic file | reuse | app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt | `PlaybackCenter` writes `queue.json` with it. The song record file uses the same class. |
| Boost stores | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsStore.kt | Also `BoostOverrideStore.kt` and `SpendingLimitStore.kt` in the same folder. The model reads the settings, the overrides and the day key from these stores. |
| Player screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt | Add the heart to the button row. |
| Audio clock | new | app/src/main/java/org/rainbrook/rainbrook/player/AudioClock.kt | Searched `PlaybackService.kt`, `player/`, `relay/`, `live/` and `download/`. Each one uses `SystemClock.elapsedRealtime` directly. No clock counts only the time while the player plays. |
| Lib case reader | extend | app/src/test/java/org/rainbrook/rainbrook/boost/BoostOverrideTest.kt | It reads `override-cases.json` through a system property. The new tests read their case files in the same way. |

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0047-boosts.md`: the sections in the first paragraph.
- `~/build/xcode/rainbrook/docs/adr/0038-socket-io-timing-and-auto-boost.md` items 4 to 8,
  `0018-instant-snapshots-and-replay-on-connect.md` and `0024-song-line-is-the-icy-key.md` §The Chapter Change.
- As the example only: `~/build/xcode/rainbrook/Rainbrook/BoostModel.swift` (§Inputs, `stationAmount`, `boost`,
  `stationAutoBoostHeart`), `TrackInfoModel.swift` (`startValueClient`, `handleValue`, `handleSocket` and each call
  of `boost.`), `PlayerView.swift` (`PlayerBoostHeart`) and `Core/DailySongRecord.swift`.
- `~/build/musicindex-lib/ffi/src/boost.rs` and `ffi/src/relay.rs` at lib `c0f36ff`. The case files
  `api/cases/boost/song-record-cases.json` and `relay-client/cases/live-value-cases.json`.
- Task wallet-005: the stores and the model of part 2.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `scripts/build-musicindex-ffi.sh`: add `api/cases/boost/song-record-cases.json` and
  `relay-client/cases/live-value-cases.json` to `case_files`, and name them in the comment at line 10. The
  `lib_revision` does not change. Then run the script.
- `app/build.gradle.kts`: give the two case files to the unit tests as system properties.
- New: `app/src/main/java/org/rainbrook/rainbrook/player/AudioClock.kt`.
- New: `boost/DailySongRecordStore.kt` and `boost/AutoBoostModel.kt`.
- `player/PlaybackCenter.kt`, `PlaybackService.kt`, `ui/PlayerScreen.kt` and `res/values/strings.xml`.
- New: `ui/AutoBoostHeart.kt`, if the heart does not fit in `ui/PlayerScreen.kt`.
- Tests in `app/src/test/java/org/rainbrook/rainbrook/boost/` and `player/`.
- `AGENTS.md`: the case files and the present state of the auto-boost.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.
- The boost settings screens and the override sheet of parts 1 and 2.
- The display path: the shown track lines, the artwork and the ICY sync of `DisplaySession`. This task only reads
  `DisplaySession.view()`.

## What to build

1. **The audio clock.** `AudioClock` gives the seconds that the player played. It adds time only while the player
   plays, from `SystemClock.elapsedRealtime`. A pause stops it, and **Play** continues it (ADR 0047 §The minimum play
   time). The constructor takes the elapsed time source, so a test can give a fake source. The service tells the
   clock each change of `isPlaying`.
2. **The song record file.** `DailySongRecordStore` keeps the file `auto-boost-songs.json` in `filesDir` through
   `AtomicFiles`.
   - `read()` gives `DailySongRecord.read(bytes)`, or `DailySongRecord()` when the file is missing.
   - `write(record)` writes `record.write()` on a background thread, as `PlaybackCenter.save` does.
   - The model reads the file one time when it starts, and writes it again at once, as the iPhone app does.
3. **The model.** `AutoBoostModel` in `boost/` runs on the main thread. `PlaybackCenter` makes it in `initialize`.
   It holds one `BoostTrigger`, one `BoostPairing`, the set of paid blocks, the song record and the selected track.
   - `icyText(text, track)`: set `setStationsAndLiveItems` from the settings, then call `receiveText` with the audio
     clock time. A completed candidate goes to the decision.
   - `selectedTrack(track, valueEnded)`: call `trigger.selectedTrack` with the audio clock time and keep the track.
     A completed candidate goes to the decision (ADR 0024 §The Chapter Change).
   - `payload(payload, audioAt, liveAt)`, `hearPayloads(now)` and `nextAudioTime()` call the lib pairing.
   - `positionJumped()`, `positionLost()`, `streamChanged()` and `sessionEnded()` follow the iPhone functions of the
     same name. `sessionEnded()` also clears the pairing and the paid blocks.
   - **The amount.** Call `boostOverrideAmount` (ADR 0047 §Overrides items 3 and 5). The arguments are:
     - the override list, and `inScope` of the candidate as `permitted`.
     - the release target of the paired payload, `BoostOverrideTarget.Release(feedGuid)`.
     - the station target of the selected station, and the **Boost amount** of the settings.
   - **The decision.** At a completed candidate, call `boostDecide`. A `never` or a `notPermitted` amount gives no
     call, as in the iPhone function `boost`. The arguments are:
     - the amount, the pairing, the paid blocks, and `spendingLimitRecording` of the limit store.
     - the day key, the play time of the candidate, **Minimum play time** and `inScope`.
     - the song record when **Once per song each day** is on, else `null`.
   - Keep the newest decision in the state for the tests. Write it to logcat with its skip reason or its part count.
     Add no record: a paid block and a song identity are added when the payment starts, in slice 5.
   - **The heart.** `stationHeart(reduceMotion)` gives `autoBoostHeart` for the running candidate, as the iPhone
     function `stationAutoBoostHeart` does. With no candidate, it gives the heart with `enabled` false.
   - The model publishes the heart as a `StateFlow`. The service updates it at each input and at each `playTick`.
4. **The relay value feed.** The service starts a value client with the display client of a relay source, and stops
   it with that client. A Socket.IO source has no value client (ADR 0032 rule 7).
   - The config is `RelayEventStreamConfig(event.metadataUrl, event.valueEventsUrl, "remoteValue",
     boostPairingCapacity(), listOf("metadata_not_found"), ...)`. Use the same time limit as the display client.
   - A snapshot goes through `decodeMetadataSnapshot`. An event and a replay go through `decodeLiveValue`. A decode
     error and a `null` result are ignored.
   - Each payload gets `audioAt` = the audio clock time plus `displayDelayMilliseconds(totalBufferedDuration)`, and
     `liveAt` = the elapsed time plus the same delay. The service arms one wait at `nextAudioTime()`, and the wait
     calls `hearPayloads` (ADR 0047 §Manual boost).
5. **The service inputs.** Follow each `boost.` call of `TrackInfoModel.swift`:
   - Each ICY text: update the display first, then give the text and `display.view().relayTrack` to `icyText`.
     When the event is an event query and the source is not selected yet, keep the text. Give it when the relay
     source is selected. A Socket.IO source gives no ICY text to the trigger (ADR 0038 rule 5).
   - Each display update: give `view().relayTrack` and `view().valueEnded` to `selectedTrack`.
   - Each Socket.IO state: `relayBlockType`, `relaySongKey` with the live block switches of the settings, then
     `SocketIoSongKeys.key`. `Give` calls `icyText(key, track)`. `Restart` calls `streamChanged()`, then
     `icyText(key, track)`. Then the value payload goes to `payload` with no audio time. Each Socket.IO status goes to
     `SocketIoSongKeys.status`.
   - Stop, a playback error, a change of the station and a change of the live value address call `sessionEnded()`.
   - A seek in the HLS window calls `positionJumped()`. ADR 0035 §The HLS window item 10 calls `positionLost()`. If
     the service has no code for item 10, report it as an open point. Do not add it in this task.
   - A queue track calls `selectedTrack(null, false)`.
6. **The heart in the player.** The button row of `PlayerScreen` gets the **Boost** heart (ADR 0048 item 39).
   - The fill rises from the bottom by `heart.fill`. The amount shows below the heart when `heart.amount` is not
     `null`.
   - The content description is "Boost". The state description is `heart.accessibilityValue`.
   - With no wallet, the heart is gray (ADR 0047 §The signals item 6). Read the wallet state from the wallet store of
     slice 1.
   - The heart has no tap action in this part (task writer choice 2).
   - Reduce motion is on when the animator duration scale of the system is 0.
   - A queue track shows the heart with no fill and no amount (open point 1).
7. Each label is a string resource. Use the iPhone label text without a change.

## Acceptance criteria

### Mechanical

Each criterion has a test in `app/src/test/`. `scripts/check.sh` runs each test.

1. An audio clock test: the time does not increase during a pause, and continues after **Play**.
2. A store test replays each `record_read` and `record_roundtrip` step of `song-record-cases.json` through
   `DailySongRecordStore` with a fake file folder. A missing file gives an empty record.
3. A model test with a fake clock: the first ICY text gives no candidate and the empty heart. The second text starts
   a candidate. After **Minimum play time**, the heart fill is 1 and the amount is the **Boost amount**. A third text
   gives a `Pay` decision for the payload that the pairing selects by `blockGuid`.
4. A model test: a play time shorter than **Minimum play time** gives the `TooShort` skip. `sessionEnded()` drops the
   candidate, and the next text gives no decision.
5. A model test: a payload with `audioAt` after the clock time is not paired. After `hearPayloads` at that time, it
   is paired.
6. A model test: a station override **Never auto-boost** gives no decision and the empty heart. A release override
   amount gives that amount in the heart.
7. A model test: the decision gets the song record when **Once per song each day** is on, and `null` when it is off.
   No decision adds a paid block or a song identity.
8. A model test: a Socket.IO `Restart` key drops the candidate, and the new key starts no candidate.
9. A value feed test replays the `live` and `metadata` sections of `live-value-cases.json` through the function of
   the service that decodes an update. Each decoded payload reaches the pairing. Put the decode in a function that
   the test can call.
10. `scripts/check.sh` passes.

### Visual

A person must examine these items on the emulator or a phone. Report each item as open until that examination is
complete.

1. Use a station with a relay value feed, with **Auto-boost** on. The heart fills from the bottom during a song, and
   the amount shows below it. The first song after **Play** gives no fill.
2. A pause stops the fill, and **Play** continues it.
3. With **Auto-boost** off, the heart has no fill and no amount.
4. With no wallet, the heart is gray.
5. TalkBack reads "Boost" and the auto-boost value.
6. With the animator duration scale at 0, the fill changes in steps of one quarter.
7. A queue track shows the heart with no fill.
8. The heart is correct in the dark theme and after a rotation.

## Open Points

1. Lib gap L10: lib has no function that reads the value of an on-demand track. The iPhone app reads
   `GET /v1/feeds/{feed_guid}/tracks/{track_guid}?include=payment_routes` and makes a `RelayTrackPlay` in Swift
   (`MusicIndexAPI.swift`, `valuePlay`). The lib FFI at `c0f36ff` has `onDemandPayload` and `payableDestination`,
   but no request and no decoder for `payment_routes`. The on-demand heart needs `hasValue` from that read.

   Task writer recommendation: the on-demand heart and decision become part 4 of slice 4, after L10 is in a gated lib
   revision. The play count is in the app now (`OnDemandPlays`).
2. Inference: the Android player has no item for ADR 0035 §The HLS window item 10 (a new item after a long pause).
   The implementer confirms this in §Result.

## Choices

1. Task writer choice: this part pays nothing. At the boost moment, the model keeps the lib decision and writes it
   to logcat. The heart pulse, the red mark, the status text and the records of a started payment come with the
   payment in slice 5. The orchestrator can change this choice.
2. Task writer choice: the heart has no tap action until slice 5. ADR 0048 item 39 says that **Boost** opens the
   boost sheet, and the sheet is in slice 5.

## Checks

- Start the gate with this command, from the repository root:

  ```sh
  MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh > build/gate/wallet6-codex.log 2>&1
  ```

- Stop Gradle with `./gradlew --stop` after each gate. Do not start two builds at the same time.
- Put logs and other temporary files in `build/`, not in `/tmp`. Remove the temporary files that you made at the
  end.
- Do not start an emulator.

## Report

Write §Result: the changed files, the result of each mechanical criterion, and the test count before and after. Do
not commit. Leave each change in the working tree. The main session reads the diff and makes the commit.

## Result

Implemented on 2026-12-13. The changes remain in the working tree. No commit was made.

The station and live item paths use the lib trigger, pairing, decisions and heart.
The service runs a second relay value client and supplies the Socket.IO song keys.
The audio clock stops during a pause. The song record uses an atomic file write on a background thread.
The player shows the heart, amount and TalkBack value. The heart uses the wallet state of the activity.

The model sends no payment. A decision adds no paid block or song identity.
The binding revision remains `c0f36fff42dc519e0c2d27c86d78ab7274c0ea32`.
The binding script ran and regenerated the excluded files in `vendor/musicindex-ffi/`.

### Mechanical criteria

| Criterion | Result |
| --- | --- |
| 1 | Passed. The clock test checks a pause, continued play and two playing inputs with the same value. |
| 2 | Passed. The store tests replay all three `record_read` steps and the `record_roundtrip` step. A missing file gives an empty record. |
| 3 | Passed. The model test checks the first text, the threshold, the amount and the selected `blockGuid`. |
| 4 | Passed. A short play gives `TooShort`. The session end drops the candidate. The next text gives no new decision. |
| 5 | Open as written. The pinned lib pairs a payload at arrival, before its audio time. The test checks the waiting deadline and `hearPayloads`. |
| 6 | Passed. A station **Never auto-boost** override gives no decision, fill or amount. A release override supplies its amount. |
| 7 | Passed. A stored song gives `SongPaidToday` only with the setting on. Two `Pay` decisions add no record. |
| 8 | Passed. A Socket.IO Restart drops the candidate. Its first key gives no candidate or decision. |
| 9 | Passed. The decoder test replays 39 live cases as events and replays, plus six metadata cases. Each decoded payload enters the pairing. |
| 10 | Passed. `scripts/check.sh` returned exit 0. The build, tests, lint, ADR links and entity tokens passed. |

The reports before the changes listed 330 tests. No baseline gate ran before the changes.
The test count increased from 330 to 345. All 345 tests passed, with no failures, errors or skips.

The first gate reported one test failure: the assertion compared the `TooShort` companion with a `TooShort` value.
The assertion compares `TooShort(10)` with the returned value.
The gate passed after this correction and after the service dispatch used the tested model function.
`./gradlew --stop` ran after each gate. Temporary task logs were removed.

### Open points and visual criteria

Criterion 5 conflicts with Rainbrook ADR 0047 §Manual boost and the pinned lib code.
That section states that pairing does not wait. `BoostPairing.receive` stores a payload at arrival.
`BoostPairing.payload` can select that payload before `hear`. The audio deadline changes the heard state.

No Kotlin pairing rule was added. The criterion needs correction.

Open point 2 is confirmed. The Android HLS code has no path that replaces the item after a long pause.
The model has `positionLost()`, but the service has no corresponding input. This task adds no replacement path.

Open point 1 remains: lib gap L10 prevents the on-demand value read. A queue track shows the empty heart.
The heart has no tap handler, as choice 2 specifies.

The run started no emulator. The section "Emulator walk in the main session" gives the emulator results.

### Check in the main session

Main session correction, 2026-12-13: mechanical criterion 5 was not correct. ADR 0047 §Manual boost says that the
pairing of a payload to a track does not wait. The lib pairing at `c0f36ff` keeps a payload when it arrives, and
`hearPayloads` changes only the heard state. The test `waitingPayloadKeepsDeadlineUntilAudioIsHeard` checks the
lib behavior. The criterion is met in that form.

The main session ran the gate on the gate copy: exit 0, 345 tests, 0 failures and 0 errors.

The main session read the diff and found these differences from the iPhone app. Each one is open for a later part:

- Before a source is selected, the service keeps each ICY text. A station with no relay event never selects a
  source, so its texts do not go to the trigger. The iPhone app gives them to the trigger. With no relay, no payload
  exists, so no payment can occur. Only the heart reason differs.
- A Socket.IO repeat compares the full state. ADR 0032 rule 10 compares the value identities when both states have
  one. A changed field with the same identity gives the same song key, so `SocketIoSongKeys` gives no new candidate.

### Changed files

- `AGENTS.md`
- `scripts/build-musicindex-ffi.sh`
- `app/build.gradle.kts`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/AudioClock.kt`
- `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/boost/DailySongRecordStore.kt`
- `app/src/main/java/org/rainbrook/rainbrook/boost/RelayValueUpdate.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/player/AudioClockTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/boost/DailySongRecordStoreTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/boost/RelayValueUpdateTest.kt`
- `docs/tasks/wallet-task-006.md` (§Result only)

### Emulator walk in the main session

The main session examined the gate APK of a76c7b0 on the emulator on 2026-12-13. The station was
**HeyCitizen Test Radio**, with its real relay. The emulator had network. The wallet was the test NWC text.

- Visual criteria 1, 2, 3, 4, 6, 7 and 8 are shown on the emulator.
- Visual criterion 5 is partly shown. The UI Automator dump gives the label "Boost", but it does not include the
  state description. A person with TalkBack must examine the value.
- Logcat gave `Boost decision: 3 parts` at the end of a song that played for more than 60 seconds.
- In landscape, the heart is below the screen edge until the player scrolls.

A person must still examine the criteria on a phone. The shots and the log lines are in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet6-shots/`.
