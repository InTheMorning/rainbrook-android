# Seek Bar Task 003: The Lens Labels And The Second Try Of A Preload

Owner: musicindex ADR 0176 R-SEEKZOOM-1 item 5, ADR 0017 R-PRELOAD-3 item 2 (this task changes it).
Status: done.

## Goal

1. Each 5 s tick of the lens has its label. At present, a label that touches a different label goes away, and its tick stays.
2. The app tries a failed preload again one time, when the network returns or when 60 seconds of the current item remain.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment
- `docs/adr/0017-the-next-queue-track-loads-before-the-current-track-ends.md`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SeekLens.kt` (`LensMarks`) and `ui/SeekGesture.kt` (`State.Lens.marks`)
- `app/src/main/java/org/rainbrook/rainbrook/player/NextTrackPreload.kt`
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` (`updateNetworkPath`, `updateNextTrack`, `onCreate`)
- The tests `NextTrackPreloadTest.kt`, `audio/AudioCachePlaybackTest.kt` and `ui/SeekGestureTest.kt` in
  `app/src/test/java/org/rainbrook/rainbrook`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Lens state | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SeekGesture.kt | It selects the marks that show. |
| Lens | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SeekLens.kt | It draws each tick with its label. |
| Preload | extend | app/src/main/java/org/rainbrook/rainbrook/player/NextTrackPreload.kt | It counts the second try. |
| Playback service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It has the network state and the remaining time. |

## Part 1: The labels

1. `Mark` gets the field `seconds: Long`.
2. Add to `State.Lens`: `fun shownMarks(labelWidth: Double, gap: Double): List<Mark>`. The two arguments are fractions of
   the window width. `labelWidth` is the width of the widest label.
3. The function selects the first step of 5, 10, 15 and 30 seconds for which `labelWidth + gap <= step / 30`. If no step
   is sufficient, use 30. It returns the marks with `seconds % step == 0` whose centered label is fully in the window
   (`fraction - labelWidth / 2 >= 0` and `fraction + labelWidth / 2 <= 1`).
4. `LensMarks` uses one layout. It measures the labels and calls `shownMarks` with a gap of 4 dp. It draws
   the tick and the label of each shown mark at the same center. A mark that does not show has no tick. A label is never moved from its tick.
   Keep the tick size, the text style, the row height and the right-to-left behavior.

## Part 2: The second try

1. `NextTrackPreload` gets `fun retryFailure()`. When an item failed and had no second try, it permits one more
   `update` for that item. After a second failure of the same item, `retryFailure` does nothing.
2. The count starts again when a different item comes, and at `resetFailure`, `clear` and `update(null)`.
3. When the network path goes from not satisfied to satisfied, the service calls `retryFailure` and then
   `updateNextTrack()`. The callback can come before `nextTrackPreload` exists or after the service ends. Make it safe.
4. The service keeps a flag at a failure with more than 60 seconds remaining. `updateNextTrack` then
   calls `retryFailure` one time when 60 seconds or less remain, but only while `networkPathSatisfied` is true.
   A failure in the last 60 seconds waits for the network return. A stale flag must not apply to a different item.
5. Use the 60,000 ms limit of `canPreload` from one place.
6. Do not change the audio cache. A second preload opens a reader, and that reader starts the request again.

## Tests

Each criterion is mechanical. Each new test must fail without its change.

1. `SeekGestureTest`: use position 27.5 s of a 60 s item, `labelWidth` 0.095 and `gap` 0.015. The labels are 0:15,
   0:20, 0:25, 0:30, 0:35 and 0:40. The width 0.17 gives only the multiples of 10 s. A mark whose label
   does not fit at an edge is not in the list.
2. `NextTrackPreloadTest`: after a 404, `retryFailure` and `update` start one more preload. After the second 404,
   `retryFailure` and `update` start none. After `resetFailure`, a second try is possible again.
3. `AudioCachePlaybackTest`, through the service: the next track fails while its server gives an error. The server
   then operates. A call of the network callback (lost, then available) starts the preload again, and it is pending or
   loaded. Do not depend on the playback time. Use the real `networkCallback` field.
4. `AudioCachePlaybackTest`, through the service: a failure with more than 60 seconds remaining gets its second try
   after `engine.seekTo(engine.duration - 50_000)`, with the network path satisfied. Before the seek, it gets no second try.

## Documents

Do not change a document. The main session changes ADR 0017.

## Rules

- Make the smallest change. Do not add a dependency. Do not commit.
- Put temporary files in the folder of `$TMPDIR` and delete them at the end. Keep files of more than 100 MB in `build/`.
- Run the three test classes with this command:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --project-cache-dir build/gradle-home/project-cache testDebugUnitTest --tests '*SeekGestureTest' --tests '*NextTrackPreloadTest' --tests '*AudioCachePlaybackTest' --tests '*PlayerSeekRowTest'`
- Report the changed files, the test result and each rule that you could not follow.

## Results

- The gate passed on 2026-12-29.
- Emulator, release APK, 2026-12-29: each tick of the dark lens has its label (0:20 to 0:40).
- Emulator: the early load of the next track got a 404 at 09:44:12. The network returned, and the second try started at
  09:44:29.
- The second try when 60 seconds remain has only its unit test.
