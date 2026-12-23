# Corrections Task 001: The Player, The Stations And The Downloads

Owner: Rainbrook ADR 0058 items 10 and 11, Rainbrook ADR 0035, musicindex ADR 0150 and ADR 0008 R-LIVE-3 item 7.

Source: a message from the orchestrator session on 2026-12-22, items 5, 6, 7, 8, 12 and 18 of the audit.

Status: complete on 2026-12-22.

## Files

- Read: the owner records in `~/build/xcode/rainbrook/docs/adr/` and `~/build/musicindex/docs/adr/`. Read
  `~/build/xcode/rainbrook/Rainbrook/` for the example behavior.
- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `PlaybackService.kt`, `player/`, `relay/`, `download/`,
  `station/`, `ui/LiveRoot.kt`, `ui/StationEditorScreen.kt` and the class `StationListBinding` in
  `search/ListRunner.kt`. Also change the tests of these files.
- Do not change other files. A different delegate changes the Library and the pages.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Audio clock | reuse | app/src/main/java/org/rainbrook/rainbrook/player/AudioClock.kt | It counts only the playing time. |
| Source order | extend | app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt | The cued item must use it before the first play. |
| Live value order | extend | app/src/main/java/org/rainbrook/rainbrook/relay/LiveValueOrder.kt | It gives the wait before a change. |
| Queue player | extend | app/src/main/java/org/rainbrook/rainbrook/player/QueuePlayer.kt | It receives the commands of the lock screen. |

## Design

1. **A deleted station stops.** `PlaybackService` observes `StationsModel.shared.views`. When the loaded item is a
   station that the list does not contain, the service stops the player and removes the item. The undo gives back
   the station, but it does not start the playback (ADR 0058 item 10).
2. **An edit starts the relay again.** When the live value address of the loaded station changes in the list, the
   service gives the loaded item the new value with `replaceMediaItem`, without a break in the audio. The present
   comparison of `stationKey` then starts the relay again (ADR 0058 item 11). An edit of the name also updates the
   station name of the item. A new stream address applies at the next play.
3. **Pause of an Icecast station.** `QueuePlayer.pause()` and `setPlayWhenReady(false)` stop the stream when the
   source is an Icecast station (ADR 0035 §The lock screen). A subsequent play connects again.
4. **The display waits use the audio clock.** The timers of `updateDisplay` stop in a pause, continue when the audio
   plays, and move by the distance of an HLS seek (ADR 0035 §The display after a seek items 4 and 5). Put the
   calculation in one small class in `player/` with a unit test. Examine the iPhone code for the condition before
   the first audio, and do the same.
5. **The lost position.** After `ERROR_CODE_BEHIND_LIVE_WINDOW`, the service calls `boost.positionLost()` (ADR 0035
   §The HLS window item 10).
6. **The cued item.** A cued and paused queue item also uses the source order (musicindex ADR 0150 R-SOURCEORDER-2).
   A failure of its first source loads the next source and stays paused. The wait of 15 seconds for the first audio
   starts only when the listener plays the item.
7. **The wait before a change of the live value.** A `CHANGE` after `RelayStatus.Waiting` uses the backoff time of
   that status, not 0 (R-LIVEORDER-1 item 3).
8. **The types of a download.** A download uses only the candidates that `playableCandidates` keeps (R-SOURCEORDER-1
   item 3 and R-SOURCEORDER-2 item 5).
9. **Open of the station list.** Do ADR 0008 R-LIVE-3 item 7 of this repository: send `StationEvent.Open` again in
   the conditions that it gives. `StationListBinding.isClosed` gives true for `StationEvent.Close`, so the runner
   cancels the pending requests.
10. **The error of the station editor.** Put the error text above the first field. When an error occurs, scroll it
    into view, so that the keyboard cannot hide it. Do not change the text.

## Acceptance Criteria

Mechanical, each with a unit test or a Robolectric test at the layer that owns the rule:

1. The removal of the loaded station gives a stop. A changed live value gives a relay restart with no new stream.
2. The pause of an Icecast source calls `stop`. The pause of a track or of an HLS station calls `pause`.
3. A display wait does not end in a pause, and it ends after the remaining play time.
4. A failure of the first source of a paused item gives the second source and no play request.
5. `Waiting(4u)` as the third failure gives `CHANGE` with a wait of 4000 ms.
6. A download with an undecodable first type starts with the first type that the app can play.
7. The station list gets `Open` again in each condition of R-LIVE-3 item 7, and `Close` cancels a pending request.
8. The error of the station editor is before the first field in the semantics tree.

When a rule is in a private method of `PlaybackService`, move the decision to a small function or class that a test
can reach. Do not add a test that only repeats the code.

Visual: the error of the station editor shows with the keyboard open. The main session does this check.
