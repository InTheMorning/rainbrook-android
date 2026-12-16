# Task limits-001: The Pause Limit And The Drop Limits From The Lib Model

Date: 2026-12-16. Source: part C of the orchestrator brief
`~/build/musicindex-research/research_notes/performance/pause-and-offline-limits-brief.md` (research `4510d0d`).
The owner of the rules is Rainbrook ADR 0053 (`~/build/xcode/rainbrook/docs/adr/0053-a-pause-limit-and-an-offline-drop-limit.md`).
Rainbrook for Android follows that record (ADR 0053 §The place of the logic item 4). This task writes no ADR.

## The Drop Today

The main session measured the HEAD build `5a7b3b5` on the emulator on 2026-12-16 (HeyCitizen Test Radio, HLS). The
walk turned off Wi-Fi and mobile data and stopped the proxy.

- The audio played from the buffer for about 34 s. Then Media3 stopped with
  `ERROR_CODE_IO_NETWORK_CONNECTION_FAILED` (`HttpDataSourceException`, "unexpected end of stream"). The playback
  log has "Item failed" and "Status change: idle".
- The player stayed in the error state during 6 min with no network and 90 s after the network came back. It did not
  continue by itself.
- The app has no chime, no stall budget, no start-phase limit and no network callback for playback. `ExoPlayer` uses
  the default `LoadControl` and the default load error policy (`PlaybackService.kt` `onCreate`).
- During a pause, the paused HLS item and both relay clients stay open. The relay rule in `onEvents` keeps them open
  in `STATE_READY` and `STATE_BUFFERING`.

## Goal

Use the lib model `PlaybackLimits` of musicindex-lib `1e81297` (UniFFI binding, `uniffi.musicindex_ffi`). The main
session already set the pin in `scripts/build-musicindex-ffi.sh`, `scripts/fdroid/org.musicindex.rainbrook.yml` and
`AGENTS.md`, and built the binding into `vendor/musicindex-ffi/`. Read the binding types `PlaybackLimits`,
`LimitsEvent`, `LimitsAction`, `LimitsView` and `LimitsPhase`, and `PlaybackState.Released`.

Make these changes:

1. **A driver class.** Add `app/src/main/java/org/rainbrook/rainbrook/player/LimitsDriver.kt`. Use
   `PlayTickGate.kt` as the example. That class gets its functions in the constructor. Thus a JVM test can run it with
   no service. The constructor gets:
   - `now: () -> Double`, the clock in seconds. The service gives `SystemClock.elapsedRealtime() / 1000.0`.
   - `post: (Runnable, Long) -> Unit` and `remove: (Runnable) -> Unit`, for the timer.
   - `release: () -> Unit`, for `ReleaseAtPauseLimit`.
   - `fail: (String) -> Unit`, for `StopAtDropLimit` and `FailAtStallBudget`.
   - `pathSatisfied: () -> Boolean`, for `Second`.

   The driver keeps one `PlaybackLimits`. Each public function sends one `LimitsEvent` with `at = now()`, does the
   actions in the order that `update` gives them, and then arms one timer at `view().nextDeadline`. It removes the
   old timer first. When the timer fires, the driver sends `Time`. The driver has a public `time()` function that
   sends `Time`.

   During a drop (`view().phase == LimitsPhase.DROP`), the driver also runs a timer each second that sends
   `Second(at, pathSatisfied())`. It stops that timer when the phase is not `DROP`. No timer runs when no deadline
   and no drop are present.

   The driver ignores `StartChime` and `StopChime`, because the app has no chime. Write a one-line comment that says
   this and names ADR 0053.

