# Moodbar Task 002: The Seek Bar And The Lens Show The Colors

Owner: musicindex ADR 0176 R-MOODBAR-2 and R-MOODBAR-3.
Status: done.

## Goal

The tall seek bar and the lens draw the colors of `Moodbars.colors` (`moodbar-task-001.md`).

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment
- `/home/citizen/.agents/skills/drunk-user-design/SKILL.md`
- `/home/citizen/build/musicindex/docs/adr/0176-the-phone-seek-bar-is-a-moodbar-from-one-audio-cache.md`
- `app/src/main/java/org/rainbrook/rainbrook/audio/Moodbars.kt`
- `ui/PlayerSeekRow.kt`, `ui/SeekLens.kt`, `ui/PlayerScreen.kt` (`Seek()`), `ui/AppFrame.kt`, and `MainActivity.kt`
  (`singleAudioFile`), all in `app/src/main/java/org/rainbrook/rainbrook`
- `app/src/test/java/org/rainbrook/rainbrook/ui/PlayerSeekRowTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Seek row | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt | It draws the bar. |
| Lens | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SeekLens.kt | `seekBand` draws the band of the bar and of the lens. |
| Colors | reuse | app/src/main/java/org/rainbrook/rainbrook/audio/Moodbars.kt | It publishes the colors. |
| Color columns | new | app/src/main/java/org/rainbrook/rainbrook/ui/MoodColumns.kt | Searched `ui/` and `cover/`. No code makes pixel columns from steps. |

## Rules

1. `MoodColumns.kt` has one pure function. It gets the parts, `moodbarStepsPerSecond()`, a start time, an end time and
   the number of pixel columns. It returns one ARGB value for each column. A column with no color is 0.
2. The color of a column is the mean of the steps that the column covers. When a column is smaller than one step, it has
   the color of the step at its center. A step at `n / stepsPerSecond` keeps that time, also when the duration of the
   player and the number of steps do not agree. No other color calculation occurs in the app.
3. A gap between two parts stays a gap. A part does not make a color for a time outside it.
4. `seekBand` gets the columns as an optional argument. It draws them from an image that is one pixel high, with no
   filter. The image has one pixel for each physical column of the band.
   - Before the cursor: the colors at full strength. A column with no color has the played gray.
   - After the cursor: the colors with an alpha of 0.42 on the background of the page, with no gray below them. A column
     with no color has the rest gray.
5. The rounded ends, the sizes, the cursor, the frame, the song marks and the right-to-left direction do not change.
   In the right-to-left direction, the start of the track is at the right.
6. The bar makes its columns again only when the parts, the range or the width change. A change of the
   position makes no new columns for the bar. The lens makes the columns of its window of 30 seconds.
7. `PlayerSeekRow` gets the colors as an optional argument. The gray colors of `SeekLook.GRAY` stay for each part with
   no color.
8. The player screen gives the colors only when their media ID is the media ID of the shown item. When `plain` is true,
   the look is `SeekLook.PLAIN`. When no value came yet for the shown item, the bar stays gray.
9. A different set of colors shows immediately. Add no animation.
10. The mini player and the full-screen video do not change. TalkBack reads the same texts as before.

Make the smallest change. Do not add a dependency.

## Tests

Each criterion is mechanical.

1. `MoodColumnsTest`: the mean of two steps in one column, one step in many columns, a gap, a part that starts in the
   window, a window before 0 and after the end, and an empty list.
2. `PlayerSeekRowTest`: pixels of the bar. One color before the cursor at full strength, the same color after the cursor at
   42 percent, a gap with each gray, and the right-to-left direction.
3. `PlayerSeekRowTest`: pixels of the lens show the steps of its window.
4. Colors of a different media ID do not show. With `plain`, the bar has the plain look.

## Rules for the work

- Do not change a document. Do not commit.
- Put temporary files in the folder of `$TMPDIR` and delete them at the end. Keep files of more than 100 MB in `build/`.
- Run the changed test classes, `EpisodeSongUiTest`, `FullScreenVideoTest` and `TalkBackSemanticsTest` with this command
  and one `--tests` for each class:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline --project-cache-dir build/gradle-home/project-cache testDebugUnitTest`
- Report the changed files, the test result and each rule that you could not follow.

## Results

2026-12-29, release APK on the x86_64 emulator: the bar and the lens show the colors, in the light and the dark theme.
The end of a fade-out has black steps. At 42 percent on the light theme, they look almost the same as a part with no colors.

The visual checks of musicindex ADR 0176 are open for the operator.
