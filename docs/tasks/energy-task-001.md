# Task energy-001: The Service Tick Runs Only While The Engine Plays

Date: 2026-12-16. Source: item E2 of the orchestrator brief
`~/build/musicindex-research/research_notes/performance/android-energy-defects-brief.md` (research commit `cbd0e1c`).
The brief is a request, not a binding rule. This task corrects a defect in one module, so it has no ADR.

## Goal

`playTick` in `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt` (lines 68 to 77) runs each second from
`onCreate` (line 247) to `onDestroy`. It also runs while paused, after Stop and with no item. Each run calls
`boost.refresh()` and `armBoostWait()`.

Make these changes:

1. The tick runs only while `engine.isPlaying` is true. Start it in the `onIsPlayingChanged` path (line 113). Remove
   it with `handler.removeCallbacks` when playback pauses or stops, and in `onDestroy`. Do not post it two times.
2. Each value that the tick updates is correct after a pause, after Stop and after a resume. These values are the
   on-demand play time (`OnDemandEvent.Played`), the boost heart state (`boost.refresh()`) and the boost deadline
   (`armBoostWait()`). Read `boost.refresh()` and `armBoostWait()` before the change. Send one last update when the
   engine stops playing, if a value needs it.
3. If a boost state must change while paused, arm one deadline with `handler.postAtTime` or `postDelayed` for that
   change. Do not use a tick each second.
4. Put the start and stop decision in a small class or function that a JVM unit test can call with no Android
   service. Example: a `PlayTickGate` that gets `isPlaying` changes and reports "start" or "stop".

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Playback service tick | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | Change when the existing tick runs. |
| Auto-boost model | reuse | app/src/main/java/org/rainbrook/rainbrook/boost | `refresh()` and the boost deadline already exist. Do not copy their logic. |

## Rules

- Write no Kotlin copy of a rule of a musicindex-lib crate (musicindex ADR 0117 R-CORE-1). Do not change
  `~/build/musicindex-lib`.
- Do not change files outside this list: `PlaybackService.kt`, a new file for the gate class in the same package, and
  tests in `app/src/test/java/org/rainbrook/rainbrook/player/`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Write comments in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- `/tmp` is a RAM disk. Put a file of more than 100 MB in `build/`. Delete your temporary files at the end.
- Run Gradle with the in-process Kotlin compiler, and stop the daemon after the run.

## Acceptance Criteria

Mechanical:

1. A JVM test shows that the tick does not run while paused, after Stop and with no item, and that it runs while
   playing (brief M2).
2. A JVM test shows that the on-demand play time and the boost heart state are correct after a pause and a resume
   (brief M3).
3. The gate passes:
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`, then
   `./gradlew --stop`.

Measured by the main session: N2 of the brief, with a log count on the emulator.

## Result

Done on 2026-12-16 by gpt-6.1-sol (medium). The main session read the diff and ran the gate.

- `PlayTickGate.kt` starts the tick on the change to playing and removes it on the change to paused or stopped.
  A second event with the same value posts no second tick.
- `playingChanged` in `PlaybackService.kt` holds the old pause path without a change: the last play time, the pause
  event and the saved resume position. `onDestroy` sends this path before `Leave`.
- While paused, the audio clock stops, so the boost heart and the boost deadline need no tick.
  `PlayTickGateTest` shows this with the real `AutoBoostModel` and `OnDemandPlays`.
- Criteria 1 to 3: met. The gate passed.
- N2, measured by the main session on the emulator on 2026-12-16: 599 tick callbacks in 10 min of pause before the
  change, and 0 after. Each commit had a debug build with a temporary `Log.i("EnergyTick")` in the tick. The station
  HeyCitizen Test Radio played. Then Library opened and the playback paused. The count is the log lines in the window.
