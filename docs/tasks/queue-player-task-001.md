# Task queue-player-001: The Pin Of ba3536a And The Relay Display Session

Date: 2026-12-11. Source: the orchestrator session, brief
`research_notes/client-apps/queue-and-player-android-brief.md` in `~/build/musicindex-research` at commit `92ee270`,
work items 1 and 3. Owners: musicindex ADR 0117 R-CORE-1, Rainbrook ADR 0008, ADR 0011, ADR 0018 and ADR 0028 rule 13.
The crate rules are in `docs/tasks/api-task-026.md` of `~/build/musicindex-lib`, section "The relay display session".

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Relay display session | reuse | scripts/build-musicindex-ffi.sh | `DisplaySession` of musicindex-lib `ba3536a` has the rules. The pin moves. |
| Playback service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It keeps the timers of the waits and sends each fire. |
| Shown lines | reuse | app/src/main/java/org/rainbrook/rainbrook/relay/ShownTrack.kt | The data class `ShownTrack` moves with no change to `relay/ShownTrack.kt`. |

## Goal

1. The binding comes from musicindex-lib `ba3536af401c343f61b2f705c4539fb27a36fa3b`.
2. `PlaybackService` uses `DisplaySession` of the binding. The app has no Kotlin rule for the relay display.

## Design

- In `scripts/build-musicindex-ffi.sh`, set `lib_revision` to the full hash above. Add these case files to
  `case_files`: `api/cases/player/queue/iphone-queue.json` and `api/cases/player/queue/iphone-queue-no-context-title.json`.
  Task 002 uses them.
- Move `ShownTrack` to the new file `relay/ShownTrack.kt` with no change. Delete `relay/TrackDisplayModel.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/relay/TrackDisplayModelTest.kt`. Delete `Cancelable` if no other file uses
  it. musicindex-lib runs each case of that test against the crate (`stream/cases/display-session-cases.json`).
- In `PlaybackService`:
  - `startRelay` makes `DisplaySession(event)` and keeps it in place of the model.
  - A relay update gives `DisplayEvent.Relay(update, player.totalBufferedDuration / 1000.0)`. An ICY text gives
    `DisplayEvent.IcyText(text)`.
  - For each `DisplayWait` of a result, post a `Runnable` on `handler` after `milliseconds`. The `Runnable` sends
    `DisplayEvent.Fire(id)` to the same session, only while that session is the current session. Keep the posted
    `Runnable` objects, so that `stopRelay` removes each of them.
  - When `result.changed` is true, read `session.view().shown` and call `showTrack` with
    `ShownTrack(shown.artist, shown.title, shown.artworkUrl, CoverSource.Relay)`, or with null.
  - `stopRelay` removes the posted `Runnable` objects and closes the session. Keep the sequence of the client close.
  - Keep the log lines "Relay ... arrived" and "Show: ...".
- Use the Kotlin names of the generated binding in `vendor/musicindex-ffi`. Read the doc comments in
  `ffi/src/stream.rs` of musicindex-lib at `ba3536a` with `git -C ../musicindex-lib show ba3536a:ffi/src/stream.rs`.
  The working tree of musicindex-lib has changes that are not part of `ba3536a`. Do not read it.

## Rules For The Implementer

- Read `~/.agents/skills/asd-ste100/SKILL.md` first. Write each comment in ASD-STE100.
- Change only the files of this task. Do not commit. A delegate does not commit.
- If a choice is not in this file and it changes the behavior, stop and report it.

## Acceptance Criteria

Mechanical:

1. `relay/TrackDisplayModel.kt` and its test do not exist. `grep -rn "IcySync\|trackLinesSelect\|displayDelayMilliseconds"
   app/src/main` gives no line.
2. `scripts/check.sh` passes.

Visual (the main session does the walk on the emulator):

1. On the HeyCitizen station, the artist and the title change at the time of the audio.

## Result

The binding pin is `ba3536af401c343f61b2f705c4539fb27a36fa3b`.
`PlaybackService` uses `DisplaySession` for relay updates, ICY text and timer fires.
The service keeps each posted timer and removes the timers before session closure.
Each timer checks that its session is current before it sends a fire.
The client close sequence and the relay and display log lines stay the same.

The change extends `PlaybackService` and reuses the binding session.
No new component was added.
`ShownTrack` moved without a change to its data class.
`Cancelable` had no other users and was deleted with `TrackDisplayModel`.

Changed files:

- `scripts/build-musicindex-ffi.sh`: changed the pin and added the two queue case files.
- `app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt`: uses the binding session and keeps its timers.
- `app/src/main/java/org/rainbrook/rainbrook/relay/ShownTrack.kt`: added the moved data class.
- `app/src/main/java/org/rainbrook/rainbrook/relay/TrackDisplayModel.kt`: deleted.
- `app/src/test/java/org/rainbrook/rainbrook/relay/TrackDisplayModelTest.kt`: deleted.
- `docs/tasks/queue-player-task-001.md`: recorded this result.

Checks:

- The model file and its test file were removed.
- `rg -n 'IcySync|trackLinesSelect|displayDelayMilliseconds' app/src/main` found no matches.
- The generated Kotlin binding has the `DisplaySession` and `DisplayEvent` names used by the service.
- The two queue case files are in `vendor/musicindex-ffi/cases`.
- All 181 unit tests passed, with no failures, errors or skipped tests.
- The base component guard and `git diff --check` passed.
- The required gate exited 0. Its output ended with:

  ```text
  BUILD SUCCESSFUL in 3m 35s
  57 actionable tasks: 19 executed, 38 up-to-date
  Configuration cache entry reused.
  ==> All checks passed
  ```

  Command: `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh`
  Log: `/tmp/rainbrook-queue-player-001-gate.log`.

Open point: the visual check of HeyCitizen audio timing remains open.
`adb devices` found no connected device or emulator.
No commit was made.
