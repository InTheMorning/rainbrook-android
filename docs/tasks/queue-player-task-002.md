# Task queue-player-002: The Queue, The Transport And The Player Screen Values

Date: 2026-12-11. Source: the orchestrator session, brief
`research_notes/client-apps/queue-and-player-android-brief.md` in `~/build/musicindex-research` at commit `92ee270`,
work items 2 and 4 (previous, next, the seek row and the HLS window row). Do this task after
[queue-player-001](queue-player-task-001.md).

Owners: Rainbrook ADR 0034 (the queue), ADR 0035 (the transport, the seek and the HLS window), ADR 0022 (the playback
log) and ADR 0048 items 22, 23, 30 and 39 to 48. musicindex ADR 0117 R-CORE-1 and R-CORE-4: the crate owns each rule,
and the app keeps the player, the files, the settings store, each new ID and the timers.

The binding rules are in `docs/tasks/api-task-025.md` and `docs/tasks/api-task-026.md` of `~/build/musicindex-lib`.
Read the binding at the pinned revision: `git -C ../musicindex-lib show ba3536a:ffi/src/player.rs`. The working tree of
musicindex-lib has changes that are not part of the pin. Do not read it. The generated Kotlin is in
`vendor/musicindex-ffi`.

The example is the iPhone app at `~/build/xcode/rainbrook` (commit `226681e`): `Rainbrook/RadioPlayer.swift`,
`Rainbrook/PlayerView.swift`, `Rainbrook/PlaybackLogStore.swift` and `Rainbrook/Core/QueueSettings.swift`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue, end action, play count, log, screen values | reuse | scripts/build-musicindex-ffi.sh | `PlaybackQueue`, `OnDemandPlays`, `PlaybackLog`, `playerScreen` and the `transport` functions of the pinned binding. |
| HLS window | reuse | scripts/build-musicindex-ffi.sh | The binding object `HlsWindow`. |
| Atomic file write | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryFiles.kt | Move the private `write` and `read` to one shared helper in the same package, and use it for `queue.json` and `playback-log.json`. Do not copy it. |
| Playback service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It plays the current queue item and applies each queue result. |
| Activity controls | extend | app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt | `playQueue` starts a context of the queue. |
| Player screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt | Add the transport row, the seek row and the window row. |
| Mini player | extend | app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt | It shows the main control of the binding. |
| Play state | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt | It becomes the map from the Media3 values to the binding `PlaybackState`. The app enum goes. |

## Goal

1. A tap on a track of a release page or a playlist page starts a queue context with each playable track of the page.
2. Previous and next work on the player screen, in the notification and on the lock screen. At the end of the queue,
   the end action applies.
3. The player screen shows the seek row for a track and the window row for an HLS station, with the values of
   `playerScreen`.
4. The queue, the end action and the playback log stay after a restart of the app.

## Design

### The owner of the queue

- New package `player`. `PlaybackCenter` is one object for the process. The activity and `PlaybackService` are in the
  same process, so the two use it. Use it only on the main thread. It keeps:
  - one `PlaybackQueue` from `queue.json`, one `OnDemandPlays` and one `PlaybackLog` from `playback-log.json`, both in
    `filesDir`. A bad `queue.json` gives an empty queue (the binding constructor does this). A bad log file gives an
    empty log.
  - `queue: StateFlow<QueueView>`, `log: StateFlow<List<LogEntry>>` and `endAction: StateFlow<QueueEndAction>`.
  - `fun queue(event: QueueEvent): QueueResult`. After each event, it publishes the view and writes `toJson()` on one
    serial IO executor, in sequence.
  - `fun log(text: String)`. The date is `System.currentTimeMillis() / 1000.0 - 978307200.0` (api task 025). It writes
    the log file in the same way.
  - `fun newItems(items: List<FeedPageItem>): List<QueueItem>`: `queueItem(item, UUID.randomUUID().toString())` for
    each item. The app makes each new ID.
