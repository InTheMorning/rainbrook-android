# Task live-push-002: The Start Event With Its Target, And Two Lib Texts

- Status: done
- Date: 2026-12-27
- Owning decision: musicindex ADR 0172 R-PUSH-9 items 4, 9 and 10, R-PUSH-10 item 10 and R-PUSH-11 item 10, and
  musicindex ADR 0117 R-CORE-1
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The binding moves to musicindex-lib `d2d1569bc1b5ae7c45c0440232db10bbb1394753`. The push work of
[task live-push-001](live-push-task-001.md) is in the working tree and is not in a commit. Change it in place.

The main session already changed the pin and the list of the case files in `scripts/build-musicindex-ffi.sh`. Run that
script first with `MUSICINDEX_LIB=/home/citizen/build/musicindex-lib`.

## Work

### 1. The start in `push/PushCenter.kt`

`PushRegistrationEvent.Start` now has `target: PushTarget?`. The crate applies that target before a retry, so the center
sends no `Target` before `Start` at an open.

- At each open, the center reads the push services and the permission, applies the new `PushInputs` to `PushChoices`, and
  sends the artist switch when it changed. Then it sends one `Start` with the present target. After that,
  `reconcile()` operates as now.
- The target of `Start` is null while `PushCatalog.baseKnown` is `false`. The crate then waits for a `Target` event.
  Thus set the field `target` to null at that `Start`. If you do not, the first known target can be equal to the
  old one, no `Target` event goes to the crate, and the crate waits without an end.
- `PushTarget.base` is null only when the node is read and has no push sender. Keep `baseKnown`.
- Remove the parameter `register` of `reconcile` when no caller needs it. The UnifiedPush registration must still occur
  one time for each open.
- `PushView.feedsKnown` is now `false` while the node has no push sender. The app adds no condition of its own.

### 2. The tests in `PushCenterTest`

- A launch with a stored registration, a stored bell and a known node sends no `DELETE`. After the address comes, the
  stored registration has the same ID. Make the stored text with a first center in the same test.
- The same launch with `baseKnown = false` sends no request. When the same base becomes known, the center continues: the
  state is `ON` after the address comes, with no `DELETE`.
- After a failed registration request, an open with the permission off sends no `POST` and no `PUT`.
- `PushRegistrationCasesTest` reads the optional `target` of the event `start`.

### 3. The notification in `push/PushNotifier.kt`

| `feedTitle` | `liveItemTitle` | Title | Text |
| --- | --- | --- | --- |
| text | text | "FEED is live" | the live item title |
| text | empty | "FEED is live" | "Live now" |
| empty | text | "ITEM is live" | "Live now" |
| empty | empty | none | "Live now" |

The string `push_title_live_now` gets the name `push_live_title` and the text **%1$s is live**. The French draft
**%1$s est en direct** stays. `PushNotifierTest` examines the four rows in English and French.

### 4. The log name of a boost skip

Delete `boostSkipLogName` of `boost/BoostText.kt` and use the function of the binding. Delete the test
`eachSkipReasonHasItsLogName`, because the case file of the lib has these names. Add `status-text-cases.json` to
`BoostTextTest` for the operation `skip_log_name` only. An operation that is not in that test has no effect.

### 5. The text of a stream start error

`streamStartErrorMessage(error, language)` of the binding gives the text of `StreamStartError.CouldNotPlay`. Delete the
string `stream_could_not_play` in each language folder. `MainActivity` keeps a code and not a sentence, so the text
changes with the language. The text of the code `LOAD_ERROR_UNPLAYABLE_ITEM` stays in the app. Replace
`playbackErrorResource` with one function that gives the finished text from the code and the language. Search for other
app texts of the cases `NoResponse` and `Ended`, and use the binding for them. Run
`stream-start-error-cases.json` in `PlaybackStateTest`.

### 6. The case files

`app/build.gradle.kts` gives the two new case files to the tests, with the pattern of the present push case files.

## Rules

- Write no event, effect, address, message, secret or exception text of the push work in a log.
- Do not change `docs/`, `AGENTS.md`, `.claude/`, `build/line-tree` or a different repository. Do not commit.
- Put temporary files of more than 100 MB in `build/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Push center | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushCenter.kt` | `Start` gets the target. |
| Notification | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushNotifier.kt` | The title and the text change. |
| Case file reader of the tests | reuse | `app/src/test/java/org/rainbrook/rainbrook/push/PushRegistrationCasesTest.kt` | It has `readPushCases`. |
| Playback error text | extend | `app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt` | The binding gives the text. |

## Acceptance criteria

Mechanical:

1. The tests of parts 2 to 5 pass.
2. No file in `app/src/main` has a function `boostSkipLogName` or the string `stream_could_not_play`.
3. This command passes:
   `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache assembleDebug testDebugUnitTest lintDebug`

There is no visual criterion. The main session does the check on the emulator (task live-push-001, manual check 1).
