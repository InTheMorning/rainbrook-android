# Make A Library View Only After A Change

- Status: complete
- Owner: musicindex ADR 0117 R-CORE-1
- Request: orchestrator, step B of the Library view measurement, 2026-12-31

## Goal

With 20 follows, the runner makes approximately 107 Library views at a cold start, and 20 of the 103 views after a single
event are different from the view before them. `LibraryModel.viewRevision()` of the binding now reports a change. The
runner makes a Library view only when the revision or the language is different from that of the last view.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| List runner and Library binding | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | They make each Library view. |
| Runner tests | extend | app/src/test/java/org/rainbrook/rainbrook/search/ListRunnerTest.kt | It has bindings that count the calls of `view`. |

## Rules

1. `ListBinding` gets the function `viewRevision(): ULong?` with the default `null`. `LibraryBinding` gives
   `model.viewRevision()`. `null` means that the binding reports no change, and the runner then always makes a view.
2. The runner keeps the revision of its last view with the language of that view.
3. `loadNeeded` makes no view when the revision is not null, the revision is equal to the kept revision, and the kept
   language is equal to `language.value`. It then returns the published view and does not write `state`.
4. The runner reads the revision before it calls `view`. A change between the two calls then causes one more view and
   never a missed view.
5. `replace` always makes a new view, because the revision of a different binding object starts again.
6. A language change makes one view, also with an equal revision.
7. Only the constructor and the events dispatcher write the kept values. The effects of an event always run, also when the
   runner makes no view.

## Files

Change only the two files of the table. Do not change `AGENTS.md` or this file. Do not commit.
Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
Put temporary files of more than 100 MB in `build/`, and delete your temporary files at the end.

## Acceptance

Mechanical, in `ListRunnerTest`:

1. With a binding that gives a revision, an event with an equal revision adds 0 calls of `view`, and its effects run.
2. An event with a new revision adds 1 call, and the published view is the new view.
3. `dispatch` and `send(build, after)` with an equal revision add 0. `after` gets the published view two times.
4. A language change with an equal revision adds 1.
5. `replace` with a binding that has an equal revision adds 1, and the published view is that of the new binding.
6. A binding with the default `viewRevision` keeps its counts. The tests of task 001 pass with no change.
7. A test with the real `LibraryBinding`: an event that changes nothing gives an equal revision and keeps the same view
   object, and the addition of a track gives a new view.

Manual, with a temporary log that is not committed: the view counts of a cold start on the emulator with 20 follows.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*ListRunnerTest'
```

The main session runs the gate.

## Results

- The seven acceptance tests are in `ListRunnerTest`, and they pass.
- The delegate measured a cold start with 20 follows on the emulator: 25 views with 20 tracks, and 23 views with 1020
  tracks. Before this task, the two numbers were 107 and 108.
