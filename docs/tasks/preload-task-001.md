# Preload Task 001: The Next Queue Track Loads Before The Current Track Ends

Owner: ADR 0017 R-PRELOAD-1 to R-PRELOAD-3.
Status: done (2026-12-29). The manual check of ADR 0017 is open for the operator.

## Goal

At the end of a queue item, the next item starts from audio that is already loaded.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `docs/adr/0017-the-next-queue-track-loads-before-the-current-track-ends.md`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`: `onCreate`, `listener`, `playTick`, `applyQueue`,
  `setQueueItem`, `playSource`, `onDestroy`
- `player/PlaybackCenter.kt`, `player/QueuePlayer.kt`, `player/MediaItems.kt`, `player/DropRetryPolicy.kt`
- `app/src/test/java/org/rainbrook/rainbrook/QueueEndTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Next queue item | extend | app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt | `PlaybackQueue` of the binding gives the item. |
| Media item of a queue item | reuse | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | `queueMediaItem` selects the first source. |
| Retry policy | reuse | app/src/main/java/org/rainbrook/rainbrook/player/DropRetryPolicy.kt | The preload and the player use the same class. |
| Preload holder | new | app/src/main/java/org/rainbrook/rainbrook/player/NextTrackPreload.kt | Searched `player/`, `cover/` and `~/build/musicindex-lib`. `EarlyCovers` loads only images. |

## Rules

1. `PlaybackCenter.nextItem()` gives `QueueItem?`. It makes a copy with `PlaybackQueue.read(model.toJson())` and sends
   `QueueEvent.Next` with the same arguments as `advanceQueue()`. It gives the item of `QueueResult.Play`. It closes the
   copy and the event result objects. It does not change `queueState` and writes no file. `advanceQueue()` and
   `nextItem()` get the event from one function.
2. `NextTrackPreload` is a class for the main thread. It has these functions:
   - `update(item: MediaItem?)`: null or a different item releases the earlier preload. An item that is equal to the
     held item or to the failed item does nothing. A new item starts a preload at 0.
   - `take(item: MediaItem): MediaSource?`: gives the source when the held item is equal, and else releases the preload.
     After `take`, the holder keeps the source as the used source.
   - `releaseUsed()`, `clear()` (the held and the failed item) and `release()` (everything, for `onDestroy`).
3. It uses `PreloadMediaSource.Factory` of Media3 1.11.1 directly, with these parts:
   - A `DefaultMediaSourceFactory` with its own `DropRetryPolicy` for each preload. Before `take`, the policy has the
     usual retry count, so a dead source gives `onPreloadError`. After `take`, it uses `playedPhase` of the service.
   - The `LoadControl` object of the engine. Keep it in a variable in `onCreate`.
   - Its own `DefaultTrackSelector`, with `init` before the first use and `release` at the end, and one
     `DefaultBandwidthMeter.getSingletonInstance(context)`.
   - The renderer capabilities of `DefaultRendererCapabilitiesList.Factory`. Release the list at the end.
   - `engine.playbackLooper`.
4. `PreloadControl` runs on the playback thread. `onContinueLoadingRequested` gives true while the buffered duration is
   less than `PRELOAD_MS = 30_000`. `onPreloadError` posts to the main handler. The main handler ignores the error when
   the holder has a different source at that time or when the source is the used source.
5. Release a used source only after the player took its period, because `releasePreloadMediaSource` before that
   releases the loaded audio. The service calls `releaseUsed()` at `STATE_READY`. `take`, `clear` and `release` also
   release an earlier used source. A release while the player uses the source is correct in Media3.
6. In the service, `updateNextTrack()` decides:
   - The engine item is the current queue item, `engine.playbackState` is `STATE_READY`, and
     `engine.duration` is known and `engine.bufferedPosition >= engine.duration`. In this condition, call
     `update(queueMediaItem(...))` for `PlaybackCenter.nextItem()` with the source of `DownloadCenter`, as
     `setQueueItem` does. An item with `isUnplayableQueueItem()` gives null.
   - When the engine item is not the current queue item, call `clear()`.
   - In each other condition, change nothing, but a held item that is not the next item goes away.
7. Call `updateNextTrack()` from the 1-second tick. Do not make the copy of the queue at each tick. Make it again only
   after a change of the queue lists, the current item, the end action or the selected station. A change of only
   `resumeSeconds` is not a change. While the service holds a preload, a change of one of these values calls
   `updateNextTrack()` immediately, also during a pause.
   Examine the download source again before each `update`: a download that ends gives a different media item.
8. `setQueueItem`: with `positionMs == 0`, no `pause`, and a source from `take`, call
   `engine.setMediaSource(source, 0)` in the same `changingItem` block. An unplayable item never has a preload, so
   `QueuePlayer` does not lose its check. In each other condition, keep the present call.
9. `clear()` also runs at a new item that is not a source switch, unless this item is the used source, and at
   `STATE_IDLE`.
10. Write one line to logcat with the tag of the service at the start of a preload, at its error and at its use. The line
    has the media ID, and no address. Write nothing to the playback log.
11. The end of an item stays in `onPlaybackStateChanged(STATE_ENDED)`. Do not change `QueuePlayer`, the session,
    `SourceOrder` or `PlayingSources`.

## Checks

Mechanical. Write `NextTrackPreloadTest` and extend `QueueEndTest`:

1. `nextItem()` agrees with `advanceQueue()` for a context, for **Queue** items first, for the end with Stop (null), with
   Repeat (the first item) and with Play station (null). The queue view and `queue.json` do not change.
2. A local HTTP server or a file gives a real short audio file. The preload loads data while the engine plays nothing.
   After `take` and `engine.setMediaSource`, the player becomes ready. The server gets no second request for the start
   of the file.
3. A reorder, a removal and **Play Next** while a preload is held release the old item and start the new item.
4. A preload with the answer 404 is removed, the same item starts no second preload, and `take` gives null.
5. In the service, the end of an item uses the preload. The queue has the next item as its current item, `resumeSeconds`
   is 0, the plays get one `Leave`, and the media ID is correct. A preload that is held changes no play and no resume position.
6. A station that plays has no preload, and `take` for a different item gives null.

Run the focused tests with the in-process Kotlin compiler. Do not run the full gate. Do not commit.
Do not write large files to `/tmp`. Report each test, and each rule that you did not follow.

Visual or manual: none for the delegate.

## Results

The emulator check of 2026-12-29 used the release APK and a local server with a wait of 0.8 seconds for each request.
The test queue had six short tracks. The first source of track 3 gave 404. The media session gave the times.

| Track change | Earlier app | App with the preload |
| --- | --- | --- |
| Next track with a good source | 0.9 seconds | 0.05 to 0.12 seconds |
| Next track with a first source that gives 404 | 7.2 seconds | 7.2 seconds |

- The preload uses one request for each track. A preload that fails adds four requests for the bad source.
- The removal of the next item in a pause gives a preload of the new next item.
- **Next** and a track change with the screen off use the preload.
- The logcat has no crash.

## Limits

- The player still has a short buffering state at each change. Playback is not gapless.
- The preload does not try the second source of a track. The usual source fallback runs at the track change.
- A tap on the row of the next track does not use the preload. The queue changes before the player gets the item, and
  the service releases the preload between the two. The track then loads as before.