2. **The events from the service.** In `PlaybackService.kt`, build the driver in `onCreate` with the main handler.
   Send these events:
   - `Pause`: `onPlayWhenReadyChanged(false)` with an item, when the change is not from an action of the driver.
   - `Play`: `onPlayWhenReadyChanged(true)`.
   - `Stop`: the change to `STATE_IDLE` from a listener Stop. Do not send it for the `stop()` call of the driver.
   - `Seek`: `onPositionDiscontinuity` with `DISCONTINUITY_REASON_SEEK`.
   - `SourceChange`: `onMediaItemTransition` to an item with a different media ID.
   - `DropStart`: in the played phase, the change to `STATE_BUFFERING` while `playWhenReady` is true. The played phase
     of an item starts at the first `isPlaying == true` of that item. It ends at a new item, at Stop, at an error and
     at a release.
   - `DropEnd`: `isPlaying` becomes true during a drop.
   - `Time`: in `onStartCommand`, in `onConnect` of the session callback, and before Play (item 4).

3. **The actions.**
   - `release()`: call `engine.stop()`. That keeps the item and the position, and sets `STATE_IDLE`. Then the relay
     rule in `onEvents` closes the relay display client and the relay value client. Media3 then leaves the
     foreground. Set a `released` value, and publish it in the session extras with a new key `LIMIT_RELEASED`.
   - `fail(message)`: call `engine.stop()`, and publish the message in the session extras with a new key
     `LIMIT_MESSAGE`.
   - A new source, Play and Stop clear both extras.
   - `publishTargetDuration()` writes a new `Bundle` today. Change it so that one function writes all three extras,
     and no key removes another key.

4. **Time before Play.** In `player/QueuePlayer.kt`, add a constructor function `beforePlay: () -> Unit`. Override
   `play()`: call `beforePlay()` first. When the state is then `STATE_IDLE` with an item, call `prepare()`. Then call
   `super.play()`. The service gives `driver::time` as `beforePlay`. Thus a deadline in the past releases the item
   before the new item starts (ADR 0053 §The pause limit item 7).

5. **The state in the activity.** Change `playbackState(player)` in `PlaybackState.kt` to
   `playbackState(player, extras: Bundle?)`. A `LIMIT_MESSAGE` gives `PlaybackState.Failed(message)`. A
   `LIMIT_RELEASED` in `STATE_IDLE` gives `PlaybackState.Released`. `MainActivity` gives `controller?.sessionExtras`.
   Add `Released` to each exhaustive `when` over `PlaybackState`, if one exists. The relay rule treats `Released`
   as stopped. That is already true, because the rule reads the Media3 state.

6. **Retry in the played phase.** Today Media3 stops after its retry count. Add a load error policy that extends
   `DefaultLoadErrorHandlingPolicy`. In the played phase, `getMinimumLoadableRetryCount` gives `Int.MAX_VALUE`, so
   that a network error does not stop the player and the lib limits end the drop. Outside the played phase, the
   policy gives the default value. The start phase does not change (ADR 0053 §The offline drop limit item 5). Set
   the policy on the media source factory of `ExoPlayer.Builder` (`DefaultMediaSourceFactory`
   `setLoadErrorHandlingPolicy`). The service writes the played-phase value. The loader thread reads it, so make it
   `@Volatile`.

7. **The HLS window after a drop.** In the played phase, an error with `ERROR_CODE_BEHIND_LIVE_WINDOW` calls
   `engine.seekToDefaultPosition()` and `engine.prepare()`, as the Media3 documentation recommends. Other errors stay
   as they are.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Limits logic | reuse | /home/citizen/build/rainbrook-android/vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt | `PlaybackLimits` of lib `1e81297` holds every rule. Do not copy a limit, a deadline or a message in Kotlin (musicindex ADR 0117 R-CORE-1). |
| Timer with injected functions | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/PlayTickGate.kt | Use its pattern (injected post and remove). It runs a fixed tick, so the deadline timer is a new class. |
| Limits driver | new | app/src/main/java/org/rainbrook/rainbrook/player/LimitsDriver.kt | Searched the app source, `PlayTickGate.kt`, `relay/RelayAdapter.kt` timers and musicindex-lib `ffi/src/player.rs`: no class runs a deadline from a lib view. |
| Session player | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/player/QueuePlayer.kt | Add `beforePlay`. |
| State mapping | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt | Add the extras. |
| Playback service | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | Send the events and do the actions. |
| Load error policy | new | app/src/main/java/org/rainbrook/rainbrook/player/DropRetryPolicy.kt | Searched the app source: no load error policy, no `LoadControl` and no `MediaSource.Factory` setting. It extends the Media3 `DefaultLoadErrorHandlingPolicy`. |

