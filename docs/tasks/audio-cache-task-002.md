# Audio Cache Task 002: Corrections After The Review

Owner: ADR 0018 and musicindex ADR 0176 R-AUDIOCACHE-1 to R-AUDIOCACHE-4.
Status: done (2026-12-29). The gate passed.

## Goal

The audio cache of `docs/tasks/audio-cache-task-001.md` is in the working tree and is not committed. A review found the
defects below. Correct each one, and add a test that fails without the correction.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment
- `docs/tasks/audio-cache-task-001.md`. Its rules stay valid, except where a rule below is different.
- `docs/adr/0018-one-loader-fills-the-audio-cache-of-each-track-file.md`
- `app/src/main/java/org/rainbrook/rainbrook/audio/`, `git diff app/src/main` and
  `app/src/test/java/org/rainbrook/rainbrook/audio/`
- The Media3 1.11.1 source in `/tmp/claude-1000/m3/src`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Cache entry | extend | app/src/main/java/org/rainbrook/rainbrook/audio/CachedAudio.kt | The corrections of the loader and of the file identity. |
| Cache | extend | app/src/main/java/org/rainbrook/rainbrook/audio/AudioCache.kt | The corrections of the locks and of the removal. |
| Data source | extend | app/src/main/java/org/rainbrook/rainbrook/audio/CachedAudioDataSource.kt | The file identity of one play. |
| Download worker | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadWorker.kt | The correction of the cancel. |

## Corrections

### The file identity

1. The file identity belongs to one prepared media source, not to one reader. `AudioSourceFactory` makes one identity
   holder for each `createMediaSource`, and each `CachedAudioDataSource` of that source uses it. The first open stores
   the version of the entry. A subsequent open with a different version gives `AudioFileChangedException`. This exception
   clears the holder, so the next `prepare` starts with the new file.
2. A version number is unique in the process. An entry that was removed and made again has a different version.
3. A reader that continues from the network after a write failure compares the total, the `ETag` and the
   `Last-Modified` of the network response with the identity that it had. A difference gives
   `AudioFileChangedException`. Its remaining length comes from the known total. After the second change in one play,
   there is no compare, because a server that makes a new file for each request must not stop the playback.
4. Before each write, make sure that the block file has all the bytes of its recorded ranges. Android can remove files
   of the cache folder while the app runs. If bytes are missing, remove the ranges of that block. Then load them again.
   A reader that finds no block file does the same and waits. It does not get zeros.

### The loader

5. The request thread catches each `Exception` and gives it to the waiting reader as an `IOException`. No exception of
   that thread stops the app. An invalid number in `Content-Range` counts as an unknown number.
6. A request that is at its end does not count as active in the selection. A new request always has a length of more
   than zero.
7. A response with a `Content-Encoding` other than `identity` has no usable byte positions. The entry goes to `REFUSED`,
   and the reader uses the direct source.
8. A server with no range support: after the first response that shows this, use one request with no end. When the mode
   needs no more data, the loader waits and keeps the connection open. It closes the connection when the item is not the
   current item and not the next item and has no reader. When that connection fails, a new request is correct.
9. A response with an unknown total that ends with no error gives the total, for the status 200 and also for 206.
10. An entry that the cache removed never loads again. Its scheduled retry does nothing. Two entries never write in one
    folder.
11. A position near `Long.MAX_VALUE` causes no overflow and no wait with no end.

### The threads

12. The main thread never waits for the disk. `setItems`, `isComplete`, `isRefused` and `refuse` use only a short lock or
    a concurrent map. No thread holds this lock during a disk or network operation. The lock of the entries can continue
    to protect the disk operations.
13. The cache tells the service when the current item becomes complete. The service then calls `updateNextTrack` on its
    handler, also during a pause. Remove the callback in `onDestroy`.

### The service and the downloads

14. A temporary refusal of a URL ends when the URL becomes the next item, before the router selects the source of the
    preload. It does not end again when that same preload becomes the current item. So one play has one source: the cache
    or the network.
15. A bounded `open` of the data source gives the length of the `DataSpec`, as `DataSource.open` in Media3 specifies.
16. A cancel of a download stops the wait for the cache and closes the reader. Use no thread interrupt, because an
    interrupt can also stop the store step or `center.send`. Keep the present cancel of the network call.
17. After a successful store, the outcome is `Stored`, also when a cancel comes later. The removal of the cache entry runs
    on the thread of the cache, after the outcome.

## Tests

Use the real `ExoPlayer` or the real `PlaybackService` where the row says so. Keep the present tests.

| Test | Proves |
| --- | --- |
| `PlaybackService` with two HTTP tracks: the server stops before the end of track 1, and track 2 plays | ADR 0176 check 2 |
| The file changes between two opens of one media source. The second open gives the exception, and no byte of the new file | 1 |
| Two changes in one play of `ExoPlayer` or the service: the item plays from the network | 1, 3 |
| A write failure after the start: the bytes continue. With a new file on the server, the exception comes | 3 |
| A deleted block file during the load: the reader and a download get the correct bytes | 4 |
| An invalid `Content-Range`, and a second reader at the end of a bounded request with no range support | 5, 6 |
| A gzip response plays from the direct source | 7 |
| A server with no range support sends each byte not more than one time after the first response, from start to end | 8 |
| A removed entry with a scheduled retry sends no request | 10 |
| `setItems`, `isComplete` and `isRefused` return while a different thread holds the entry lock | 12 |
| The completion during a pause starts the preload | 13 |
| A write failure in the first play, then the same URL as the next item: one source for the play | 14 |
| A cancel during the wait for the cache leaves no temporary file. A cancel after the store gives `Stored` | 16, 17 |
| A download falls back to the direct path after a changed file | 001 rule 26 |
| A candidate with a video type gets no cache, and `refuse` is permanent | 001 rules 19 and 24 |

## Checks

Use Gradle with `GRADLE_USER_HOME=$PWD/build/gradle-home`, `GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`,
`ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process` and
`--project-cache-dir build/gradle-home/project-cache --offline`. Run the tests of `audio`, `player` and `download`, and
the tests of `PlaybackService`. Run the new tests five times, because a race can pass one time. Do not commit. Do not
change `AGENTS.md`, `docs/README.md` or an ADR. Report each correction that you did not do and each test that you did not
write, with the reason.
