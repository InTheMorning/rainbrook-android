# Task wallet-008: The Auto-boost Payment And The Last Boost

Date: 2026-12-13. The owners are these Rainbrook ADR items:

- ADR 0047 §The signals items 4, 5 and 11, §The payment, §The routing fee item 5, §The limits, §The failure reason
  and §Settings (the sender texts).
- ADR 0023 §The boost record, §A lightning address part and §The LNURL invoice.
- ADR 0048 item 27.3, the group **Last boost**.

These items also bind this app. The files are in `~/build/xcode/rainbrook/docs/adr/`.

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 5,
part 1. Part 2 is the boost sheet and the manual boost (task writer choice 1).

Musicindex ADR 0117 R-CORE-1 puts each rule in musicindex-lib. This task writes no Kotlin copy of a rule.

Status: done. The lib revision is `537e64b`, which the orchestrator accepted on 2026-12-13. That revision gives the
spent sats of open point 1.

## Goal

1. A station auto-boost that gets the lib decision `Pay` pays its parts through the lib payer. The payer uses the
   HTTPS calls of the lightning address steps and the NWC payment session.
2. The app adds the paid block, the daily song record and the reserved sats before the payment, and records the
   spent sats after the payment.
3. The heart gives one pulse at the send. It shows a red mark after a failed result, until the next play or the
   next result.
4. The Boosts screen shows the group **Last boost** with the status text of the last result or skip.

