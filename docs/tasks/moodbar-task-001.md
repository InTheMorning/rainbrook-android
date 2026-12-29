# Moodbar Task 001: The Colors Of The Item That Plays

Owner: musicindex ADR 0176 R-MOODBAR-3, R-AUDIOCACHE-1, R-AUDIOCACHE-3 item 2 and R-MOODCRATE-1. ADR 0018.
Status: done.

## Goal

While a track file plays, the app gives its bytes to the object `Moodbar` of the binding and publishes the colors.
This task draws nothing. `moodbar-task-002.md` draws the colors.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment
- `/home/citizen/build/musicindex/docs/adr/0176-the-phone-seek-bar-is-a-moodbar-from-one-audio-cache.md`
- `/home/citizen/build/musicindex-lib/moodbar/README.md` and `ffi/src/moodbar.rs` in the same repository
- `vendor/musicindex-ffi/kotlin` (the generated class `Moodbar`)
- `docs/adr/0018-one-loader-fills-the-audio-cache-of-each-track-file.md`
- `app/src/main/java/org/rainbrook/rainbrook/audio/` (all files), `PlaybackService.kt`, `RainbrookApplication.kt`,
  `library/AtomicFiles.kt`
- `app/src/test/java/org/rainbrook/rainbrook/audio/` (all files)

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Audio cache | extend | app/src/main/java/org/rainbrook/rainbrook/audio/CachedAudio.kt | It gives a snapshot, bytes and a signal. |
| Atomic file | reuse | app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt | It writes the record. |
| Color calculation | reuse | ../musicindex-lib/ffi/src/moodbar.rs | The crate owns the method. |
| Track file test | reuse | app/src/main/java/org/rainbrook/rainbrook/audio/AudioSourceFactory.kt | `isSingleAudioFile` selects the items. |
| Record store | new | app/src/main/java/org/rainbrook/rainbrook/audio/MoodbarStore.kt | Searched `audio/`, `library/` and `download/`. No store has a size limit for small files. |
| Moodbar calculation | new | app/src/main/java/org/rainbrook/rainbrook/audio/Moodbars.kt | Searched `audio/` and `player/`. No reader gives the bytes to the crate. |

## The interface for the screen

```kotlin
internal class MoodbarColors(val mediaId: String, val parts: List<MoodbarPart>, val plain: Boolean)
```

`Moodbars.colors: StateFlow<MoodbarColors?>`. `RainbrookApplication` holds one lazy `Moodbars`. `plain` is true when no
colors can come: the crate threw a `MoodbarException`, or the item has no cache and no local file. Stored colors that are complete
stay, also with no cache.

## Rules

1. One background thread with low priority does all calls of the crate and all file access of this task. No call of the
   crate, no record access and no wait occurs on the main thread or in the lock of `CachedAudio`.
2. `PlaybackService` gives the current item to `Moodbars` at each change of the item or of its source: a new queue item, a
   different format or version of the same item, the restored item at the start of the app, and no item. A service end
   gives no item. An item that is not a track file, or that has a picture track, gives no colors.
3. A `file:` item is read from its file. A cached item is read from `CachedAudio`. A `content:` item is plain.
4. For a cached item, `CachedAudio` gives a snapshot: the version, the identity and the loaded ranges. It gives the bytes of
   a loaded range only, and it never starts a request for `Moodbars`. When the bytes went away, the read gives null.
   `Moodbars` then calls `removeLoaded` for that range.
5. When the ranges change, `CachedAudio` signals `Moodbars`. The signal is cheap, and many signals before a pass give one
   pass. `Moodbars` compares the ranges with the last pass and calls `addLoaded` and `removeLoaded` for the
   differences.
6. A pass calls `nextRead` and `give` until `nextRead` gives null. Before each `give`, it examines if the item is still
   current. `give` needs a direct `ByteBuffer`. Use one direct buffer again, and make it larger only when necessary.
7. A pass publishes the parts at most four times each second, and one time at its end when they changed.
8. A different version of the cached file starts a new `Moodbar` with no record, and it deletes the stored record.
9. Do not call `neededRanges`. The loader already loads the first missing part from the start of the file after the
   data of the player (ADR 0018 R-AUDIOLOAD-1 item 4). Write this cause in one comment.
10. `MoodbarStore` keeps one file for each source in `cacheDir/moodbar`. The name is `AudioCache.name` of the URL or of
    the file URI. The file has a format version, the file length, the `ETag`, the `Last-Modified` value and the bytes of `record()`. For
    a local file, the last-modified time of the file is the identity.
11. At the start of an item, a stored record gives its colors immediately, also when the cache has no audio. When the
    identity of the audio is known and it differs from the stored identity (`AudioIdentity.differs`), rule 8 applies.
12. `Moodbars` stores the record when the moodbar is complete, when the item changes, and during a calculation at most one
    time in 30 seconds. It does not store an empty or an unchanged record.
13. The store has a limit of 20 MiB. Above the limit, it removes the record with the oldest play first, but not
    the current record. The start of a play sets the time of the record. A failed write or a damaged file changes nothing else.
14. When a moodbar is complete, write one line with `Log.i("Rainbrook", ...)`: the calculation time of the crate calls
    in milliseconds and the number of steps. Write no title, no URL and no ID.
15. Close each `Moodbar` object on the background thread.

Make the smallest change. Do not change the loader or the request rules. Do not add a dependency. Do not calculate a color.

## Tests

Each criterion is mechanical. Put them in `MoodbarsTest.kt` in the `audio` test folder. Use `AudioServer` of the
tests. Copy no audio file into the repository: the script `scripts/build-musicindex-ffi.sh` already copies
`tones-cbr.mp3`, `tones-vbr.mp3` and `tones-moov-last.m4a` to `vendor/musicindex-ffi/cases`.

1. A cached item gives colors while it loads and is complete at the end. The server sends each byte one time.
2. A second start of the same item with the server off and the audio cache empty gives the same colors from the record.
3. A server with a different file and a different `ETag` gives the colors of the new file only.
4. A file that is not MP3 or MP4 gives `plain`, and the playback does not stop.
5. A `file:` item gives the same colors as the cached item.
6. A fast change of two items publishes no colors with the media ID of the first item after the change.
7. The store removes the record with the oldest play above its limit and keeps the current record.
8. The service gives the current item to `Moodbars`, and a source change of the same item starts again.

## Rules for the work

- Do not change a document. Do not commit.
- Put temporary files in the folder of `$TMPDIR` and delete them at the end. Keep files of more than 100 MB in `build/`.
- Run the tests of the package `audio` with this command:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --project-cache-dir build/gradle-home/project-cache testDebugUnitTest --tests 'org.rainbrook.rainbrook.audio.*'`
- Report the changed files, the test result and each rule that you could not follow.

## Results

2026-12-29, release APK on the x86_64 emulator, with a real MP3 file of 279 seconds (5580 steps):

- The colors show while the file loads. After a seek ahead in a CBR file, colors show at the new position, and the part
  between is gray.
- After a seek ahead in a VBR file, colors show from the start of the file only, until the load gets to the position.
- The crate calls take 863 ms for VBR MP3, 870 ms for CBR MP3 and 724 ms for M4A. A record has 16.8 KB.
- With no server and no audio cache, the colors come from the record.
- An Opus file gets the plain bar.
- A panic of the crate gives the plain bar. No test has this case.
- An item above 256 MiB loads no extra parts for the colors.

Not checked: a phone, a downloaded file on the emulator, and a long episode.
