# ADR 0017: The Next Queue Track Loads Before The Current Track Ends

- Status: accepted
- Date: 2026-12-29
- Owner: operator
- Class: situational. Supersede this record when the player engine gets more than one item.
- Bar: opposite choice by mistake. An agent can add the next track to the playlist of the engine, because that is the
  usual Media3 method.
- Uses: Rainbrook ADR 0034 (the queue), musicindex ADR 0150 (the source order), musicindex ADR 0117 R-CORE-1 (the queue
  rules are in the crate).
- Operator request, 2026-12-29: "rainbrook should also preload playlist songs in advance to avoid stalling between each
  track". The session selected the mechanism and the values.
- Task: [preload-001](../tasks/preload-task-001.md)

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
2. The preload starts when the player loaded the current queue item to its end. Thus the preload never uses the
   connection while the current item loads.
3. The preload stops at 30 seconds of audio. The app holds a maximum of one preload.
4. A station, a live item and an item that the player cannot play get no preload. A station that plays starts no preload.
5. A downloaded file gets the same preload from the file. It uses no network.

### R-PRELOAD-2: The crate selects the next item

1. A copy of `PlaybackQueue` gets the event `Next`, and the result `Play` gives the item. The queue of the app does not
   change. The app has no Kotlin rule for the next item.
2. When the queue, the end action or the selected station changes, the app asks again. A different item ends the earlier
   preload.
3. The player uses the preload only when the media item of the track change is equal to the preloaded media item and
   starts at 0:00. In each other condition, the player loads the item as before.

### R-PRELOAD-3: A preload is not a play

1. A preload changes no queue, resume position, play count, playback log, boost state or library state.
2. A preload loads the first source of the crate sequence. When it fails, the app removes it and does not try that item
   again before a queue change. The track change then loads the first source again, and `SourceOrder` operates as
   before (musicindex ADR 0150 R-SOURCEORDER-2).

## Acceptance Criteria

Mechanical: `NextTrackPreloadTest`, and `QueueEndTest` for the track change in the service.

Emulator, by an agent: the time from the end of a track to the sound of the next track, with and without the preload.

Manual, with a real phone and a real mobile network. It stays open until the check: a playlist plays with the screen off,
and no stall occurs between tracks.

## What This Record Leaves Open

1. Playback with no gap. An album with continuous music still has a short gap at each track change. The method with two
   items in the engine can remove it, but it needs a different design for the queue and the session.
2. A crate function for the next item. The copy of the queue is sufficient for this app.
