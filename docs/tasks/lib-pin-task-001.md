# Lib Pin Task 001: The Song Payload Of The Player Lines And The Undo Time

Owners: musicindex ADR 0173 R-PLAYERLINK-4 item 1, musicindex ADR 0139, musicindex ADR 0117 R-CORE-1.
Status: done, 2026-12-27.

## Goal

The app uses the binding of musicindex-lib `50c84f355b2dcde2612602f0d07da31b287535db`.

- In a live stream, the player lines and the Info menu use the song that plays. They never use a different song with the
  same title. A song with no recipients also has its lines.
- The undo of a pill gives the time of the undo to the binding.

## Files to read

- `/home/citizen/.agents/skills/asd-ste100/SKILL.md` for each comment and text
- `/home/citizen/build/musicindex-lib/docs/tasks/player-line-task-002.md`, the rules of `song_payload`
- `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt`, from `private fun playInfo` to the end
- `app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt`
- `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt`, `fun undo`
- `app/src/test/java/org/rainbrook/rainbrook/library/PillCasesTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt`, the tests of the live song and of `playInfo`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Live song of the player | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | `playInfo` gets the payload from `songPayload`. |
| Kept feeds of the live songs | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt | One answer already serves the boost record and the player lines. |
| Undo of a pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | `undo` gives the time. |
| Pill cases | extend | app/src/test/java/org/rainbrook/rainbrook/library/PillCasesTest.kt | It reads the new events. |
| Binding build | extend | scripts/build-musicindex-ffi.sh | It gets the new revision. |

## Rules

1. Set `lib_revision` in `scripts/build-musicindex-ffi.sh` to the revision above. Then run
   `MUSICINDEX_LIB=/home/citizen/build/musicindex-lib scripts/build-musicindex-ffi.sh`.
   If the script cannot run in your sandbox, stop and report that. Do not change the generated files.
2. In `playInfo`, `payload` for a live stream comes from `pairing.songPayload(track, currentValueEnded)`.
   `trackSongSelect` and `playerSongFeed` get that payload. The two calls select a song and make no payment.
   Correct the comment above `playInfo`, because it names the payload of a manual boost.
3. The manual boost target keeps `pairing.manualPayload`. Do not change it.
4. `BoostFeeds` does not change. Make sure that the app sends one feed request for the boost record and the player lines.
   If a test does not prove that now, add one.
5. `LibraryContent.undo` sends `PillEvent.Undo(number, clock().toULong())`.
6. `PillCasesTest` reads `now_ms` of `undo`, and the event `bell_on` with `undo`, `title`, `time` and `now_ms`. One function
   reads `time` for the two events.
7. The app does not use `PillEvent.BellOn` or `startTimeText` in this task. Add no code for them outside the test.

## Acceptance criteria, mechanical

1. All shared case tests pass with the new revision.
2. `AutoBoostModelTest`: a live song with no recipients and with a feed GUID has a song feed in `playInfo`, and the manual
   target is absent.
3. `AutoBoostModelTest`: a kept payload that agrees only by the title of the relay track, with no artist, gives no song and
   no song feed in `playInfo`.
4. `AutoBoostModelTest`: one feed GUID gets one feed request for the record and the lines.

## Checks

Use only one Gradle run at a time:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches \
  ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process \
  ./gradlew --offline --project-cache-dir build/gradle-project-cache testDebugUnitTest \
  --tests '*PillCasesTest' --tests '*AutoBoostModelTest' --tests '*PlayerLineCasesTest'
```

- Do not commit. Do not change `AGENTS.md`, `docs/`, `.claude/` or a different repository.
- Put temporary files of more than 100 MB in `build/`, and delete them at the end.
- At the end, report the changed files, the checks and each gap.