## Rules

- Write no Kotlin copy of a rule of a musicindex-lib crate (musicindex ADR 0117 R-CORE-1). Do not change
  `~/build/musicindex-lib` or `vendor/`.
- Do not change files outside this list: the files of the table, `MainActivity.kt`, `app/build.gradle.kts`,
  `gradle/libs.versions.toml` (only for a test dependency), and tests in `app/src/test/java/org/rainbrook/rainbrook/`.
- Do not change the start phase, the boost logic or the relay rule.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Write comments in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- `/tmp` is a RAM disk. Put a file of more than 100 MB in `build/`. Delete your temporary files at the end.
- Run only one Gradle build at a time. Use the in-process Kotlin compiler, and stop the daemon after the run.

## Acceptance Criteria

Mechanical:

1. MC1. A test shows that at the pause limit the player goes to `STATE_IDLE` with the same item and the same
   position. The test also shows that the relay rule then gives "not active". If the relay rule is inline in `onEvents`, move the
   condition into a small function and test that function. A Robolectric test with a real `ExoPlayer` and the Media3
   test utilities (`androidx.media3:media3-test-utils` and `media3-test-utils-robolectric`, version `media3`) is the
   preferred method. If that does not work offline, use a fake `Player` as in `QueuePlayerTest.kt` and say so.
2. MC2. A test shows that Play after the release starts a track at the kept position. It calls `QueuePlayer.play()`.
3. MC5. A `LimitsDriver` test: a pause at 0 with no timer run, then `time()` at 400 s from `beforePlay`. The release
   comes before the play. Record the call order.
4. A `LimitsDriver` test: a pause at 299 s does not release, and the timer at 300 s releases once.
5. A `LimitsDriver` test: a drop with no path gives `fail` with the lib message at 300 s, and the second timer stops
   after the drop.
6. A `playbackState` test for `Released` and for the limit message.
7. The gate passes:
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`, then
   `./gradlew --stop`.

MC4 (a drop that ends 10 s after its start leaves no chime that plays) has no test, because the app has no chime.

Measured by the main session: NC1 (requests to the relay host in 10 min of pause) and a drop walk on the emulator.

Visual (a person on a real phone): VC1 and VC2 of the brief.

## Results

Commit 7bdc710. The main session read the diff and ran the gate: 392 tests, 0 failures, and lint passed.

Mechanical criteria 1 to 7 are met. The tests are in `LimitsDriverTest.kt`, `LimitsPlayerTest.kt`,
`QueuePlayerTest.kt`, `PlaybackStateTest.kt` and `DropRetryPolicyTest.kt`.

The main session measured on the emulator with `build/emulator/limits-walk.sh`, on the HeyCitizen Test Radio station:

- NC1. Before: about 154 requests in 10 min of pause. After: 83 client chunks on 1 tunnel to `radio.heycitizen.xyz`
  in minutes 0 to 5, and 0 chunks on 0 tunnels in minutes 5 to 10.
- The pause limit released the item 300.0 s after the pause (the app log). The media session went from PAUSED to
  NONE.
- Play after the release played again in 5 s, 32 s behind live (the ADR 0020 offset).
- The drop: the station played from the buffer for about 30 s, then went to BUFFERING. It stayed in BUFFERING, and
  the drop limit stopped it 300.0 s after the start of the stall (the app log). When the network came back, the
  state stayed stopped. Play then played again in 15 s.

Open:

- The UI dump showed the mini player only. The walk did not open the full player, so the drop message on the screen
  is not seen. `PlaybackStateTest` shows that the state carries the message.
- VC1 and VC2 need a person on a real phone.