- `QueueSettingsStore`: `SharedPreferences` with the name `rainbrook`. Read `rainbrook.queue.endAction` and give it to
  `queueEndActionSetting(stored, false)`. A value of a different type gives `""`. Write `write` when it has a value. The
  app has no earlier Boolean, so `thenPlayStation` is false. The binding of `ba3536a` does not export the key names. Write the
  key `rainbrook.queue.endAction` as one Kotlin constant with a comment that cites api task 025. The app has no
  earlier Boolean key, so it reads none.
  `set(action)` writes `queueEndActionText(action)`.
- `PlaybackCenter` gets its `Context` one time from `PlaybackService.onCreate` or `MainActivity.onCreate`, the first
  that comes. Use `applicationContext`.

### The media items

- A queue item plays as one Media3 item with the media ID `queue:` + `QueueItem.id`, the URI `audioUrl`, and the title,
  artist and artwork of the item. Make it in one function `queueMediaItem(item: QueueItem)` in the package `player`.
  The cover source of a queue item is `CoverSource.Index`.
- The Media3 player has one item at a time. The queue, not the Media3 playlist, gives the next item.

### The service

- Wrap the `ExoPlayer` in a `ForwardingPlayer` for the `MediaSession`. When the current item is a queue item, the
  available commands also have `COMMAND_SEEK_TO_NEXT`, `COMMAND_SEEK_TO_NEXT_MEDIA_ITEM`, `COMMAND_SEEK_TO_PREVIOUS` and
  `COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM`. For a station, it removes these commands. `transportPreviousNext` gives the
  rule: use it for the source.
- `seekToNext` and `seekToNextMediaItem` send `QueueEvent.Next(endAction, hasStation = true)`. `seekToPrevious` and
  `seekToPreviousMediaItem` send `QueueEvent.Previous(positionSeconds)`. The service applies the result:
  - `Play(item)`: send `OnDemandEvent.Leave(false)`, then set `queueMediaItem(item)`, prepare and play.
  - `Restart`: seek to 0.
  - `PlayStation`: play the selected station, as `MainActivity.play` does today. Move the media item of a station to
    one function in the package `player`, so that the service and the activity use the same function.
  - `EndOfQueue`: stop the player and keep the item. `None` and `Removed`: nothing.
- `STATE_ENDED` of a queue item: send `OnDemandEvent.Leave(true)`, then `Next` with the end action, as
  `RadioPlayer.swift` lines 302 to 344 do.
- At the start of a queue item, seek to `resumeSeconds` of the view when it is more than 0 and the item is the current
  item of the stored queue. A pause, a stop and a change to a station send `SetResumeSeconds(position)`.
- `OnDemandPlays`: `Start` when a queue item starts to play, with a new play ID. `Played(position)` each second while it
  plays (a `Handler` loop). `Pause` at a pause, `Seek(position)` after a seek, `Leave(ended)` when the item goes. The app
  has no boost, so it does not send `TakeBoostMoment`. A `Left` result writes the log line
  `Play end: played {played} s of {duration} s` with one decimal.
- The playback log. Write these lines from the `Player.Listener` of the service. Use the texts of `RadioPlayer.swift`
  where Media3 has the same event:
  - `Pause` and `Resume` at a change of `playWhenReady` while an item is loaded.
  - `Status change: {state}` at a change of the playback state, with `idle`, `buffering`, `ready` or `ended`.
  - `Item failed: {errorCodeName}` at `onPlayerError`.
  - `Item end` at `STATE_ENDED`.
  - `New item: {media ID}` at `onMediaItemTransition`.
  - `Seek: {seconds} s behind live` after a seek in an HLS window, with one decimal.
- The HLS target duration. When the current manifest is an `HlsManifest`, put the target duration of its media playlist
  in seconds in the session extras with the key `org.rainbrook.rainbrook.TARGET_DURATION`. The controller cannot read
  the manifest.