This part does not write a history entry. The row **Boost history**, the history store and the retry are slice 6
(orchestrator choice of 2026-12-12 in the plan).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Boost payer and texts | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At lib `e390b1f`: `BoostPayer`, `BoostPayerEffect`, `BoostPayerInput`, `boostResultSummary`, `boostResultFailed`, `boostStatusText`, `boostNoWalletText`, `boostSkipText`, `spendingLimitRecording`, `AutoBoostHeartMark`, `BoostSender`, `BoostContext` and `boostAppName`. |
| NWC payment session | reuse | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | `NwcSession.pay(uri, payments)` gives `NwcSessionEffect.PaymentsFinished` with one outcome for each payment. |
| NWC socket driver | reuse | app/src/main/java/org/rainbrook/rainbrook/wallet/NwcSessionDriver.kt | `run(uri, session)` runs a lib session over the OkHttp socket. Slice 3 uses it for the wallet test. |
| Wallet secret | reuse | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletSecretStore.kt | `read()` gives `WalletRead` with the connection text, or no text. |
| HTTPS client | reuse | app/src/main/java/org/rainbrook/rainbrook/library/PrivateFeedHttp.kt | `mediaHttpClient(client, httpsOnly = true)` refuses a plain HTTP address and a redirect to one. The LNURL calls add a 15-second call time limit on a copy of the client from `newBuilder()`. |
| Auto-boost model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | `decide()` gets the lib decision now and logs it. Add the payment steps after the decision. |
| Spending limit store | extend | app/src/main/java/org/rainbrook/rainbrook/boost/SpendingLimitStore.kt | It reads `rainbrook.spentSats` and `rainbrook.spentDay` now. Add the write of a spend through `spendingLimitRecording`. |
| Daily song record file | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/DailySongRecordStore.kt | `write(record)` keeps the record after a restart. |
| Heart view | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt | `AutoBoostHeartView` draws the fill and the amount. Add the pulse and the red mark. |
| Boosts screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt | `BoostsScreen` has the rows of item 27.1 and 27.2. Add the group of item 27.3. |
| Fake socket | reuse | app/src/test/java/org/rainbrook/rainbrook/wallet/NwcSessionDriverTest.kt | The fake socket of this test gives the wallet answers to a lib session. |
| Local HTTP server for tests | reuse | app/src/test/java/org/rainbrook/rainbrook/library/PrivateFeedHttpTest.kt | The tests start a local server. The LNURL runner tests use the same method, with a client that a test lets use HTTP. |

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0047-boosts.md`: the sections in the first paragraph.
- `~/build/xcode/rainbrook/docs/adr/0023-boost-metadata-for-each-recipient.md` and
  `0048-the-tabs-settings-pages-player-and-boost-sheet.md` items 26 to 28.
- As the example only: `~/build/xcode/rainbrook/Rainbrook/BoostModel.swift` (`completeAutoBoost`, `payAutoBoost`,
  `pay`, `context` and `heartMark`), `Core/BoostPayer.swift` (`BoostPayerRunner`), `Core/SpendingLimit.swift`
  (`record`), `PlayerView.swift` near line 418 (the pulse and the mark) and `BoostsSettingsView.swift` near line 34.
- `~/build/musicindex-lib/ffi/src/boost.rs` and `ffi/src/nwc.rs` at lib `e390b1f`.
- [Task wallet-006](wallet-task-006.md): the model, the heart and the trigger of slice 4 part 3.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `scripts/build-musicindex-ffi.sh` and `AGENTS.md`: the lib revision `e390b1f`. Then run the script.
- New: `app/src/main/java/org/rainbrook/rainbrook/boost/BoostPayerRunner.kt`.
- `boost/AutoBoostModel.kt`, `boost/SpendingLimitStore.kt`, `player/PlaybackCenter.kt`, `ui/AutoBoostHeart.kt`,
  `ui/PlayerScreen.kt`, `ui/BoostSettingsScreens.kt` and `res/values/strings.xml`.
- Tests in `app/src/test/java/org/rainbrook/rainbrook/boost/` and `ui/`.
- `AGENTS.md`: the present state of the auto-boost.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.
- The trigger, the pairing and the decision inputs of slice 4 part 3. This task only adds the steps after `Pay`.
- The wallet screens of slice 3.

## What to build

1. **The payer runner.** `BoostPayerRunner` runs one lib `BoostPayer` until `Finished`, as the iPhone
   `BoostPayerRunner` does:
   - `Fetch(url)`: an HTTPS GET with a call time limit of 15 seconds (ADR 0047 §The payment). An answer gives
     `Fetched(status, body)`. A refused address, a time limit or an I/O error gives `FetchFailed`.
   - `Pay(payments)`: read the wallet text. With a text, run `NwcSession.pay(text, payments)` through the
     `NwcSessionRunner`. `PaymentsFinished` gives `WalletAnswered(outcomes)`. Each other end, and a text that the
     lib refuses, gives `WalletFailed`.
   - The constructor takes the fetch function and the `NwcSessionRunner`, so a test can give fakes.
   - The runner runs off the main thread. It gives the part results to the main thread.
2. **The auto-boost payment.** After `BoostDecision.Pay` in `AutoBoostModel.decide`, on the main thread, before the
   payment:
   - Add `payload.blockGuid` to the paid blocks.
   - Add the daily song identity of the payload to the song record, and write the file.
   - Add the amount to the reserved sats. The decision gets the limit from
     `spendingLimitRecording(limit, reservedSats, day)` in place of `0` (ADR 0047 §The limits, "together with the
     amounts of the boosts that are still paying").
   - Log "Boost started" with the amount and the part count.
3. **No wallet.** When `WalletSecretStore.read()` gives no text, the app sends nothing and gives no pulse. It sets
   the status to `boostNoWalletText()` and records a failed result in the heart mark.
4. **After the payment**, on the main thread:
   - Remove the amount from the reserved sats on each path.
   - The record of the spent sats waits for open point 1. Do not write it in this run.
   - Set the status to `boostStatusText(boostResultSummary(parts))`.
   - Call `heartMark.record(boostResultFailed(...), boostedPlayId, currentPlayId)`. The play id of a station
     candidate is the id of the running trigger candidate, as the iPhone `heartPlayID` gives.
   - Log the paid, unknown and total part counts, and the count of lightning address parts on each path. The log
     contains no message, address or wallet text (ADR 0047 §The failure reason, ADR 0023).
5. **The sender and the context.** `BoostSender` comes from the **Boost message**, **From** and **App name**
   settings of `BoostSettingsStore`. `BoostContext` has the action `Auto`, a new random UUID for each boost, and the
   name of the selected station.
6. **Skip text.** When the decision is `Skip` and **Auto-boost** is on, the status is `boostSkipText(reason)`, if
   that text is not null.
7. **The heart.**
   - At the send, after the wallet text is read, the heart gives one short pulse. With Reduce Motion on, there is
     no pulse (ADR 0047 §The signals items 4 and 8).
   - `AutoBoostHeartMark.playStarted(id)` runs when a new trigger candidate starts. While `isShown()` is true, the
     heart shows a red mark with the error color of the theme. The TalkBack value of the heart adds the status
     text, so color is not the only sign (item 11).
8. **The group Last boost.** `BoostsScreen` shows the group **Last boost** with the status text below the group
   **Each boost**, only when a status exists. The status lives in memory for the process, as on the iPhone.

## Acceptance criteria

Mechanical, each proved by a unit test:

1. `BoostPayerRunner` with a fake fetch and a fake session runner gives the `Finished` parts of the lib for these
   cases:
   - One keysend part paid.
   - One lightning address part paid on the invoice path.
   - A fetch failure, and a wallet failure.
   - No wallet text. Then the runner starts no session.
2. The fetch function of the runner gives `FetchFailed` for an `http://` address and for a server that does not
   answer in the time limit. The time limit in the test is short, and the test does not wait 15 seconds.
3. After a `Pay` decision and before the fake runner answers, the model holds these values: the block in the paid
   blocks, the song identity in the song record file, and the amount in the reserved sats.
