# Seek Bar Task 002: Corrections After The Review

Owner: musicindex ADR 0176 R-MOODBAR-3 and R-SEEKZOOM-1, ADR 0018 (the audio cache).
Status: done.

## Goal

The working tree has the uncommitted result of `docs/tasks/seek-bar-task-001.md`. A review found the defects below.
Correct each defect with the smallest change. The rules of task 001 stay in effect.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment
- `docs/tasks/seek-bar-task-001.md`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SeekGesture.kt`, `ui/PlayerSeekRow.kt`, `ui/SeekLens.kt`,
  `ui/PlayerScreen.kt`, `audio/AudioSourceFactory.kt`, `player/SourceOrder.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/SeekGestureTest.kt`, `ui/PlayerSeekRowTest.kt`,
  `audio/AudioCacheTest.kt`
- `/home/citizen/build/xcode/rainbrook/Rainbrook/Core/SeekPress.swift`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Seek gesture | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SeekGesture.kt | Defects 1 and 2. |
| Seek row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt | Defects 3 to 6 and 9. |
| Lens | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SeekLens.kt | Defect 8. |
| Audio file test | extend | app/src/main/java/org/rainbrook/rainbrook/audio/AudioSourceFactory.kt | Defect 7. |

## Defects

1. `SeekGesture.move` sets `movedTooFar` before the hold of the elapsed time. A move can arrive 400 ms or
   more after the press, before the hold ran. Then open the lens at the earlier position first. Apply the movement next. Bar 300 dp,
   item 600 s, press at 150 dp, move to 160 dp at 405 ms: the lens gives 301 s.
2. A movement of more than 8 dp starts a drag (task 001 rule 7), also when it is diagonal, for example 7 dp right and
   5 dp down. The drag then holds the parent. Rule 9 stays: a movement that starts vertical goes to the parent, and the
   bar does not seek. Decide by the larger component of the movement when it goes above the limit.
3. After a cancel because the range went away or the item changed, the remaining part of the touch does nothing. At
   present, the canvas goes away and the page can scroll. `PlayerScreen` consumes the remaining events of that touch
   while `blocksParent` is true, or the canvas stays until the end of the touch.
4. The haptic signal occurs one time for each lens. After a move opened the lens, the timeout gives no second signal.
5. A held arrow key on the tall slider gives one seek, at the release of the key, as the thin slider does. The TalkBack
   steps and `setProgress` continue to give one seek each.
6. During a drag and during the lens, `slider.value` has the shown position, so the semantic range agrees with the
   cursor, as before task 001. After a cancel it has the playback position.
7. `isSingleAudioFile` returns false for each HLS MIME type of `PLAYABLE_TYPES`, also when the URL has no
   `.m3u8`. Ignore the letter case and parameters such as `; charset=utf-8`. An MP3 URL with `audio/mpeg` stays true.
8. The lens popup does not cover the bar. When the space above the bar is too small, the panel becomes lower.
   First the window bar becomes less high, to a minimum of 24 dp. Then the time text becomes smaller. If the space is
   too small after that, the panel stays at the top of the window. It never covers the bar.
9. The thin slider keeps an old `draft` when the range goes away during a drag. Clear it.

Do not change a gesture value. Do not change the audio cache or `PlaybackService.kt`. Do not add a dependency.

## Tests

Each criterion is mechanical. Each new test must fail without its correction.

1. `SeekGestureTest`: the case of defect 1 with 301 s, the diagonal drag of defect 2, and a vertical start.
2. `PlayerSeekRowTest`: one haptic signal for defect 4, and one seek for a held arrow key. Also the range value in a drag,
   and the draft of defect 9.
3. `PlayerSeekRowTest`: a page that is scrolled down and has more content below. During the lens, a movement of 100 dp up
   and down does not scroll it. After the range goes away during a hold, the remaining touch does not scroll it.
4. `AudioCacheTest`: `isSingleAudioFile` for each HLS type of `PLAYABLE_TYPES` with `https://example.test/stream`.
5. The position calculation of the popup: with a small space above the bar, the bottom of the panel is not below the top
   of the bar.

## Checks

Use Gradle with `GRADLE_USER_HOME=$PWD/build/gradle-home`, `GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches`,
`ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process` (with `env`) and
`--project-cache-dir build/gradle-home/project-cache --offline`. Run the changed tests, `EpisodeSongUiTest`,
`FullScreenVideoTest` and `TalkBackSemanticsTest`. Do not commit. Do not change `AGENTS.md` or an ADR. Report each defect
that you did not correct.

## Results

- The nine defects are corrected, and the gate passed on 2026-12-29.
- Lint found two more errors: the source of the window width and the name of a modifier parameter. They are corrected.
