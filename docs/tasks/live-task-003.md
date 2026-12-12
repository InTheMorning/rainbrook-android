# Task live-003: The Live Value Of A Station From A Feed And Of A Live Row

Date: 2026-12-11. Source: the orchestrator session, parity step 4, work item 5. Do this task after
[live-002](live-task-002.md).

Owners: [ADR 0008](../adr/0008-the-live-tab-has-three-segments-and-stations-from-a-feed.md) R-LIVE-4 item 2.
Rainbrook ADR 0032 items 13 to 15 and rules 3, 4, 7, 8 and 9 (`~/build/xcode/rainbrook/docs/adr/`). musicindex
ADR 0117 R-CORE-1: write no Kotlin rule that the crate owns. musicindex ADR 0121 R-IO-1: the app does the network
calls and the timers.

musicindex-lib `b9ca06b` (relay task 005) moved the Swift rules of `LiveItemEvent` and `LiveSourceSelection` into the
crate. The binding gives `planLiveItem`, `resolveLiveItemDocument`, `liveItemEvent` and `decideLiveSource`, with
`LiveItemPlan`, `LiveItemEvent` and `LiveSource`. The main session moved the pin to that revision before this task.

The example is the iPhone app at `~/build/xcode/rainbrook`. Read `Rainbrook/TrackInfoModel.swift`:
`resolveLiveValue` (about line 268), `startRelay` (about line 405), `probeSource` (about line 471), `handleSocket`
(about line 658) and `updateLines` (about line 925). Read `Rainbrook/Core/LiveItemEvent.swift` line 39 for the
document fetch. Do not copy the boost parts, the value client, `isSameState` or the song keys. The app has no boost.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Station media item | extend | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | Add the live value tags to the extras of a station item and of a live row item. |
| Relay transport | extend | app/src/main/java/org/rainbrook/rainbrook/relay/RelayTransport.kt | `HttpResult` gets the URL after the redirects, for `resolveLiveItemDocument`. |
| URL connection transport | extend | app/src/main/java/org/rainbrook/rainbrook/relay/HttpUrlConnectionTransport.kt | It fills the new URL field from the connection. |
| Socket.IO adapter | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/RelayAdapter.kt | `SocketIoAdapter` runs `RelaySocketIoEventClient`. No code starts it now. |
| Event stream adapter | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/RelayAdapter.kt | `EventStreamAdapter` stays the relay source. |
| Playback service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `startRelay` and `stopRelay` get the live value and the source selection. |
| Live value source | new | app/src/main/java/org/rainbrook/rainbrook/relay/LiveValueSource.kt | Searched app/src/main and the binding on 2026-12-11. The app has no caller of `planLiveItem` or `decideLiveSource`. |

## Goal

1. A station from a feed and a row of **Music** or **Podcasts** get the relay event of their live value, when the
   crate gives one.
2. The source of that event is the relay or Socket.IO, as the crate selects it.
3. A Socket.IO source shows the track of the Socket.IO state on the screen, in the notification and on the lock
   screen.

## Design

### The media item

- Add two extras: `LIVE_VALUE_URIS` and `LIVE_VALUE_PROTOCOLS`, each a `ArrayList<String>` in feed sequence.
  `stationMediaItem` fills them from `StationPlay.liveValues`. `liveRowMediaItem` fills them from
  `LiveTabRow.liveValues`. Do not put an empty list in the extras.
- Add `stationLiveValues(item: MediaItem): List<LiveValueTag>`. It gives an empty list when the extras are missing or
  when the two lists have a different length. It does no other check.

### The transport

- `HttpResult` gets `val url: String? = null`. `HttpUrlConnectionTransport.get` and `post` set it to
  `connection.url.toString()` after the response.

### `relay/LiveValueSource.kt`

One small class with a `RelayTransport` and an executor, so that a test can give fakes. It has two blocking
functions, which the service calls on a background thread:

- `resolve(values: List<LiveValueTag>): LiveItemEvent?`
  - `planLiveItem(values)`: `None` gives null. `Event` gives its value.
  - `Document(url, fallback)`: GET of `url` with the accept `application/json` and a timeout of 10 seconds. Give
    `resolveLiveItemDocument(status, body, response.url ?: url, fallback)` the answer. An `IOException` or a status
    that is not in `0..65535` gives the fallback, as Swift `resolve(document:fallback:fetcher:)` does.
- `decide(event: RelayEvent): LiveSource`
  - GET of `event.displayUrl` with a timeout of 10 seconds. Give `decideLiveSource(status, body)` the answer.
  - An `IOException` gives `decideLiveSource(null, null)`.

### The service

Keep the existing path of a typed station. Change `startRelay` as follows:

1. The display session starts with the event of `trackInfo`, as now, or with no event.
2. When `stationLiveValues(station)` is not empty, the service ignores `trackInfo` and gives the values to
   `LiveValueSource.resolve` on a background thread. The result goes back to the main thread. If the display
   session changed in the meantime, drop the result. Else send `DisplayEvent.EventChanged(value?.event)` to the
   display session, and continue with step 3 when the value is not null.
3. The source (ADR 0032 items 13 to 15 and rule 3):
   - The source of the `LiveItemEvent`, when it has one.
   - Else, for the form `EventQuery`, the result of `LiveValueSource.decide` on a background thread. Drop the
     result when the display session changed.
   - Else the relay.
   A typed station has no `LiveItemEvent`, so its event goes through the same choice: an `EventQuery` event gets the
   probe.
