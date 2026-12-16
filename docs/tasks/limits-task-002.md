# Task limits-002: The Chime, The Network Path And Play After The Release

Date: 2026-12-16. Source: the orchestrator answer of 2026-12-16 to the first report of part C of
`~/build/musicindex-research/research_notes/performance/pause-and-offline-limits-brief.md`. This task follows
limits-001 and changes the same files.

Owners: Rainbrook ADR 0021 §The chime and Rainbrook ADR 0053 (`~/build/xcode/rainbrook/docs/adr/`). Rainbrook
`dccf90e` changed ADR 0053 §The pause limit item 4. This task writes no ADR.

Operator choices, given by the orchestrator on 2026-12-16:

- Android gets the chime of ADR 0021 for parity. It uses the same sound file, the same setting and the same words as
  the iPhone.
- The network path comes from a `ConnectivityManager` callback.
- After the pause limit, Play on an HLS station or a live item starts at the live offset of the item. It does not
  seek to the kept position, because a new player item has new times. A track starts at the kept position.

## Goal

1. **The sound file.** Copy `~/build/xcode/rainbrook/Rainbrook/chime.wav` to `app/src/main/res/raw/chime.wav` with no
   change.
2. **The setting.** Add the chime setting to `player/QueueSettingsStore.kt`. The key is
   `rainbrook.chimeWhileConnecting`, as in the iPhone `Core/ChimeSetting.swift`. The default is on.
3. **The toggle.** In `PlaybackSettingsScreen` of `ui/SettingsScreens.kt`, add a row with a `Switch` before the
   "Download what you add" row. Use the pattern of that row. Add two strings to `res/values/strings.xml`:
   - `chime_while_connecting`: "Chime while connecting"
   - `chime_while_connecting_help`: "Plays a sound until the stream starts."
   Show the help text under the label in `bodySmall`.
4. **The chime rule.** Add a function in a new file `player/Chime.kt`:
   `fun chimeShouldPlay(state: PlaybackState, enabled: Boolean, dropChime: Boolean?): Boolean`. It gives true only
   when `enabled` is true and the state is `PlaybackState.Connecting`. Then it gives `dropChime ?: true`. This is the
   same rule as `ChimeSetting.shouldPlay` of the iPhone. `dropChime` is null in the start phase. In the played phase
   it is `view().chimeAllowed` of the lib model.
5. **The chime player.** In `PlaybackService.kt`, play `R.raw.chime` in a loop with a `MediaPlayer` and the audio
   attributes `USAGE_MEDIA`. Do not request audio focus for the chime. After each player event and after each change
   of `chimeAllowed`, compute `chimeShouldPlay` with the state of the engine. Start the chime when the value becomes
   true. Stop and release it when the value becomes false, and in `onDestroy`.
6. **The driver.** In `player/LimitsDriver.kt`, add `onChimeAllowed: (Boolean) -> Unit`. After each update, compare
   `view().chimeAllowed` with the value before the update. Call `onChimeAllowed` when it changes. Keep the rule that
   the driver does not start or stop the chime from the `StartChime` and `StopChime` actions. Replace the comment of
   limits-001 about "no chime" with a comment that gives this reason (brief part C item 7).
7. **The network path.** Add a `ConnectivityManager.NetworkCallback` that the service registers with
   `registerDefaultNetworkCallback` in `onCreate` and unregisters in `onDestroy`. The path is satisfied when the
   default network has `NET_CAPABILITY_INTERNET`. The callback writes a `@Volatile` value. `pathSatisfied` of the
   driver reads that value. Remove a direct read of the network capabilities in each second, if limits-001 added one.
8. **Play after the release.** In the `beforePlay` function of the service, after `driver.time()`: when the item was
   released and it is an HLS station or a live item, call `engine.seekToDefaultPosition()` before the prepare. For a
   track, keep the position.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Chime sound | reuse | /home/citizen/build/xcode/rainbrook/Rainbrook/chime.wav | The same file as the iPhone. |
| Chime rule | extend | /home/citizen/build/xcode/rainbrook/Rainbrook/Core/ChimeSetting.swift | The Kotlin function gives the same three inputs and the same result. The lib owns the drop part through `chimeAllowed`. |
| Settings store | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | It holds the other playback settings. |
| Playback settings screen | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | Add one row with the pattern of the download row. |
| Limits driver | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/player/LimitsDriver.kt | Add `onChimeAllowed`. |
| Playback service | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | The chime player, the network callback and the change of `beforePlay`. |

## Rules

- Write no Kotlin copy of a rule of a musicindex-lib crate (musicindex ADR 0117 R-CORE-1). The drop delay and the
  30 s limit of the chime come only from `chimeAllowed`. Do not change `~/build/musicindex-lib` or `vendor/`.
- Change only the files of the table and the files in this list: `app/src/main/res/raw/chime.wav`,
  `app/src/main/res/values/strings.xml`, `player/Chime.kt` and the tests in `app/src/test/java/org/rainbrook/rainbrook/`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Write comments in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- `/tmp` is a RAM disk. Put a file of more than 100 MB in `build/`. Delete your temporary files at the end.
- Run only one Gradle build at a time. Use the in-process Kotlin compiler, and stop the daemon after the run.

## Acceptance Criteria

Mechanical:

1. A `chimeShouldPlay` test: the start phase with the setting on plays in `Connecting` only. The setting off never
   plays. In the played phase, the value follows `dropChime`.
2. MC4. A `LimitsDriver` test: a drop that ends 10 s after its start leaves `chimeAllowed` false, and the last
   `onChimeAllowed` call gives false (or no call gave true).
3. A `LimitsDriver` test: during a drop with no end, `onChimeAllowed(true)` comes, and `onChimeAllowed(false)` comes
   30 s after it.
4. A test shows that Play after the release of a live item calls `seekToDefaultPosition`, and that Play after the
   release of a track keeps the position.
5. A settings store test: the default is on, and a written value is read back.
6. The gate passes:
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`, then
   `./gradlew --stop`.

Measured by the main session: a drop walk on the emulator.

Visual (a person on a real phone): the chime in the start phase, the chime stop 30 s into a drop (VC2), and the toggle
in Settings, Playback.

## Results

Commit 5dda779. The main session read the diff and ran the gate: 398 tests, 0 failures, and lint passed.
`res/raw/chime.wav` is the same file as the iPhone `chime.wav` (cmp).

Mechanical criteria 1 to 6 are met. The tests are in `ChimeTest.kt`, `LimitsDriverTest.kt`, `LimitsPlayerTest.kt`
and `QueueSettingsStoreTest.kt`.

The drop walk on the emulator (`build/emulator/limits-walk.sh`) took a sample each 5 s of the active MediaPlayer
count in `dumpsys audio`. The chime started in the first sample after the stall (5 s or less) and stopped between
25 s and 30 s after that sample. No chime played after the drop limit.

Open: the visual criteria (the chime in the start phase, VC2 and the toggle in Settings, Playback) need a person.