4. After the payment, the reserved sats are 0. The spent sats wait for open point 1.
5. The model status is the `boostStatusText` of the result, or `boostNoWalletText()` with no wallet, or the
   `boostSkipText` of a skip with **Auto-boost** on.
6. The model exposes a pulse count that grows by 1 at each send, and does not grow with no wallet.
7. The model exposes the mark state of `AutoBoostHeartMark`: shown after a failed result, not shown after the next
   play starts.
8. A Robolectric test finds the group **Last boost** with the status text when a status exists, and no such group
   when no status exists.
9. `scripts/check.sh` passes.

Visual, a person judges these on the emulator or a phone:

1. The heart gives one short pulse at the send of an auto-boost.
2. After a failed auto-boost, the heart shows a red mark until the next song starts.
3. The Boosts screen shows **Last boost** with the result text after an auto-boost.

## Open Points

1. The spent sats. ADR 0047 §The limits adds the millisats of the paid parts and of the unknown parts. Then it
   rounds the total to the next full sat. The lib at `e390b1f` has no function that gives this number. The iPhone
   computes it in Swift (`BoostModel.swift`, `pay`). A Kotlin copy of the rounding is a copy of a rule (musicindex
   ADR 0117 R-CORE-1). Orchestrator choice, 2026-12-13: lib adds `boost_spent_sats(result)`. The record of the
   spent sats waits for that lib revision. The orchestrator gated lib `537e64b` with `boostSpentSats` on
   2026-12-13.
2. The output route, the Info control and the library state icon of ADR 0048 item 39 stay open from task wallet-007.

## Choices

1. Task writer choice: slice 5 has two parts. Part 1 is this task, the payment path of the auto-boost. Part 2 is the
   boost sheet, the manual boost and the routes look of musicindex ADR 0082. Part 2 uses the runner of part 1.
   Reason: the payment path is the base of both parts, and one diff of both is too large for one review. The
   orchestrator accepted this choice on 2026-12-13.

## Checks

- `scripts/check.sh` in a copy of the tree, with `MUSICINDEX_LIB=$HOME/build/musicindex-lib` and
  `MUSICINDEX_ASSETS=$HOME/build/musicindex-assets`.
- `python3 ~/.agents/skills/asd-ste100/scripts/ste_lint.py --no-heuristics FILE` for each changed document.
- The delegate does not commit. The main session reads the diff, runs the gate and commits.
- Put each file of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files at the end.

## Report

Give the changed files, the test names for each mechanical criterion, and the gate result. Say which visual criteria
are open.

## Result

Implemented on 2026-12-13, with musicindex-lib `e390b1f3e9e1858f8dd37ca3343f7f7c254e0151`.
The app runs the lib payer through HTTPS and NWC. It records blocks and song identities before payment.
The daily limit includes reserved sats during payment. The heart has the pulse, the error mark and the TalkBack result text.
The Boosts screen shows **Last boost** when the model has result text.

Spent-sats recording stays open, as specified in open point 1. This change adds no history entry or retry.
`SpendingLimitStore` needs no change until the lib supplies the spent-sats function.
`AutoBoostHeart` owns the player changes, so `PlayerScreen` needs no change.

### Mechanical checks

| Criterion | Function |
| --- | --- |
| 1: keysend | `BoostPayerRunnerTest.keysendPartIsPaid` |
| 1: invoice | `BoostPayerRunnerTest.lightningAddressUsesInvoicePath` |
| 1: fetch and wallet errors | `BoostPayerRunnerTest.fetchFailureAndWalletFailureGiveFailedParts` |
| 1: no wallet and refused wallet text | `BoostPayerRunnerTest.noWalletStartsNoSessionAndInvalidWalletGivesFailure` |
| 2 | `BoostPayerRunnerTest.httpAddressAndSlowServerGiveFetchFailed` |
| 3: block and song records | `AutoBoostModelTest.repeatedBlockIsRecordedBeforeAnotherDecision` |
| 3: records and reserved sats before the answer | `AutoBoostModelTest.paymentReservesBeforeAnswerAndReleasesAfterFailure` |
| 3: daily limit with reserved sats | `AutoBoostModelTest.reservedSatsPreventConcurrentBoostFromPassingLimit` |
| 4: reserved sats after each path | The preceding two tests, `noWalletSetsStatusAndMarkWithoutPulse` and `eachSendAddsOnePulseAndSuccessUsesLibStatus` |
| 5: result text | `AutoBoostModelTest.paymentReservesBeforeAnswerAndReleasesAfterFailure` and `eachSendAddsOnePulseAndSuccessUsesLibStatus` |
| 5: no wallet text | `AutoBoostModelTest.noWalletSetsStatusAndMarkWithoutPulse` |
| 5: skip text | `AutoBoostModelTest.shortPlaySkipsAndSessionEndDropsCandidate` |
| 6 | `AutoBoostModelTest.eachSendAddsOnePulseAndSuccessUsesLibStatus` and `noWalletSetsStatusAndMarkWithoutPulse` |
| 7 | `AutoBoostModelTest.paymentReservesBeforeAnswerAndReleasesAfterFailure` and `noWalletSetsStatusAndMarkWithoutPulse` |
| 8 | `LastBoostSettingsTest.lastBoostGroupShowsOnlyWithStatus` |
| 9 | `scripts/check.sh` |
| TalkBack result text | `AutoBoostHeartSemanticsTest.failedHeartAddsStatusToTalkBackValue` |