4. The relay source starts the `EventStreamAdapter` as now.
5. The Socket.IO source starts a `SocketIoAdapter` with
   `RelaySocketIoEventClient(RelaySocketIoConfig(event.socketIoPollingUrl, "/event", "remoteValue"))`, as Swift
   does (rule 7). If the constructor throws `RelayException`, start no client.
6. A Socket.IO `RelayUpdate.Event` gives `remoteValueTrack(data)`. A null result keeps the shown track (rule 8).
   Else the service keeps it as the Socket.IO track. A `Status` update goes to the log only.
7. For a Socket.IO source, the shown lines are `trackLinesSelect(socketTrack, icyTrack)` (rule 9). `icyTrack` is
   `icyTitleParse(lastIcyText)` when `display.view().hasIcy` is true, else null. Keep the last ICY text in the
   service for this. Each ICY text and each Socket.IO track calls this step. Give the lines to `showTrack` as a
   `ShownTrack`. The artwork address of `RelayArtwork.Url` is its URL. The address of `RelayArtwork.Relay` is
   `relayArtworkUrl(event, sha256)`. For the relay source, the lines stay `display.view().shown`.
8. `stopRelay` stops the Socket.IO adapter, clears the Socket.IO track, the last ICY text and the source, and makes
   the results of a running resolve or decide invalid. The source holds until playback stops or the event changes
   (rule 4).

Do not add a Kotlin rule for the live value, the source or the lines. Each choice above calls the crate.

## Files

- Read: the files of the Base components table, `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`
  (search for `planLiveItem`, `LiveItemPlan`, `RelaySocketIoConfig`, `remoteValueTrack`, `trackLinesSelect` and
  `icyTitleParse`), and the Swift files above.
- Change: the files of the Base components table, and the tests below.
- Do not change `AGENTS.md`, `docs/adr/` or `docs/README.md`. The main session changes them.

## Checks

Mechanical:

1. `StationMediaItemTest`: a station item and a live row item keep their live value tags in sequence. An item with
   no tags gives an empty list.
2. `LiveValueSourceTest` with a fake `RelayTransport`:
   - a `socket.io` value gives an event and makes no request;
   - a `musicindex` value with a 200 document gives the event of the document, and the request uses the document
     URL;
   - a 404 with `{"error":"event_not_found"}` gives null;
   - an `IOException` gives the fallback;
   - `decide` with a JSON body gives `Relay`, with an HTML body gives `SocketIo`, and with an `IOException` gives
     `Relay`.
   Take the URIs and the bodies from `~/build/musicindex-lib/relay-client/cases/live-item-cases.json`, so that the
   test agrees with the crate cases.
3. `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh` exits 0.
4. `git grep -n "isSameState\|event_not_found" app/src/main` gives no line.

Visual, for a person with an Android phone or the emulator:

1. A station from a feed with a live value shows the lines of the relay or of Socket.IO.
2. A row of **Music** or **Podcasts** with a live value shows the same lines.

## Rules For The Delegate

- Write prose in Simplified Technical English. Read `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree and report it.
- Do not make an architecture decision. If the design does not fit the code, stop and report.
- Write the result below: what changed, the checks and their output, and each difference from Swift.

## Result

Implemented on 2026-12-11. No commit was made.

- Extended `MediaItems.kt` to keep live value tags in feed sequence for stations and live rows.
- Extended `HttpResult` and `HttpUrlConnectionTransport` to give the response URL after redirects.
- Added `LiveValueSource` for blocking document reads and source probes. The crate selects each event and source.
- Extended `PlaybackService` to resolve live values and start the selected relay or Socket.IO adapter.
- The service drops late results after the display session changes. Stop clears the source, Socket.IO track, and ICY text.
- Socket.IO tracks and ICY text use the crate line selection. Media3 metadata supplies the screen, notification, and lock screen.
- Reused `EventStreamAdapter` and `SocketIoAdapter` without changes.
- Added tests for tag sequence, missing extras, document reads, redirects, fallback, and source selection.

Differences from Swift:

- Android uses executors and main-thread callbacks. Session identity checks discard late results. Swift uses task cancellation.
- Android publishes the selected lines through Media3 metadata.
- As specified, this change excludes boosts, the value client, repeated-state checks, and song keys.
- Source probes and document reads use the specified 10-second timeout.
- Tests use URIs and document bodies from `relay-client/cases/live-item-cases.json` at musicindex-lib `b9ca06b`.
  The HTML probe body tests one more response.

Checks:

- `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`: exit 0.

- Gate output: `BUILD SUCCESSFUL in 1m 32s` and `==> All checks passed`.

- Unit test reports: 221 tests, 0 failures, 0 errors, 0 skipped.

- `StationMediaItemTest`: 6 tests. `LiveValueSourceTest`: 6 tests. `HttpUrlConnectionTransportTest`: 5 tests.

- `check_base_components.py`: exit 0, no output.

- `git grep -n "isSameState\|event_not_found" app/src/main`: no lines, exit 1, as expected.
- `git diff --check`: no output, exit 0.
- The two visual checks stay open for a person with a phone or an emulator.
