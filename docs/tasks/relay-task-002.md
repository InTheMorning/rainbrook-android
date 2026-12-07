# Task relay-002: Show The Relay Display On The Screen And On The Lock Screen

Date: 2026-12-06. Source: the brief `research_notes/client-apps/relay-events-move-brief.md` in
`~/build/musicindex-research` (Step 3 item 3), and the orchestrator message of 2026-12-06. Owner of the API form:
musicindex ADR 0121. Example app: `~/build/xcode/rainbrook/Rainbrook/TrackInfoModel.swift`.

## Goal

While the stream plays, the app shows the artist, the title and the artwork of the relay display. The screen
shows them, and the lock screen shows them through the Media3 metadata of the session. The crate decodes each
payload (`decodeTrackDisplay`). No Kotlin code parses a payload.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not parse a relay payload in Kotlin. Do not read JSON or SSE fields. Give the bytes to `decodeTrackDisplay`.
- Do not change `scripts/`, `vendor/` or the files of the package `relay` that exist (`RelayTransport.kt`,
  `LineReader.kt`, `HttpUrlConnectionTransport.kt`, `RelayAdapter.kt`).
- Add no new library to `gradle/libs.versions.toml`.
- Stop and report if the binding API does not permit an item of this task. Do not make an architecture decision.

## Files To Read

- `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` (run `scripts/build-musicindex-ffi.sh`
  first if the folder is missing): `parseRelayEvent`, `RelayEvent`, `decodeTrackDisplay`, `RelayTrackDisplay`,
  `RelayArtwork`, `relayArtworkUrl`, `displayDelayMilliseconds`, `RelayUpdate`, `RelayServerSentEvent`,
  `RelayStatus`, `RelayStopReason`, `RelayEventStreamConfig`.