### The activity and the screen values

- `PlaybackState.kt` becomes one function `playbackState(player: Player): uniffi.musicindex_ffi.PlaybackState`:
  an error gives `Failed(message)` with the error code name, `STATE_IDLE` and `STATE_ENDED` give `Stopped`,
  `STATE_BUFFERING` with `playWhenReady` gives `Connecting`, `STATE_READY` with `playWhenReady` gives `Playing`, and
  `STATE_READY` or `STATE_BUFFERING` without `playWhenReady` gives `Paused`. Delete the app enum and change each use.
- The source: a queue item gives `TransportSource.TRACK`. A station gives `HLS_STATION` when the current window is live
  and seekable, else `ICECAST_STATION`.
- The window: for `HLS_STATION`, `HlsWindow(0.0, windowDurationSeconds, targetDurationSeconds, 30.0)` from the current
  timeline window and the session extras. The buffer setting is 30 seconds (Rainbrook ADR 0020). Media3 positions are
  relative to the window start, so the start is 0. A constructor error gives no window.
- `MainActivity` makes one `PlayerScreenInput` with `hasSavedStream = true` and `waitingForNetwork = false`. The app has
  no network path monitor. Report this in `## Result`.

## Result

The app uses the binding queue, end action, play count, playback log and player screen values.
The service restores the current queue item and its resume position without automatic playback.
The service plays one Media3 item at a time.
Previous, Next and the end action use the queue results.
The session publishes command changes when its source changes.
Queue covers use the index source.

The player screen has the track seek row and the HLS window row.
The two sliders use seconds and send a seek after release.
The slider draft stays during playback updates and resets for a different media ID.
The main control stays in its center position.
The mini player uses the same control value.

The activity supplies `hasSavedStream = true` and `waitingForNetwork = false`.
The app has no network path monitor.

Components extended: `PlaybackService`, `MainActivity`, `PlaybackState`, `LibraryFiles`, `AppFrame`, `PlayerScreen` and `MiniPlayer`.
`AtomicFiles` contains the existing atomic read and write code from `LibraryFiles`.
The new platform components are `PlaybackCenter`, `QueueSettingsStore`, `QueuePlayer`, the media item functions and the screen value functions.
The binding owns each queue and transport rule.
The queue and log writes use one serial IO executor.
The end action key is one Kotlin constant that cites api task 025.

Changed files:

- `app/build.gradle.kts`
- `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt`
- `app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt`
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryFiles.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/QueuePlayer.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/ScreenValues.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`
- `app/src/main/res/drawable/pause_fill1.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/PlaybackStateTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/player/PlayerFilesTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/player/QueuePlayerTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/player/QueueSettingsStoreTest.kt`
- `docs/tasks/queue-player-task-002.md`

Checks:

- The required gate exited 0. All 186 unit tests passed, with no failures, errors or skipped tests.
- The base component guard, documentation link check and `git diff --check` passed.
- The STE checker reported existing task findings and technical names in the result.
- Queue and log tests check the complete restored views after atomic file writes.
- Settings tests check each end action after a store restart, missing values and values of a different type.
- Transport tests check the two command names and the session command event after a station change.
- Playback state tests check paused, stopped, connecting and playing states.

Command: `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`.
Log: `/tmp/rainbrook-queue-player-002-gate-4.log`.
The output ended with:

```text
BUILD SUCCESSFUL in 1m 4s
57 actionable tasks: 26 executed, 31 up-to-date
Configuration cache entry stored.
==> All checks passed
```

Open visual checks: `adb devices` found no connected device or emulator.
A person must complete these checks:

1. Start a release track, use Previous and Next, then use the notification and lock screen controls.
2. Pause and seek a track, restart the app, and check the restored item and position.
3. Play the HLS station, move the slider, use Back 15 seconds, then use Go live.

No commit was made.
The `.git` folder was not changed.

