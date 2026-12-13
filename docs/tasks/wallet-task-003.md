# Task wallet-003: Test The Wallet Connection

Date: 2026-12-12. Owner: Rainbrook ADR 0007 §Test connection and Rainbrook ADR 0048 items 19 and 24. The items
also bind this app. The files are in `~/build/xcode/rainbrook/docs/adr/`. The slice list is in
[the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 3.

Musicindex ADR 0123 R-NWC-2 items 5 and 6 and R-NWC-3 own the NWC session. Musicindex ADR 0121 owns the relay input
and output.

Status: the task can start. Lib part L2 is in lib `720343d`, which the orchestrator accepted on 2026-12-12.

## Goal

1. With a wallet, the Wallet screen shows **Test Connection** below the summary.
2. A tap runs the connection test of lib through an OkHttp WebSocket. While the test runs, the button shows a
   progress indicator and does not accept a tap.
3. After a success, the screen shows the connected text of lib. If the wallet has no `pay_keysend` method, the
   screen also shows the keysend warning of lib.
4. After a failure, the screen shows the failure text of lib. A warning from an earlier test stays, as on the
   iPhone.
5. The result is not stored. A restart, a new connection and **Disconnect** remove the text and the warning.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| NWC session rules | reuse | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | `NwcSession.test(uri)` and `step(input)` at lib `720343d`. The crate owns the messages, the order, the 10-second limit and each result. |
| NWC request event | reuse | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | `nwcRequestEvent(uri, info, request, createdAt)` signs and encrypts the request for each `MakeRequest` effect (lib task nwc-003, choice A). |
| Wallet texts | reuse | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | `nwcConnectedText`, `nwcKeysendWarning` and `nwcTestFailureText`. |
| Session driver | new | app/src/main/java/org/rainbrook/rainbrook/wallet/NwcSessionDriver.kt | Searched `app/src/main` and `app/src/test` at `b491e35`: no WebSocket code and no fake socket. The driver runs any `NwcSession`, so slice 5 uses it for the pay session. |
| HTTP client | reuse | app/src/main/java/org/rainbrook/rainbrook/library/PrivateFeedHttp.kt | OkHttp is in the app. The driver takes an `OkHttpClient` from its caller. Do not add a second HTTP library. |
| Wallet model and screen | extend | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt | Add the test state and the test step. The screen is `WalletScreen` in `ui/SettingsScreens.kt`. |
| Lib case reader | extend | app/src/test/java/org/rainbrook/rainbrook/NwcUriCaseTest.kt | It reads `vendor/musicindex-ffi/cases/nwc-cases.json`. The driver tests read the section `sessions` of the same file. |

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0007-nwc-wallet-configuration.md` §Test connection.
- `~/build/xcode/rainbrook/Rainbrook/WalletSettingsView.swift` and `WalletSettingsModel.swift`, as the example only.
- `~/build/musicindex-lib/docs/tasks/nwc-task-003.md` §Effects, §Session kinds and time limits, §States and
  transitions and §Failures, at lib `720343d`.
- `~/build/musicindex-lib/ffi/tests/kotlin/nwc/NwcCases.kt` at lib `720343d`: how a runner reads a session case.
- `docs/adr/0011-the-wallet-connection-is-encrypted-with-a-keystore-key.md`.
- The files of tasks wallet-001 and wallet-002.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `scripts/build-musicindex-ffi.sh`: `lib_revision` becomes `720343d4e398d0dd222662dacd2947fc239bfc0b`. Then run
  the script. It writes `vendor/musicindex-ffi/`, which Git excludes.
- New: `app/src/main/java/org/rainbrook/rainbrook/wallet/NwcSessionDriver.kt`.
- `wallet/WalletModel.kt`, `ui/SettingsScreens.kt`, `ui/AppFrame.kt` and `res/values/strings.xml`.
- New tests in `app/src/test/java/org/rainbrook/rainbrook/wallet/`, and `WalletModelTest.kt`.
- `AGENTS.md`: the present state of the Wallet screen and the lib revision.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.

## What to build

1. **The driver.** `NwcSessionDriver` runs one `NwcSession` to its end and returns the last effect,
   `TestFinished` or `PaymentsFinished`.
   - It gives `Start` with the clock value, then executes each effect in the order of the list:
     - `Open { relay }`: open an OkHttp WebSocket to `relay`. `onOpen` gives `Opened`. `onMessage` gives
       `Received`. `onFailure` gives `ConnectionFailed`. A close from the relay before the end also gives
       `ConnectionFailed`.
     - `Send { text }`: send the text on the socket.
     - `MakeRequest { number, request, info }`: call `nwcRequestEvent(uri, info, request, createdAt)` with the clock
       value in seconds. Give `RequestMade` with `Success { event }` or `Failure { error }`.
     - `WakeAt { atMs }`: start a timer. At `atMs`, give `Wake`. A later `WakeAt` replaces the timer.
     - `Close`: close the socket.
   - It gives each input to `step` on one coroutine, in the order of the socket callbacks. OkHttp calls back on its
     own threads, so put each callback in a channel.
   - When the caller cancels the coroutine, the driver closes the socket.
   - The driver has no Nostr text, no limit and no result rule (musicindex ADR 0117 R-CORE-1). It gives each relay
     text to `step` without a change.
   - For the tests, the driver takes the socket, the clock, the timer and the request step as parameters. The app
     uses OkHttp, the system clock, a coroutine delay and `nwcRequestEvent`.
2. **The model.** `WalletState` gets `testing`, `testText` and `keysendWarning`. `WalletModel.test()` does these
   steps:
   - It does nothing while a test runs or with no wallet.
   - It runs `NwcSession.test(uri)` through the driver.
   - `TestFinished` with `Success` sets `testText` to `nwcConnectedText(alias, methods.size)` and
     `keysendWarning` to `nwcKeysendWarning(methods)`.
   - `TestFinished` with `Failure` sets `testText` to `nwcTestFailureText(failure)`. `keysendWarning` does not
     change.
   - `load`, `connect`, `connectScanned` and `disconnect` set the two texts to null. `disconnect` also cancels a
     test that runs.
3. **The screen.** In the connected state, **Test Connection** shows below the summary and above **Disconnect**.
   While `testing` is true, it shows a progress indicator and is disabled. `testText` and `keysendWarning` show
   below the button when they are not null.
4. **The client.** `AppFrame` gives the model one `OkHttpClient` for the driver. Use `mediaHttpClient()` of
   `PrivateFeedHttp.kt` or a `newBuilder()` of the client that it makes. Do not set a time limit on the client for
   the WebSocket. The session owns the 10-second limit.

## Acceptance criteria

### Mechanical

Each criterion has a test in `app/src/test/`. `scripts/check.sh` runs each test.

1. A driver test replays the session cases `test success`, `test time limit`, `test connection failure opening`
   and `test request error` of `vendor/musicindex-ffi/cases/nwc-cases.json`. A fake socket gives the relay texts of
   the case. A fake clock and timer give the times of the case. A fake request step gives the event of the case.
   The driver gives the inputs of the case in order, sends the texts of the case in order, and returns the
   `TestFinished` result of the case.
2. A driver test cancels the coroutine before the end. The fake socket is then closed.
3. A driver test closes the fake socket from the relay side before the end. The driver gives `ConnectionFailed`.
4. `WalletModelTest`, with a fake driver:
   - a success sets `testText` and `keysendWarning` to the lib texts for the alias and the methods;
   - a failure sets `testText` to the lib failure text and keeps an earlier `keysendWarning`;
   - `test()` during a test starts no second session;
   - `disconnect`, `connect` and `load` set the two texts to null.
5. The binding is at lib `720343d`: `NwcSession` resolves in the unit tests.
6. `scripts/check.sh` passes.

### Visual

A person must examine these items on the emulator or a phone. Report each item as open until that examination is
complete.

1. With a wallet, **Test Connection** shows below the summary. During a test, the button shows a progress
   indicator.
2. A connection with a relay that does not answer shows the failure text of lib after 10 seconds or less.
3. A real Alby Hub connection shows the connected text with the alias and the method count. This is a check for a
   person on a phone.
4. A wallet with no `pay_keysend` method shows the keysend warning. This is a check for a person on a phone with a
   wallet that has no `pay_keysend`.

## Open Points

None.

## Report

Write §Result: the changed files, the result of each mechanical criterion, and the test count before and after. Do
not commit. Leave each change in the working tree. The main session reads the diff and makes the commit.

## Result

The app has the connection test. No commit was made. All changes stay in the working tree.
No emulator was started. No file in musicindex-lib was changed.

### Changed files

- `scripts/build-musicindex-ffi.sh`: the binding revision is `720343d4e398d0dd222662dacd2947fc239bfc0b`.
- `app/src/main/java/org/rainbrook/rainbrook/wallet/NwcSessionDriver.kt`: the socket, clock, timer, and `nwcRequestEvent` calls run the session effects.
- `app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt`: the model runs the test and shows the binding texts.
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`: the Wallet screen has the button, indicator, and result texts.
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`: the model gets the driver with one OkHttp client.
- `app/src/main/res/values/strings.xml`: the button has the text **Test Connection**.
- `app/src/test/java/org/rainbrook/rainbrook/wallet/NwcSessionDriverTest.kt`: the tests use the session cases and a fake socket.
- `app/src/test/java/org/rainbrook/rainbrook/wallet/WalletModelTest.kt`: the tests use a fake driver.
- `AGENTS.md`: the Wallet description names the test and the binding revision.
- `docs/tasks/wallet-task-003.md`: this Result section records the work.

The binding script passed. It wrote the generated files in `vendor/musicindex-ffi/`, which Git excludes.
The generated files and logs are in `build/`.

### Mechanical criteria

| Criterion | Result | Tests |
| --- | --- | --- |
| 1 | Pass | `NwcSessionDriverTest` runs `test success`, `test time limit`, `test connection failure opening`, and `test request error`. It compares the inputs, sent texts, and last result with the cases. |
| 2 | Pass | `cancellationClosesTheSocket` cancels the coroutine and checks that the fake socket closes. |
| 3 | Pass | `relayCloseGivesConnectionFailed` gives the relay closure callback and checks `ConnectionFailed` and the binding result. |
| 4 | Pass | `WalletModelTest` checks the binding texts, the retained warning, one test at a time, cancellation, and text removal. It also checks `connectScanned`. |
| 5 | Pass | The tests load `NwcSession` from binding revision `720343d`. |
| 6 | Pass | The required gate passed. The log is `build/gate/wallet3-codex.log`. Gradle stopped after each run. |

The test count increased from 297 to 307. All 307 tests passed, with no failures, errors, or skipped tests.
The first gate run reported `Unresolved reference 'runCurrent'` and a lint analysis error.
The calls use the imported extension function. The gate passed after this change.

The gate command was:

```sh
MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh > build/gate/wallet3-codex.log 2>&1
```

The shared STE checker passed for this Result section and the changed paragraph in `AGENTS.md`.

### Visual criteria

1. Partly examined. The main session examined the emulator on 2026-12-12. **Test Connection** shows below the
   summary and above **Disconnect**. Shot `t3-light-connected`. The indicator stays open: the relay of the test
   wallet (`relay.example.com`) does not exist, so each test fails at once. A person must see the indicator on a phone.
2. Partly examined. A relay that the emulator cannot reach shows "Rainbrook cannot connect to the relay." at once.
   Shots `t7-light-result` and `t9-light-result`. The 10-second limit with a relay that does not answer stays open
   for a phone. The driver test `test time limit` covers the limit.
3. Open: a person must examine an Alby Hub connection on a phone.
4. Open: a person must examine the warning with a wallet that has no `pay_keysend` method.

The shots are in `~/build/musicindex-research/check-apks/rainbrook-android-wallet3-shots/`.

Main session correction: the label of **Test Connection** had a start padding of 8 dp also with no indicator. The
label then started to the right of **Disconnect**. The padding now applies only during a test. Shot
`t9-light-result`. The main session ran the gate again after this change: 307 tests, with no failures and no errors.

Orchestrator choice, 2026-12-12: correct the loss of the test text in this slice, as a defect correction. A change
of the theme or a rotation made the activity again. `AppFrame` then made a new `WalletModel`, and the test text, the
warning and a running test went away. `WalletModel` is now a `ViewModel`. `AppFrame` gets it through `walletModel`
in `ui/SettingsScreens.kt`, with `viewModel(factory = viewModelFactory { ... })`, as the other screen models of the
app. `load` runs one time in the factory. `WalletModelRecreateTest` makes the activity again during a test and
after it, and checks that the model, the text and the warning stay.
The main session ran the gate after this change: 308 tests, with no failures and no errors. On the emulator, the
failure text stays after a change to the dark theme, after a rotation and after the return to the light theme. Shots
`u4-light-result`, `u4-dark-result`, `u4-dark-rotated` and `u4-light-after`.

No architecture selection was necessary.