`scripts/check.sh` passed in the tree copy, with exit 0. The 359 tests had zero failures, errors or skips.
The command used these environment values:

- `MUSICINDEX_LIB=/home/citizen/build/musicindex-lib`
- `MUSICINDEX_ASSETS=/home/citizen/build/musicindex-assets`
- `GRADLE_OPTS=-Dorg.gradle.project.kotlin.compiler.execution.strategy=in-process`

Compilation ran in Gradle because Kotlin scanned the shared temporary directory for a compiler daemon.
The STE file checks report findings in unchanged text. The added prose has no reported error.
No commit was made. The `.git` folder was not changed.

The artifacts are these files:

- APK: `build/wallet-task-008-debug.apk`
- Gate log: `build/wallet008-gate-final.log`
- Unit-test results: `build/wallet008-test-results/`

### Visual checks

Visual criteria 1, 2 and 3 remain open. A person must examine the pulse, the error mark and **Last boost**.

### Changed files

- `AGENTS.md`
- `scripts/build-musicindex-ffi.sh`
- `app/src/main/java/org/rainbrook/rainbrook/boost/BoostPayerRunner.kt`
- `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/boost/BoostPayerRunnerTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/AutoBoostHeartSemanticsTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/LastBoostSettingsTest.kt`
- `docs/tasks/wallet-task-008.md` (Result only)

### Main session review

The main session removed two log lines from the path with no wallet. With no wallet, the log gives only "Boost not
paid: no wallet", as the iPhone log does. The main session ran the gate again after this change.

### The spent sats

The main session wrote this change after lib `537e64b`. The pin moved from `e390b1f` to `537e64b`.

- `SpendingLimitStorage.record(sats, day)` stores the result of `spendingLimitRecording` in `rainbrook.spentSats` and
  `rainbrook.spentDay`.
- After each payment, `AutoBoostModel` gives `boostSpentSats(boostResultSummary(parts))` to the store, when the value
  is more than 0.
- `BoostSettingsStoreTest.recordAddsSpentSatsAndANewDayStartsAgain` proves the store write. The test
  `AutoBoostModelTest.eachSendAddsOnePulseAndSuccessUsesLibStatus` proves the spent sats of two paid boosts.
  `paymentReservesBeforeAnswerAndReleasesAfterFailure` proves that failed parts record 0 sats.

### The skip text

Commit `d012fb1` sets the skip text for the amounts "never" and "not permitted" while auto-boost is on, as the iPhone
code does (`BoostModel.swift:258-264`). The test `outOfScopeAmountSetsSkipTextOnlyWhenEnabled` proves it.

Correction to the reason in that commit: walk 1 read only logcat. The boost model writes its log lines to the
playback log of the app (`PlaybackCenter.log`), not to logcat. Thus walk 1 does not prove that the app made no
decision. Walk 1 deleted its data disk, so its playback log is lost. The correction stays, because the iPhone code
and the test give its reason.

### The emulator walk

The main session did walk 2 on 2026-12-13, from 21:46 to 22:10 EST. It used the APK of `d012fb1` at lib `537e64b`,
the test wallet and **HeyCitizen Test Radio**. Auto-boost was on with 100 sats and a minimum play time of 60 s.

- The playback log of the app has two auto-boosts. The first is at 03:02:18 UTC, with 100 sats and 5 parts, at the
  change from "Hand In Box" to the next relay song. The second is at 03:05:52 UTC, with 100 sats and 4 parts. Each
  one gives "0 paid, 0 unknown", because the test wallet has no real relay.
- The ICY text stayed "Homegrown Hits - Episode 159" during the full walk. The relay track changes gave the boost
  moments.

The main session saw these results. A person did not check them yet.

1. Visual criterion 1: the frames of the screen recording at the first boost show a full heart, then an empty heart,
   then one larger frame. That frame is the pulse.
2. Visual criterion 2: from the pulse frame, the heart shows the red mark. The mark stays while the next song fills
   the heart.
3. Visual criterion 3: the Boosts screen shows the group **Last boost** with "The boost failed. No payment was sent."

The screenshots, the frame tile, the recording and the playback log are in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet8-shots/`.
