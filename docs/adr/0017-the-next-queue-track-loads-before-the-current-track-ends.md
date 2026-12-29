# ADR 0017: The Next Queue Track Loads Before The Current Track Ends

- Status: accepted
- Date: 2026-12-29
- Owner: operator
- Class: situational. Supersede this record when the player engine gets more than one item.
- Bar: opposite choice by mistake. An agent can add the next track to the playlist of the engine, because that is the
  usual Media3 method.
- Uses: Rainbrook ADR 0034 (the queue), musicindex ADR 0150 (the source order), musicindex ADR 0117 R-CORE-1 (the queue
  rules are in the crate), musicindex ADR 0176 R-AUDIOCACHE-4 (the early load), ADR 0018 (the audio cache).
- Operator request, 2026-12-29: "rainbrook should also preload playlist songs in advance to avoid stalling between each
  track". The session selected the mechanism and the values.
- Tasks: [preload-001](../tasks/preload-task-001.md), [seek-bar-003](../tasks/seek-bar-task-003.md) for the second try
  (R-PRELOAD-3 item 3, request of the orchestrator session, 2026-12-29)

## Context

The engine holds one media item. The app asked the queue for the next item only after the end of the current item. The
connection, the read of the file header and the first buffer then started, and the person heard a stall.

Media3 has two methods:

| Method | Good points | Bad points |
| --- | --- | --- |
| The next item is a second item in the playlist of the engine | No gap, and no buffering state | The media session shows two items. The engine changes the item before the queue does. When the next source fails, the player waits at the end of the current item, and the recovery then operates on the incorrect item. |
| `PreloadMediaSource` holds the start of the next item outside the engine | The queue, the session, the resume position, the boosts and the source order do not change | The change of the item stays, so a short buffering state shows with no wait for the network. |

## Decision

### R-PRELOAD-1: One preload outside the engine

1. The app loads the start of the next queue item in a `PreloadMediaSource`. The engine keeps one media item.
2. The preload starts when the current queue item is loaded to its end or when 60 seconds of it remain. The first of the
   two conditions starts it (musicindex ADR 0176 R-AUDIOCACHE-4 item 2). For an item in the audio cache, the cache tells
   when the item is loaded.
3. The preload stops at 30 seconds of audio. The app holds a maximum of one preload.
4. A station, a live item and an item that the player cannot play get no preload. A station that plays starts no preload.
5. A downloaded file gets the same preload from the file. It uses no network.
6. For a track file with no download, the audio cache does the network part. It loads the first 5 MiB of the next item,
   and the preload reads from the cache (musicindex ADR 0176 R-AUDIOCACHE-4 items 1, 3 and 6).

### R-PRELOAD-2: The crate selects the next item

1. A copy of `PlaybackQueue` gets the event `Next`, and the result `Play` gives the item. The queue of the app does not
   change. The app has no Kotlin rule for the next item.
2. When the queue, the end action or the selected station changes, the app asks again. A different item ends the earlier
   preload.
3. The player uses the preload only when the media item of the track change is equal to the preloaded media item and
   starts at 0:00. In each other condition, the player loads the item as before.

### R-PRELOAD-3: A preload is not a play

1. A preload changes no queue, resume position, play count, playback log, boost state or library state. The audio cache
   keeps no play time for it.
2. A preload loads the first source of the crate sequence. When it fails, the app removes it. The track change then
   loads the first source again, and `SourceOrder` operates as before (musicindex ADR 0150 R-SOURCEORDER-2).
3. The app tries a failed preload again one time. The first of these conditions starts the second try:
   - The network returns.
   - 60 seconds of the current item remain, and the phone has a network. This condition applies only after a failure with
     more than 60 seconds remaining.
4. After a second failure, the app does not try that item again before a queue change or the track change.

## Acceptance Criteria

Mechanical: `NextTrackPreloadTest`, `QueueEndTest` for the track change in the service, and `AudioCachePlaybackTest` for
the second try.

Emulator, by an agent: the time from the end of a track to the sound of the next track, with and without the preload.

Manual, with a real phone and a real mobile network. It stays open until the check: a playlist plays with the screen off,
and no stall occurs between tracks.

## What This Record Leaves Open

1. Playback with no gap. An album with continuous music still has a short gap at each track change. The method with two
   items in the engine can remove it, but it needs a different design for the queue and the session.
2. A crate function for the next item. The copy of the queue is sufficient for this app.
