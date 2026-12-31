# List Runner View Task 001: One View For Each Batch Of Events

Owner: musicindex ADR 0117 R-CORE-1 (the crate makes the view, and the app only keeps it). The Orchestrator approved this
task on 2026-12-31 after a measurement.
Status: complete.

## Goal

`ListRunner` makes one view of the crate for each batch of events. It keeps its last view and uses it as the view before
the next batch.

At a cold start with no follows, the Library view was made 9 times. With 20 follows it was made 111 times. One view with 1020
tracks takes approximately 20 to 25 ms on the emulator. This task removes the views that the runner makes two times.
A subsequent task removes the views after an event with no change, when the crate reports a change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| List runner | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It makes each view of each list. |
| Runner tests | extend | app/src/test/java/org/rainbrook/rainbrook/search/ListRunnerTest.kt | It has bindings that record the calls. |

## Rules

1. The runner keeps the language of its last view. A view is current when its language is `language.value`.
2. `dispatch` and `send(build, after)` give the last view to `build` when it is current. If it is not current, the runner
   makes a new view, publishes it and gives it to `build`.
3. `after` gets the view that `loadNeeded` made. The runner does not make a third view.
4. The first value of the language flow makes no view when the view of the constructor is current. Each subsequent change of
   the language makes one view.
5. `loadNeeded` always makes one new view, also when the batch has no events. `sendNow`, `replace` and `need` do not change.
6. Only the constructor and the events dispatcher write the kept language.

## Files

Change only the two files of the table. Do not change `AGENTS.md`, this file or a binding class. Do not commit.
Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
Put temporary files of more than 100 MB in `build/`, and delete your temporary files at the end.

## Acceptance

Mechanical, in `ListRunnerTest`, with a binding that counts the calls of `view`:

1. After the constructor and the first collect of the language, the count is 1.
2. `dispatch` with one event adds 1.
3. `send(build, after)` adds 1. `build` gets the published view, and `after` gets that view and the new view.
4. A language change adds 1, and the published view has the new language.
5. A `dispatch` that runs after a language change, but before the collector, gives `build` a view in the new language.

Manual, with a temporary log that is not committed: the counts of a cold start on the emulator. The calculated values are 5
views with no follows, and approximately 107 with 20 follows.

## Checks

```bash
export GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*ListRunnerTest'
```

The main session runs the gate.

## Results

The gate passed on 2026-12-31. The counts come from the emulator with a release APK and a temporary log.

| Library | Follows | Views at a cold start, before | After | Views after the first open of the Library tab, before | After |
| --- | --- | --- | --- | --- | --- |
| 20 tracks | 0 | 9 and 9 | 6 and 5 | 13 | 11 |
| 1020 tracks | 0 | 9 and 9 | 5 and 5 | 13 | 11 |
| 20 tracks | 20 | 113 | 107 | 13 | 11 |
| 1020 tracks | 20 | 111 | 108 | 13 | 11 |
| 1020 tracks, second start | 20 | 108 | 104 | 13 | 11 |

A start can have one more `dispatch`, because the app can get the node options before or after the first catalog values. That
gives the counts 6 and 108.
