# Live Task 012: The Bell Off Event Of The Binding

- Status: complete.
- Owner: musicindex ADR 0172 R-PUSH-11 items 4 and 11, and musicindex ADR 0140 R-LIVETAB-5. The lib part is in
  musicindex-lib `b6af870`, `docs/tasks/bell-off-pill-task-001.md`.
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary files. Do not
  change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that. The pin and the binding in
  `vendor/` are at `b6af870`.

## Goal

The crate decides which bell pill leaves when a bell changes to off. The app only sends the event. The crate also gives
no blank feed title, so the app has no check for one.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It sends `PillEvent.BellOff`. |
| Show name of a live row | extend | app/src/main/java/org/rainbrook/rainbrook/live/LiveModel.kt | `showTitle` loses its check for a blank title. |

## Rules

1. `LibraryContent.bellChanged` gives `feedGuid` to `PillEvent.BellOn`, directly after the number.
2. `LibraryContent.bellOff` sends `PillEvent.BellOff(feedGuid, clock().toULong())` through `pillEvent`, with no check of
   its own.
3. Remove the parameter `restoreBell` of `updatePill`. Remove the class `KeptBell`: `keptBell` is again a
   `Pair<ULong, suspend () -> Unit>?` with the number and `putBack`.
4. `showTitle` in `LiveModel.kt` is `feedTitle ?: title`.
5. **Remove** in `NotificationsScreen` calls `bellOff` now. Do not change that path.

## Mechanical criteria

1. `PillCasesTest` runs all cases of `pill-cases.json` of the binding, with `feed_guid` in `bell_on` and with the event
   `bell_off`. Each field name is in the case file at `vendor/musicindex-ffi/cases/pill-cases.json`.
2. `LibraryContentTest.bellOffEndsOnlyThePillForTheSameFeed` passes with no change.
3. `LivePodcastRowTest.theShowNameHasOneAccessibilityLinkAcrossItsText` uses the feed titles "Feed title" and `null`,
   because the crate gives no blank title.
4. `LivePushUiTest` or an existing test proves that **Remove** in `NotificationsScreen` calls `onBellOff` with the feed
   GUID. If a test proves this now, name it. If none does, add one.

There is no visual criterion.

## Test command

Run only one Gradle build at a time. Use this environment. A different one stops in `compileDebugKotlin`:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*PillCasesTest' --tests '*LibraryContentTest' --tests '*DownloadLibraryTest' --tests '*LivePodcastRowTest' --tests '*LivePushUiTest' --tests '*ListRunnerTest' --tests '*PageModelsTest'
```

Do not run `scripts/check.sh`. The main session runs it.
