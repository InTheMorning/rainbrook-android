# ADR 0018: One Loader Fills The Audio Cache Of Each Track File

- Status: accepted
- Date: 2026-12-29
- Owner: operator
- Class: situational. Supersede this record when Media3 gets a cache with one shared load for two readers.
- Bar: opposite choice by mistake. An agent can use `SimpleCache` and `CacheDataSource`, because that is the usual
  Media3 method.
- Uses: musicindex ADR 0176 R-AUDIOCACHE-1 to R-AUDIOCACHE-4 (the rules of the cache), musicindex ADR 0150 (the source
  order), ADR 0010 (the downloads), ADR 0017 (the prepared next item).
- musicindex ADR 0176 lets the app select the mechanism. The session selected it.
- Tasks: [audio-cache-001](../tasks/audio-cache-task-001.md), [audio-cache-002](../tasks/audio-cache-task-002.md),
  [moodbar-001](../tasks/moodbar-task-001.md)

## Context

musicindex ADR 0176 needs three readers of one file: the player, the load of the full track and the moodbar. No part can
load two times. The source code of Media3 1.11.1 gives these facts:

- `SimpleCache` locks the part that one `CacheDataSource` writes. A second reader of that part goes to the network and
  loads the same bytes again.
- With `FLAG_BLOCK_ON_CACHE`, the second reader waits for a complete part of the cache. A seek then waits for the load
  that has the lock.
- `CacheDataSource` stores the length and the redirect address of a file. It does not store the `ETag` or
  `Last-Modified` header, so it can join the parts of two different files.

## Decision

### R-AUDIOLOAD-1: One loader for each file

1. The package `audio` has the audio cache. Each file has one `CachedAudio` entry, and only its loader makes requests.
2. A reader reads only loaded bytes from the disk. When a byte is not loaded, the reader waits, and the loader gets that
   position first.
3. The loader makes one request for one missing part, and the request stops at the next loaded part.
4. After a seek, the loader gets the data at the new position, then the first missing part from the start of the file.
   The moodbar needs all the data before a position to know its time (musicindex ADR 0176 R-MOODBAR-3 item 2).
5. The loader uses `DefaultHttpDataSource`, so a source has the same redirect rules and the same errors as before.

### R-AUDIOLOAD-2: One file identity

1. The entry keeps the length, the `ETag` header and the `Last-Modified` header of the file. A response with a different
   value removes all the parts.
2. The player then gets an error and prepares the item again at the same position. It never decodes the parts of two
   files as one file.
3. After the second change in one play, the item plays with no cache. A server that makes a different file for each
   request then does not stop the playback.

### R-AUDIOLOAD-3: Playback with no cache

1. The router `AudioSourceFactory` gives the cache only to a queue item with an HTTP address that is not HLS and not a
   video type. Each other item keeps the usual Media3 source.
2. When the player finds a video track, or the cache cannot write, the entry goes away. The reader continues from the
   network at the same position.

### R-AUDIOLOAD-4: The moodbar reads the entry

1. `Moodbars` reads the loaded parts of the entry and gives the crate the bytes with their position. It makes no request.
2. The app does not use `neededRanges()` of the crate, because the loader gets the first missing part from the start
   (R-AUDIOLOAD-1 item 4).
3. A change of the file identity removes the colors, and the calculation starts again.

## Acceptance Criteria

Mechanical: `AudioCacheTest`, `AudioCachePlaybackTest`, `AudioCacheDownloadTest` and `AudioCacheCorrectionsTest` have
the checks 1 to 4 of musicindex ADR 0176, section "Mechanical, in each app". `MoodbarsTest` has the checks of
R-AUDIOLOAD-4.

Emulator, by an agent: a track change with the network off, and a second play with no request.

## What This Record Leaves Open

The load of the full track on a mobile network (musicindex ADR 0176 open point 3).