- `app/src/main/java/org/rainbrook/rainbrook/relay/RelayAdapter.kt`: `EventStreamAdapter` and its listener.
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`, `MainActivity.kt`, `Station.kt`.
- `~/build/xcode/rainbrook/Rainbrook/TrackInfoModel.swift` lines 330 to 530: `startRelay` and `handle(_:)`.
- `~/build/xcode/rainbrook/Rainbrook/Core/LoadedAudio.swift` and `RadioPlayer.swift` `bufferedAheadSeconds`.

## Files To Change

1. `Station.kt`: add `const val RELAY_ADDRESS = "https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w"`.
2. New `app/src/main/java/org/rainbrook/rainbrook/relay/TrackDisplayModel.kt`. Pure Kotlin. No Android class, so
   that a JVM test can run it. It receives each `RelayUpdate` and gives the shown track:
   - `data class ShownTrack(val artist: String, val title: String, val artworkUrl: String?)`.
   - The constructor takes the `RelayEvent`, a function `bufferedAheadSeconds: () -> Double`, a function
     `schedule: (delayMilliseconds: Long, action: () -> Unit) -> Cancelable` (a small fun interface with
     `cancel()`), and a function `show: (ShownTrack?) -> Unit`.
   - `Snapshot(bytes)`: `decodeTrackDisplay(bytes)`. Cancel each pending apply. Show the result at once. A `null`
     result shows `null`.
   - `Event(event)`: `decodeTrackDisplay(event.data.toByteArray(UTF_8))`. Delay = `displayDelayMilliseconds(
     bufferedAheadSeconds())`. Schedule the show of the result after the delay. Keep each pending apply until it
     runs. A subsequent event does not cancel an earlier one (Swift `schedule(track, after:)`).
   - `Replay`: no change. The app has no ICY sync list (Swift: a replay goes only into that list).
   - `Status(Waiting)` and `Status(Stopped(NotFound))` and `Status(Stopped(NotReserved))`: cancel each pending apply
     and show `null`. Other statuses: no change.
   - `RelayException.InvalidPayload`, or any exception of the decode: ignore the update.
   - Artwork: `RelayArtwork.Relay` gives `relayArtworkUrl(event, sha256)`. `RelayArtwork.Url` gives its `url`.
     `null` gives `null`.
   - `close()`: cancel each pending apply.
3. `PlaybackService.kt`: run the display feed in the service, so that the lock screen gets it when the app is not on
   the screen.
   - A `Player.Listener` on the player. When `playWhenReady` is true and the player has a media item, start one
     `EventStreamAdapter` if none runs. When `playWhenReady` is false or the player has no media item, stop it
     (`adapter.stop()`, `model.close()`).
   - The config: `RelayEventStreamConfig(event.displayUrl, event.displayEventsUrl, "display", 0uL, emptyList(),
     35u)`. `event = parseRelayEvent(Station.RELAY_ADDRESS)`. The client is `RelayEventStreamClient(config)`. Close
     it after the adapter stops.
   - The adapter listener runs on the serial thread of the adapter. Post each update to the main thread
     (`Handler(Looper.getMainLooper())`) before the model gets it. The model, the schedule and the show run on the
     main thread. `schedule` uses `Handler.postDelayed`.
   - `bufferedAheadSeconds` = `player.totalBufferedDuration / 1000.0`.
   - `show(track)`: replace the metadata of the current media item with `player.replaceMediaItem(index,
     item.buildUpon().setMediaMetadata(...).build())`. With a track: title = track title, artist = track artist,
     `setArtworkUri(Uri.parse(url))` when the URL is not null, and the extras `Bundle` key
     `PlaybackService.EXTRA_RELAY_TRACK` = true. With `null`: title = `R.string.station_name`, artist =
     `R.string.app_name`, no artwork, no extras. These are the values that `MainActivity` sets now.
   - Stop the adapter and close the model and the client in `onDestroy`.
4. `MainActivity.kt`: the screen shows the shown track.
   - Read `player.mediaMetadata` in `update(player)`. When its extras have `EXTRA_RELAY_TRACK` = true, keep a
     `ShownTrack` from the title, the artist and the artwork URI. Else keep `null`.
   - `PlayerScreen` gets a `track: ShownTrack?` parameter. With a track, show between the state text and the button:
     the artwork (square, 240 dp maximum width, no content description because the text gives the same data), the
     title (`titleLarge`), and the artist (`bodyLarge`). Each text has `textAlign = Center` and a maximum of two
     lines with an ellipsis. With `null`, show none of them.
   - Load the artwork bitmap with `androidx.media3.datasource.DataSourceBitmapLoader(context).loadBitmap(uri)`. It
     is in `media3-datasource`, which `media3-exoplayer` already gives. Use `produceState` keyed by the URI. A
     failed load shows no artwork.
   - Update the preview with a sample track.

## Checks

- `scripts/check.sh < /dev/null` passes, with lint.
- `grep -rnE "JSONObject|org\.json|kotlinx\.serialization|\"data:|\"event:|split\(\":\"\)" app/src/main` finds
  nothing.

## Tests

New `app/src/test/java/org/rainbrook/rainbrook/relay/TrackDisplayModelTest.kt`. It runs the real binding (host
library) with a manual schedule. Make the payload bytes from the case file of the crate:
`git -C ~/build/musicindex-lib show d1732ec:` plus the path of the display decode cases (find it with
`git -C ~/build/musicindex-lib grep -l decode_track_display d1732ec`). The test gives the case text to the model as
bytes. It does not parse it.

1. A snapshot shows its track at once, with the artist and the title of the case.
2. An event with `bufferedAheadSeconds` = 2.5 schedules one apply with delay 2500. The show occurs when that apply
   runs, not before.
3. A relay artwork gives the URL of `relayArtworkUrl`. A URL artwork gives its URL.
4. `Waiting` cancels a pending apply and shows `null`.
5. `Stopped(NotFound)` shows `null`.
6. An invalid payload gives no show.
7. A replay gives no show.

## Acceptance Criteria

Mechanical:

1. `TrackDisplayModelTest` passes with the real host library.
2. No file in `app/src/main` parses a relay payload. The review of the diff checks this item.
3. `scripts/check.sh` passes, with lint.

Visual (a person checks them on the host emulator):

1. While the stream plays, the screen shows the artwork, the title and the artist of the relay display.
2. The lock screen and the media notification show the same title, artist and artwork.
3. After the next track change of the relay, both change after the display delay.

Result: the operator completed the three checks on the host emulator on 2026-12-07, with the debug APK of commit
98123bd. Each check passed.

## Operator Choices

- The display feed runs in `PlaybackService`, not in the screen. So the lock screen keeps the track when the
  screen is not visible. The screen reads the Media3 metadata.
- The replay count is 0. The app has no ICY sync list, and Rainbrook sends a replay only into that list.
- The feed runs only while the player is in `STATE_BUFFERING` or `STATE_READY`, with a play request and a media
  item. `Player.stop()` keeps the play request, so the play request alone does not stop the feed (review finding
  of 2026-12-06).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Display payload decoder | reuse | `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` | `decodeTrackDisplay` of musicindex-lib d1732ec. |
| Relay event stream runner | reuse | `app/src/main/java/org/rainbrook/rainbrook/relay/RelayAdapter.kt` | `EventStreamAdapter` from task relay-001. |
| Bitmap loader | reuse | `/home/citizen/.gradle/caches/modules-2/files-2.1/androidx.media3/media3-datasource/1.11.1` | `DataSourceBitmapLoader` of Media3. The session uses the same loader for the notification. |
| Track display model | new | `app/src/main/java/org/rainbrook/rainbrook/relay/TrackDisplayModel.kt` | Searched this repository and `~/build/musicindex-lib`. The crate decodes. The timed apply and the status rules are app duties (Swift `TrackInfoModel`). |
