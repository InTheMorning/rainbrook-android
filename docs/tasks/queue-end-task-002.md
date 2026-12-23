# Task queue-end-002: The Player Top Bar And The Seek Bar End

Date: 2026-12-20. Source: the orchestrator session, after a comparison with the iPhone shot of Rainbrook d5fa886.

## Findings

1. The top bar of the player shows the track title for a queue item. Rainbrook ADR 0048 item 40, restated in ADR 0012
   R-LOOK-5 item 3, gives the name of the release or the playlist, and "Rainbrook" only when no name is known. This is
   a defect.
2. The seek bar shows a dot at its end. It is the stop indicator of the Material 3 slider, not the thumb. The thumb is
   at the start for 0:00. This is not a position defect. The iPhone bar has no dot, so the dot goes (ADR 0012).

## Work

1. `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt` near line 100: when `stationSource` is false, the
   title is the context title of the queue. When the context title is null or blank, the title is
   `stringResource(R.string.app_name)`. Add a parameter `contextTitle: String?` to `PlayerScreen`. A station source
   keeps `station`.
2. `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt` near line 354: give `queue.contextTitle`.
3. `PlayerScreen.kt` near line 139: give the `Slider` a `track` with `SliderDefaults.Track` and no stop indicator
   (`drawStopIndicator = null`). Keep the colors and the rest of the slider.
4. Add a Robolectric Compose test in `app/src/test/java/org/rainbrook/rainbrook/ui/`: a queue item with the context
   title "Test Playlist" shows "Test Playlist" in the top bar and not the track title. With no context title, the top
   bar shows "Rainbrook". Use an existing player screen test as the example if one exists (search for `PlayerScreen(`
   in `app/src/test`).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Player screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt | The top bar title and the slider track. |

## Acceptance Criteria

Mechanical:

1. The new test passes.
2. `scripts/check.sh` passes.

Visual:

1. At the end of the queue, the top bar shows the playlist name, and the seek bar has no dot at its end.

## Rules For The Delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree. Change only the files of this task.
- Run the focused tests with:
  `GRADLE_USER_HOME=$PWD/build/gradle-home env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline testDebugUnitTest --tests 'NAME'`
