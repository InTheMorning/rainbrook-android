# Task queue-end-001: The End Of The Queue Cues The First Item

Date: 2026-12-20. Source: the orchestrator session.

Owner: Rainbrook ADR 0034 §The end of the queue, and musicindex-lib `docs/tasks/api-task-066.md` at
`bdee52543c481a5f0b0e1f9c0cd1970143016f3e`. The working tree already has the pin and the binding at that revision.
Do not change `scripts/build-musicindex-ffi.sh`, `AGENTS.md` or `vendor/`.

## Goal

After the last track of a playlist plays to its end, the player shows the first track at 0:00, paused. Play starts it.

## Work

1. `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`, `applyQueue` (near line 494): handle the new binding
   case `QueueResult.Cue` with its `item`. Load the item as the `Play` case does, at the position 0, with `prepare()` and
   no `play()`. Do not call `saveResume()` with the end position. Leave the on-demand play as `EndOfQueue` does.
2. The service loads a queue item in the `Play` case and in `showQueueItem` near line 360. When that item has no
   `durationSeconds`, a stored resume position can be at the end of the audio. When the audio duration is known and the
   resume position is at or after it, set the position to 0. Keep this check small.
3. The pin also changes the Library binding (musicindex ADR 0151). If the build fails outside the queue, correct only
   the compile error. Do not add the Podcasts segment. A later task does that.
4. Add a unit test of the cue case where the code permits it, for example a pure function that gives the start
   position and the play state for a `QueueResult`. Put it in `app/src/test/java/org/rainbrook/rainbrook/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Queue result handling | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | `applyQueue` gets the case `Cue`. |

## Acceptance Criteria

Mechanical:

1. `applyQueue` handles `QueueResult.Cue`: the item loads at 0, and the player does not start. Test: the new unit test.
2. `scripts/check.sh` passes.

Visual:

1. Play the last track of a playlist to its end. The player shows the first track at 0:00, paused, and Play starts it.

## Rules For The Delegate

- Write prose in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Leave the change in the working tree.
- Change only the files of this task.
- Run the focused tests with:
  `GRADLE_USER_HOME=$PWD/build/gradle-home env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline testDebugUnitTest --tests 'NAME'`
