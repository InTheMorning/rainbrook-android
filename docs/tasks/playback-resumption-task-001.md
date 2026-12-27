# Playback Resumption Task 001: Play After The Service Ends

- Owner: ADR 0016 R-RESUME-1 and R-RESUME-2.
- Status: done, 2026-12-26. The check with a Bluetooth headset is open (ADR 0016).
- Prose and code comments: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. Do not change `AGENTS.md`, `docs/adr` or `docs/README.md`.
- Put temporary files in `$TMPDIR` and delete them at the end. Stop each Gradle daemon that you start.

## Goal

After Android stops the service, the Play key of a headset and the Play button of the system controls start the last
source again.

## Files to read

- `docs/adr/0016-playback-starts-again-after-the-service-ends.md`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`: `onCreate`, `callback`, `onGetSession`, `onDestroy`.
- `app/src/main/java/org/rainbrook/rainbrook/player/LaunchSource.kt` and `player/PlaybackCenter.kt`
- `app/src/main/java/org/rainbrook/rainbrook/live/LiveModel.kt` and `MainActivity.kt` (`showStoredLive`)
- `app/src/test/java/org/rainbrook/rainbrook/EpisodeSongServiceTest.kt`: the service test pattern.

## Facts from the Media3 1.11.1 code

- With a current media item, a Play key calls `prepare` and `play` of the player. It does not call
  `onPlaybackResumption`. The service loads its item in `onCreate`, so the usual path needs no callback.
- The callback runs with `isForPlayback` true when the player has no item. It runs with `isForPlayback` false when
  the system controls ask for the recent item and the player is idle.
- The library session gives the recent root only to the system controls, and only when the manifest has the receiver.
- `MediaButtonReceiver.shouldStartForegroundService` can refuse the start.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Start rule | extend | app/src/main/java/org/rainbrook/rainbrook/player/LaunchSource.kt | `launchShownFor` selects the item for the service and the receiver. |
| Playback service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It gets the library session. |
| Live rows | reuse | app/src/main/java/org/rainbrook/rainbrook/live/LiveModel.kt | `liveNowRows` reads its view. |
| Live media item | reuse | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | `liveRowMediaItem` makes the item. |
| Button receiver | new | app/src/main/java/org/rainbrook/rainbrook/ResumeReceiver.kt | Searched app/src/main: no receiver exists. It extends the Media3 class. |

## Steps

1. `PlaybackService` extends `MediaLibraryService`. The session is a `MediaLibrarySession`, and the callback is a
   `MediaLibrarySession.Callback`. Do not override `onGetLibraryRoot`: its default refuses each other browser.
2. The callback overrides `onPlaybackResumption` with `isForPlayback`. It gives the current item of the engine and its
   position. With no item, it gives a failed future (`UnsupportedOperationException`).
3. `onCreate` gives the known live rows to `launchShownFor`. The rows are null when `LiveModel` is not initialized, so
   add a safe read to `LiveModel`. For `LaunchShown.LiveItem`, load `liveRowMediaItem`. The activity calls the same
   functions, so keep one implementation.
4. Put the question "is there an item to play" in one function in `LaunchSource.kt`. Its inputs are the result of
   `launchShownFor` and the presence of a current queue item. `Nothing` gives false. `WaitForLive` and `QueueItem` give
   true only with a current queue item. `Station` and `LiveItem` give true.
5. `ResumeReceiver` extends `MediaButtonReceiver` and overrides `shouldStartForegroundService`. It initializes
   `PlaybackCenter` and `StationsModel` as the service does, and it gives the result of step 4.
6. The manifest declares `ResumeReceiver` as exported with the action `android.intent.action.MEDIA_BUTTON`. The intent
   filter of the service gets the actions `androidx.media3.session.MediaLibraryService` and
   `android.media.browse.MediaBrowserService`. It keeps the present action. Each comment says why.
7. Write `PlaybackResumptionTest.kt` in `app/src/test/java/org/rainbrook/rainbrook/`.

## Acceptance criteria

Mechanical, in `PlaybackResumptionTest`:

1. The function of step 4 gives the correct result for each `LaunchShown` value, with and without a queue item.
2. The receiver refuses the start with an empty queue and no last station. It accepts the start with a queue item.
3. `onPlaybackResumption` gives the current item and its position, and it fails with no item.
4. A browser that is not the system controls gets no library root.

Run the unit tests of `PlaybackResumptionTest`, `EpisodeSongServiceTest`, `QueueEndTest` and `LaunchShownTest`, then
Android lint. If the Kotlin daemon stops, use `-Pkotlin.compiler.execution.strategy=in-process`. Report each result.

Emulator, by the main session: the three checks of ADR 0016.

## Corrections after the review

An independent review (gpt-6.3-astra) found these defects. The main session examined each one in the code.

1. **A queue item with no source that the player can play.** `QueuePlayer.play` refuses this item, so no notification
   shows, and Android stops the app. `hasLaunchItem` gives true for `QueueItem` and `WaitForLive` only when the current
   queue item can play. The receiver finds this with `queueMediaItem(item, DownloadCenter.get(context).source(item))`
   and `isUnplayableQueueItem`, as `PlaybackService.setQueueItem` does.
2. **The recent item for the system controls after a restart of the phone.** `LibraryResult.ofItemList` refuses an item
   with no `isBrowsable` or `isPlayable`. `onPlaybackResumption` gives a copy of the item with `isBrowsable` false and
   `isPlayable` true. The item in the player does not change.
3. **Library commands for other apps.** Media3 gives the children of the recent root to each controller with the library
   commands. `onConnect` removes the library commands (codes `COMMAND_CODE_LIBRARY_*`) from each controller that is not
   `com.android.systemui`. It keeps the other values of the default result.
4. **A live item at the start of the service.** `onCreate` puts the item in the player without `onAddMediaItems`, so
   nothing reads its master playlist. The item then has no HLS type, live offset or quality.
   - Keep the media ID of this item in a field of the service, for example `unresolvedLive`.
   - At the first Play, `reloadStationOnPlay` reads the playlist through the path of `loadStation`, sets the resolved
     item and starts it. Extract the common part of `loadStation`. Do not make a copy.
   - Clear the field when the item is resolved or when the player gets a different item. A pause during the read stops
     the start, as for a station (`stationReload`). The next Play must then resolve the item.

Add tests to `PlaybackResumptionTest`:

- The receiver refuses the start when the queue item has only types that the player cannot play.
- `LibraryResult.ofItemList` accepts the result of the callback.
- An ordinary browser gets an error for `getChildren("androidx.media3.session.recent.root", 0, 1, null)`.
- A known live item at the service start gets the HLS type and the live offset at the first Play. If the test cannot
  give a playlist without a network, test the function that decides that the item needs the read.

Run the four test classes again. The main session runs Android lint in the gate. Do not start an emulator, because the
main session uses it now.

## Corrections after the emulator checks

1. Media3 gives the browser of System UI to `onConnect` as the notification controller of the app, with the package of
   the app. The package check of correction 3 above thus refused System UI. `onConnect` now also keeps the library
   commands for `isMediaNotificationController`.
2. A stored live item needs only one segment of the Live tab that was read. `knownLiveRows` of `LaunchSource.kt` has
   this rule, and the activity and the service use it.

## Result

`scripts/check.sh` passed. The emulator checks used the release APK on API 37:

| Check | Result |
| --- | --- |
| Play key 11 minutes after a pause, with the screen off and Doze on | The station started. |
| Play key after a stop of the service | A station, a track and a live item started. The track kept its position. |
| Play key in a new process, and after removal from the recent apps | The last source started. |
| Play key after a restart of the emulator | The track started at its position. |
| Play key with an empty queue and no last station | Nothing started, and the app did not stop with an error. |
| Play in the full quick settings after a stop of the service | A track and a live item started. |
| Full quick settings after a restart of the emulator | System UI cut off the card (ADR 0016, open point 3). |

Not checked: a real phone, a Bluetooth headset, and Android 8 to 16.
