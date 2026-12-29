# Audio Cache Task 001: One Cache For The Audio Of Each Track File

Owner: musicindex ADR 0176 R-AUDIOCACHE-1 to R-AUDIOCACHE-4, ADR 0018 R-AUDIOLOAD-1 to R-AUDIOLOAD-3, ADR 0017.
Status: done (2026-12-29), with the corrections of audio-cache-task-002.

## Goal

A queue track loads one time into a cache on the disk. The player reads that cache. The start of the next track is in the
cache before the current track ends.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `/home/citizen/build/musicindex/docs/adr/0176-the-phone-seek-bar-is-a-moodbar-from-one-audio-cache.md`, the
  R-AUDIOCACHE rules and the section "How This Decision Is Checked"
- `docs/adr/0018-one-loader-fills-the-audio-cache-of-each-track-file.md` and ADR 0017
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`: `onCreate`, `listener`, `playTick`, `updateNextTrack`,
  `setQueueItem`, `playSource`, `onDestroy`
- `player/NextTrackPreload.kt`, `player/DropRetryPolicy.kt`, `player/SourceOrder.kt`, `player/MediaItems.kt`
- `download/DownloadWorker.kt`, `download/DownloadCenter.kt`
- The tests `NextTrackPreloadTest.kt`, `QueueEndTest.kt`, `download/DownloadHttpTest.kt`
- The Media3 1.11.1 source code in `/tmp/claude-1000/m3/src`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Atomic file write | reuse | app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt | It writes the index file of each entry. |
| Preload holder | extend | app/src/main/java/org/rainbrook/rainbrook/player/NextTrackPreload.kt | It gets the media source factory of the player, so it reads from the cache. |
| Retry policy | extend | app/src/main/java/org/rainbrook/rainbrook/player/DropRetryPolicy.kt | A changed file gets no retry. |
| Download transfer | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadWorker.kt | It reads a cached source through the cache. |
| Audio cache | new | app/src/main/java/org/rainbrook/rainbrook/audio | Searched `player/`, `download/`, `cover/`, `~/build/musicindex-lib` and Media3. `SimpleCache` loads a part two times with two readers (ADR 0018). |

## Rules

### The entry, `audio/CachedAudio.kt`

1. One entry is one folder in `cacheDir/audio`. The folder name is the SHA-256 of the source URL in hex.
2. The data is in block files of 1 MiB, with the block number as the name. The file `index.json` has the version, the
   URL, the total length or null, the `ETag`, the `Last-Modified`, the `Content-Type`, the loaded ranges and the time of
   the last play. An item that never played has the time 0.
3. Write the bytes first and add the range after the write. Write `index.json` after each full block, at the end of each
   request and at a change of the play time. Before a write of `index.json`, sync the changed block files. A damaged
   index, a different version or a missing block file removes the applicable data and gives no crash.
4. The loader has one active request. Each request runs on its own thread with a generation number. To go to a different
   position, start a new request and let the old thread close itself. Ignore the bytes of an old generation. Do not
   close a `DefaultHttpDataSource` from a different thread.
5. Put the selection of the next position in a pure function with a test. It gets the loaded ranges, the total, the
   waiting positions, the reader position and the mode. This is the sequence:
   1. The position of a waiting player reader. A request that is not more than 512 KiB before that position continues.
   2. Mode `FULL`: when the loaded data after the reader position is less than 1 MiB, load until 5 MiB are ahead. Then
      load the first missing part from byte 0.
   3. Mode `LARGE`, for a total of more than 256 MiB: start when less than 2 MiB are ahead of the reader and stop at
      8 MiB. Close the request while no data is necessary.
   4. Mode `EARLY`: the first missing part of the first 5 MiB.
   5. Mode `IDLE`, for each other entry: only the waiting positions.
   In `EARLY` and `IDLE`, a request for a waiting position stops when 256 KiB are ahead of the last read position.
   A download read uses the sequence of `FULL`, after a waiting player reader, for each total up to 256 MiB.
6. A request ends at the next loaded part. In `EARLY`, a request for the start ends at 5 MiB.
   In `FULL`, a request from byte 0 of an empty entry has no end, so `DefaultHttpDataSource` sends no `Range` header.
7. After the first response, the entry keeps the resolved URL in memory for its next requests. When that URL gives a 4xx
   status, try the source URL one time.
8. For each request after the first, send `If-Range` with a strong `ETag`, or else with `Last-Modified`. After each
   response, compare the total length, the `ETag` (with no `W/`) and the `Last-Modified` that the two responses have.
   The total comes from `Content-Range` or from the length of the full file. A different value is a changed file.
9. A server that answers 200 to a request with a start position has no range support. `DefaultHttpDataSource` then skips
   to the position. Remember this, and do not start a second request while a request before the position runs.
   An item with no known total also has no second request.
10. A changed file removes all the parts. Each open reader gets
    `AudioFileChangedException`, an `IOException`. The next open starts with the new file.
11. A failed request gives its original exception to a reader that waits for a position of that request. With no waiting
    reader, it is no failure (R-AUDIOCACHE-1 item 6). In `FULL`, the loader then tries again after 5, 10, 30 and then
    each 60 seconds. A waiting reader always starts a request immediately. A 4xx status gets no automatic retry.
12. An entry that cannot write, or that the caller refuses, goes to the state `REFUSED`. Its files go away. Its open
    readers continue with their own `DefaultHttpDataSource` at the same position. The same applies after the second
    changed file in one play, to an item with no range support above 256 MiB, and to a file with an unknown length that
    passes 256 MiB. A write failure stays for the current play only. A refused video URL stays refused in this process.
13. In `LARGE`, the entry can remove full blocks more than 8 MiB before the reader position, but only when the cache is
    above its limit. The first block stays.

### The cache, `audio/AudioCache.kt`

14. One object for the process, from `RainbrookApplication`. All its functions can run on each thread. The reading of the
    folder at the start runs outside the main thread.
15. `setItems(current, next, playing)` gives the roles. The current item gets the mode `FULL` after its first `playing`
    value of true, and `LARGE` above 256 MiB. It keeps the mode during a pause. A current item that did not play stays
    in `IDLE`, so a start of the app loads no full track. The next item gets `EARLY`. Each other entry gets `IDLE`, and
    its load stops. The first `playing` value of an item writes its play time.
16. The limit is 512 MiB. Above the limit, remove the entry with the oldest play time. Never remove the current item, the
    next item or an entry with an open reader.
17. `isComplete(url)`, `refuse(url)`, `isRefused(url)`, `has(url)` and `openDownload(url)` are the other functions. Add a
    function only if the app or a test calls it.

### The data source and the router, `audio/CachedAudioDataSource.kt` and `audio/AudioSourceFactory.kt`

18. `CachedAudioDataSource` extends `BaseDataSource`. `open` waits until the first byte is loaded or fails. It gives the
    length, or `C.LENGTH_UNSET` when the total is unknown. A position after the end gives
    `ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE`. `getUri` gives the resolved URL, and `getResponseHeaders` gives the
    `Content-Type`. Do not send the request headers of Media3 to the server, because `Icy-MetaData` changes the data.
    An interrupt of the Media3 loader gives `InterruptedIOException`.
19. `AudioSourceFactory` implements `MediaSource.Factory`. It has two `DefaultMediaSourceFactory` objects with the same
    retry policy: one with the cache and one as before. `usesAudioCache(item)` is true when the media ID starts with
    `queue:`, the scheme is `http` or `https`, `Util.inferContentTypeForUriAndMimeType` gives `C.CONTENT_TYPE_OTHER`, the
    type of the item or of its candidate for that URL does not start with `video/`, and the cache does not refuse the URL.
20. The player and `NextTrackPreload` use this factory.

### The service

21. `updateNextTrack` starts the preload when the current item is loaded or when 60 s or less of it remain. For a current
    item in the cache, "loaded" is `isComplete`. For a file it is always true. For each other item, it is the present
    condition of `bufferedPosition`. The condition `STATE_READY` and the known duration stay. The preload and the role
    `next` start together. The role `next` goes away when the next item changes or the service clears the preload.
    An item with a download never gets the role `next`.
22. The service calls `setItems` at each new item, each source change, each change of `playWhenReady`, each change of the
    next item and at `onDestroy` with no items.
23. `onPlayerError` with `AudioFileChangedException` in its causes: call `engine.prepare()` at the same position and
    return, before the source order and the limits. `DropRetryPolicy` gives `C.TIME_UNSET` for this exception.
24. When a queue item in the cache has a selected video track, call `refuse` for its URL.
25. An error of a source with no cache and an error of a source in the cache give the same `SourceFailure`.

### The downloads

26. `DownloadHttp.transfer` reads a job through the cache when `has(job.audioUrl)` is true and the total is known and not
    more than 256 MiB. It reads from byte 0 to the end into the temporary file, with progress. The loader gets the missing
    parts one time. An `InvalidResponseCodeException` gives `Failed` with the status and the `Retry-After` header.
    A changed file or a refused entry deletes the temporary data and uses the present download path. A cancel closes the
    reader.
27. After the store of the download, remove the entry, but not while it is the current item or has an open reader. In that
    condition, the usual removal gets it later.
28. The removal of a download writes nothing to the cache.

Do not calculate a color, and do not add a setting or a shown word. Make no change to an HLS source, a station, a live
item or a video. Do not add a dependency.

## Tests

Use `com.sun.net.httpserver.HttpServer` as the present tests do. The server records the range and the sent bytes of each
request. It must support `Range` and `If-Range`.

| Test | Proves |
| --- | --- |
| The selection function: seek, gap before the seek, large, early, idle, no range support | rule 5 |
| `ExoPlayer` plays a file to its end, the sent bytes equal the file length, and a second play sends no request | ADR 0176 check 1 |
| The early load sends only 5 MiB of a larger file, then the item plays after the server stops | ADR 0176 check 2 |
| A file larger than 5 MiB with a needed part at its end: the data source reads the start and the end, then only the gap loads | rules 5 and 6 |
| A server with a new `ETag` after a break: no reader gets bytes of the two files, and the player plays the new file | ADR 0176 check 3 |
| A second change in one play uses no cache | rule 12 |
| The removal keeps the current and the next item and removes the oldest play first. Use a small limit in the constructor | ADR 0176 check 4 |
| Two readers at the same time send each byte one time | R-AUDIOLOAD-1 |
| A failure of a later part gives no error before a reader waits for it. A 404 gives `SourceFailure.Http(404)` | rules 11 and 25 |
| A folder that cannot be written plays with no cache | rule 12 |
| A new `AudioCache` object on the same folder reads the stored parts | rule 3 |
| A download of a partly cached source requests only the missing parts and gives the same bytes. A 429 gives its header | rules 26 and 27 |
| The router uses no cache for HLS, video, station, live item, downloaded file and refused URL | rule 19 |

## Checks

Use Gradle as `scripts/check.sh` does, with these settings: `GRADLE_USER_HOME=$PWD/build/gradle-home`,
`GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`, `ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process` and
`--project-cache-dir build/gradle-home/project-cache --offline`. Run the new tests, `NextTrackPreloadTest`, `QueueEndTest`,
`SourceOrderTest`, `DropRetryPolicyTest` and `DownloadHttpTest`. Do not commit. Do not change `AGENTS.md` or an ADR.
Report each rule that you did not do and each rule that does not fit Media3.

## Results

- The gate passed on 2026-12-29.
- Emulator, release APK, tracks of 60 to 67 seconds at 320 kbit/s: the player and the preload loaded each byte one time.
- Emulator: with the network off after the load, track 2 started after track 1 with no request.
- Emulator: a second play of track 1 in a new process sent no request.
- Emulator: the early load of track 3 failed with the network off. The network came back during track 2, and the app did
  not try the early load again. Track 3 loaded at the track change, after a wait for data.
