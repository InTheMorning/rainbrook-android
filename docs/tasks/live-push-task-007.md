# Task live-push-007: A Push Service That Gives No Answer

- Status: done (2026-12-28)
- Date: 2026-12-28
- Owning decision: musicindex ADR 0172 R-PUSH-6 item 8 and R-PUSH-11 item 15 (musicindex commit `405369c`)
- Continues: `docs/tasks/live-push-task-006.md`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.

## Goal

A person selects ntfy but did not open ntfy before. Android then sends no broadcast to ntfy, and the app gets no
address and no error. After 30 seconds, the app tells the person to open ntfy one time.

## Base components

| Component | Status | Location | Reason |
|---|---|---|---|
| Push center | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushCenter.kt` | It sends the registration request and gets the answers. |
| Push services | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushServices.kt` | It knows the saved distributor. |
| Notifications page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/NotificationsScreen.kt` | It has the text of the state "not ready". |

## Work

### 1. The state

- Add `internal enum class PushProblem { SETUP, NO_ANSWER }`. `PushState` gets `problem: PushProblem? = null` in place
  of the constructor parameter `needsSetup`. `needsSetup` becomes a computed property: `problem != null`. The bell, the
  message, the row and the switches read `needsSetup` as now.
- The center keeps `problem` in place of its field `needsSetup`. `ACTION_REQUIRED` and `VAPID_REQUIRED` set `SETUP`.
  Each event that clears `needsSetup` now also clears `NO_ANSWER`.

### 2. The time limit

- The limit is 30 seconds, in one named constant with a comment that cites ADR 0172 R-PUSH-6 item 8.
- When `services.register(key)` gives true and `address` is null, the center starts one wait with `delay`, the same
  method as the wait of `WakeAt`. A new request stops the earlier wait and starts a new one.
- At the limit, the center goes through `enqueue`. When that wait is still the current one, `problem` becomes
  `NO_ANSWER` and the center calls `reconcile()`. A `SETUP` that is there stays.
- `awaitingEndpoint` stays true after the limit, because the center must read a late address and a late error.
- These events stop the wait: an accepted address, an error, `unregistered()`, `clearRequest()`, and no notified feed.
- A new `opened()` keeps the state until the answer, as for `SETUP`.
- An error before or after the limit: `ACTION_REQUIRED` and `VAPID_REQUIRED` give `SETUP`. `NETWORK` and
  `INTERNAL_ERROR` clear `NO_ANSWER`, keep `SETUP`, and publish the state.
- The embedded FCM distributor of the debug build gets no `NO_ANSWER`, because it is a part of Rainbrook (ADR 0172 open
  point 16). `PushServices` gets `fun isEmbedded(id: String): Boolean = false`. `UnifiedPushServices` compares the id
  with `context.packageName`.

### 3. The text

`NotificationsScreen` shows the text of `problem` above the two switches. Add the name after
`notifications_service_setup` in the two string files. The other texts of the state do not change.

| Name | English | French (draft) |
|---|---|---|
| `notifications_service_no_answer` | %1$s cannot deliver notifications now. Open %1$s one time. | %1$s ne peut pas livrer de notifications pour le moment. Ouvrez %1$s une fois. |

## Mechanical criteria

Write each test first, with the test clock. In `PushCenterTest`:

1. With no answer, `problem` is null at 29,999 ms and `NO_ANSWER` at 30,000 ms.
2. An address before the limit prevents the state. An address after the limit ends it.
3. Each of the four errors before the limit stops the wait, and no `NO_ANSWER` shows later.
4. After the limit, `ACTION_REQUIRED` and `VAPID_REQUIRED` give `SETUP`. `NETWORK` and `INTERNAL_ERROR` give null.
5. The selection of a different distributor clears the state and starts a new wait. The same distributor keeps the
   state and starts a new wait.
6. The end of the last bell stops the wait and clears the state.
7. A second open at 20 seconds starts a new wait, and the first wait does nothing.
8. `SETUP` stays when a later request gets no answer.
9. The embedded distributor gets no `NO_ANSWER`.
10. When `register` gives false, no wait starts.

In `LivePushUiTest`:

11. The page shows the new text for `NO_ANSWER` and the present text for `SETUP`, with the same row and active switches.

## Visual criteria

1. With the real ntfy installed and not opened, the page shows the new text after the limit. After a start of ntfy and a
   new open of Rainbrook, the text goes away (ADR 0172 visual check 9).

## Limits

- Do not commit. Do not change `AGENTS.md`, `docs/adr/` or this file. Do not write push data to a log.
- Do not run `scripts/check.sh` and use no emulator. The main session does these checks. Use this command, one Gradle
  build at a time:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*PushCenterTest*' --tests '*PushChangesTest*' --tests '*LivePushUiTest*' --tests '*LanguageTest*'`
- Put temporary files in `build/`, not in `/tmp`. Delete them at the end.
- Report the changed files and each point that you did in a different way.

## Session choices, open for the operator

- The limit of 30 seconds is the proposal of the orchestrator session. The connector 3.3.6 sends one broadcast. It has no
  wait and no repeat for the answer, so it gives no reason for a different value.
- `SETUP` stays when a later request gets no answer.
- The embedded distributor shows no text for this state.

## Result

The emulator check used the release `ntfy-1.26.0-fdroid-release.apk` of ntfy and a test node.

- Rainbrook kept ntfy as its push service after a new install of ntfy. ntfy stayed in the stopped state, and the text
  showed after the limit. After a start of ntfy and a new open of Rainbrook, ntfy gave its address and the text left.
- A tap on **Push service** opens a link screen of ntfy, and that ends the stopped state. ntfy then gives its address,
  and the text does not show.
