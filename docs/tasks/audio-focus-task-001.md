# Audio Focus Task 001: A Call During The Connection

- Owner: Rainbrook ADR 0021 §The chime and musicindex ADR 0150 R-SOURCEORDER-2.
- Request: the background playback check of 2026-12-26 from the orchestrator session.
- Operator choice: none. Each item is a defect correction.
- Status: done.

## The Defects

Media3 keeps `playWhenReady` true during a short loss of the audio focus, for example a call.
It then sets `playbackSuppressionReason`. The service did not read that value. Emulator, API 37, commit f8bec67:

1. The network stops, the player connects again, and a call starts. The chime continues to play during the call.
2. A call starts before the first audio of a station. The stream becomes ready.
   After 15 seconds, the item fails with "no audio in 15 s". After the call, playback does not continue.

## Goal

While the player has a suppression reason, the chime does not play and the no-audio wait does not run.
When the reason ends, the two rules apply again as before.

## Files to change

- `app/src/main/java/org/rainbrook/rainbrook/player/Chime.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/SourceOrder.kt`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`
- `ChimeTest.kt` and `SourceOrderTest.kt` in `app/src/test/java/org/rainbrook/rainbrook/player/`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Chime rule | extend | app/src/main/java/org/rainbrook/rainbrook/player/Chime.kt | `chimeShouldPlay` gets the suppression value. |
| No-audio wait | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `waitForAudio` owns the wait. |

## Steps

1. `chimeShouldPlay` gets a parameter `suppressed: Boolean` with no default. A suppressed player gives false.
   `updateChime` gives `engine.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE`.
   `onEvents` already calls `updateChime` after each player event.
2. Put the condition of `waitForAudio` that reads only player values in one function `audioWaitNeeded` in
   `SourceOrder.kt`. Its parameters are `playWhenReady`, `isPlaying`, `playedPhase` and `suppressed`. The timer
   also uses it.
3. The player listener of the service gets `onPlaybackSuppressionReasonChanged`. With a reason, it calls
   `cancelNoAudioWait()`. With no reason, it calls `startSourceOrder()` when `playWhenReady` is true, `playedPhase`
   is false and the state is not `STATE_IDLE`. The wait then starts again with the full time.

## Acceptance criteria

Mechanical:

1. `chimeShouldPlay` gives false for each state when the player is suppressed (`ChimeTest`).
2. `audioWaitNeeded` gives false when the player is suppressed, plays, is paused or played before (`SourceOrderTest`).
3. `scripts/check.sh` passes.

Emulator, by the main session:

1. With a call during a reconnect, the chime stops. After the call, it can play again.
2. With a call of 25 seconds before the first audio, the station does not fail. After the call, it plays.

## Result

- The gate passed on 2026-12-26.
- Emulator, API 37, release APK: the chime stopped during the call and started again after it.
- Emulator, API 37, release APK: the station did not fail during the call. It played after the call.
