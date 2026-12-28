# Task heard-undo-001: End The Undo Of Mark As Heard At A Node Change

- Status: done (2026-12-28)
- Date: 2026-12-28
- Owning decision: musicindex ADR 0174 R-NOTICE-2 and ADR 0157
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

## Goal

The record of **Mark as Heard** is only in the memory of `LibraryModel`. A node change makes a new model, so an **Undo**
after the change does nothing. The undo and its pill must end at the node change.

At a node change, `LibraryContent.kt` sends `PillEvent.Action` for `Kept.Heard`. In `../musicindex-lib/api/src/pill.rs`,
`Action` ends only a pill with no end time, and it does not end the pending undo. The iPhone app has the correction in
commit `8384ba6` of `~/build/xcode/rainbrook`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Library content | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It replaces the model at a node change. |
| Library content test | extend | `app/src/test/java/org/rainbrook/rainbrook/library/LibraryContentTest.kt` | It has a node change test with a pill. |

## Steps

1. Write the tests first, in `LibraryContentTest`. Use the node change of the test before `replacementModelKeepsArtistPushReadsOn`
   and the follows bytes with a curator in the test of commit `8384ba6`. Run the tests before the correction, and
   keep the failure output for the report.
2. In the `runner.replace` block, replace the `PillEvent.Action` line. When `kept` is `Kept.Heard`, send
   `PillEvent.Undo` with `removalUndo` and the time now, and ignore the events that `updatePill` returns. Keep this
   step before the step of the Library batch.
3. Correct the comment above the line, if necessary.

## Mechanical criteria

Each case marks a row as heard, then changes the node.

1. With the usual pill on the screen, the pill leaves.
2. With `UndoPillTime.UntilNextAction`, the pill leaves.
3. When the pill left after 10 seconds, the pending undo also ends. If `LibraryContent` has no public value that shows
   this, add no public value. Find the caller of the system undo and use its path, or report that no path exists.
4. With the pill of an addition to the queue above it, the addition pill stays with its undo, and the pill of
   **Mark as Heard** does not come back after the addition pill ends.
5. With the pill of a Library batch above it, the two pills leave, and the added items stay.
6. In each case, the row stays marked as heard in the new model.
7. The pill of a different removal, such as a queue removal, stays at a node change, and its **Undo** puts the item back.

## Limits

- Do not commit. Change only the two files of the table. Do not run `scripts/check.sh`.
- Run one Gradle build at a time with this command:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*LibraryContentTest*' --tests '*LibraryUndoTest*'`
- Put temporary files in `build/`, not in `/tmp`. Delete them at the end.
- Report the failure output before the correction, the changed files and each point that you did in a different way.

## Result

- Three tests failed before the correction: the visible pill, the covered pill and the Library batch.
- Criterion 3 has no test. After the pill leaves, `LibraryContent` shows the pending undo to no caller, and Android has
  no system undo. The person thus sees no difference. The same `PillEvent.Undo` ends that undo also, because the
  condition examines `kept` and not the pill.
