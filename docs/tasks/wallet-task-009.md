# Task wallet-009: The Boost Sheet And The Manual Boost Of A Station

Date: 2026-12-13. The owners are these Rainbrook ADR items:

- ADR 0047 §Manual boost, §The routing fee, §The limits (the sats of a manual boost count, and the daily limit does
  not stop it) and §The signals item 6 (no wallet: the button is not active).
- ADR 0048 item 2 (the **Boost** button of the mini player) and items 52, 53, 54, 55 and 56 (the boost sheet).
- ADR 0023 §The boost record (the action `boost`).

These musicindex rules also bind this app: ADR 0082 R-ROUTES-1 to R-ROUTES-5 (the route display) and ADR 0076
R-ADDRESS-1 (the short address). The Rainbrook files are in `~/build/xcode/rainbrook/docs/adr/`. The musicindex
files are in `~/build/musicindex/docs/adr/`.

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 5,
part 2. Part 1 is [task wallet-008](wallet-task-008.md).

Musicindex ADR 0117 R-CORE-1 puts each rule in musicindex-lib. This task writes no Kotlin copy of a rule. Each
text, each number text, each amount check and each route value comes from the binding.

Status: done. The points with the word "Open" below stay open. The lib revision of this task is `91002a4`, which the
orchestrator accepted on 2026-12-13.

## Goal

1. The app pins musicindex-lib `91002a4fe49644d964c90310cbadbea2c626baaf`.
2. The heart of the player and a new **Boost** button of the mini player open the boost sheet. Each one is active
   only with a wallet and a manual target. The manual target is the station track that the listener hears, from
   `BoostPairing.manualPayload`.
3. The boost sheet has **Cancel**, the title **Boost**, the title and the artist of the target, the send group,
   **Auto-boost** and **Payments**. The sheet keeps the target of the moment that it opened.
4. **Send** pays the payload through the payer runner of part 1, with the action `boost`. The sheet stays open and
   shows the result text in place of the send group. **Cancel** becomes **Close**.
5. A manual boost reserves its sats during the payment and records the spent sats after it. The daily limit does
   not stop it.

These items are not in this part:

- The on-demand target and the auto-boost line of an on-demand play. They need the value read of slice 4 part 4.
  For a station, the iPhone sheet gives no auto-boost line (`BoostModel.swift:383`), and this sheet also gives
  none.
- The section **Boost history**, the history entry of a manual boost, the part of item 54 that opens the history,
  and the retry. They are slice 6 (task writer choice 2).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Manual boost rules and texts | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At lib `91002a4`: `boostDecideManual`, `ManualBoostTarget`, `BoostPairing.manualPayload`, `boostManualPreview`, `boostRoutes`, `boostPaymentsFooter`, `boostRoutingFeeEstimate`, `boostSendButton`, `boostParseAmount`, `boostCutMessage`, `boostAmountRangeText`, `boostOverrideTitle`, `boostOverrideValue`, `boostAutoBoostSettingsValue`, `boostAutoBoostFooter`, `boostSkipText`, `boostNoWalletText`, `boostStatusText` and `boostSpentSats`. |
| Payer runner | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/BoostPayerRunner.kt | Part 1 runs `BoostPayer` over HTTPS and NWC. The manual boost uses the same `pay` function of `AutoBoostModel`. |
| Boost model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | It owns the pairing, the reserved sats, the limit record and the status. Add the manual target, the preview and the manual send. |
| Limit store | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/SpendingLimitStore.kt | `record(sats)` from part 1. |
| Settings store | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsStore.kt | The amount, the sender name and the app name. |
| Override sheet | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostOverrideSheet.kt | `BoostSettingsModel.openOverride(target, name)` opens it. The **Auto-boost** section uses it. |
| Bottom sheet | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt | The pattern of `ModalBottomSheet`. The override sheet uses the same pattern. |
| Heart | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt | Make the heart a button with the name "Boost", and an enabled state. |
| Mini player | extend | app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt | Add the **Boost** button of ADR 0048 item 2. |
| Boost sheet | new | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt | Searched `ui/` and `boost/` of this repository and `~/build/musicindex-lib`. No sheet with an amount, a message and a send result exists. The lib gives the rules and the texts only. |
| Route display | new | app/src/main/java/org/rainbrook/rainbrook/ui/BoostRoutes.kt | Searched `ui/` of this repository and `~/build/musicindex-lib`. No Compose view draws a `BoostRoutes` value. The lib gives the rows, the segments and their texts. |

## Steps

1. In `scripts/build-musicindex-ffi.sh`, set `lib_revision` to `91002a4fe49644d964c90310cbadbea2c626baaf`. Rebuild
   the binding. Change the pin text of `AGENTS.md`.
2. In `AutoBoostModel`:
   - Add `manualTarget: StateFlow<ManualBoostTarget?>`. `refresh()` sets it to `ManualBoostTarget.Station(track)`
     when `pairing.manualPayload(currentTrack, currentValueEnded)` gives a payload, else to null. The iPhone code
     is `Rainbrook/Core/TrackActions.swift:58-67`.
   - Add `manualPreview(target, amountSats)`. It calls `boostDecideManual`, and with `Pay` it calls
     `boostManualPreview` with the destinations of the payload. Else it gives `boostManualPreview(0, emptyList())`.
     The iPhone code is `BoostModel.swift:505-511`.
   - Add `suspend fun sendManualBoost(target, amountSats, message): String`. The iPhone code is
     `BoostModel.swift:525-555`, without the history entry. With `Skip`, give `boostSkipText(reason)` or the text
     of the iPhone code, and pay nothing. With `Pay`, add the amount to `reservedSats`, make the sender from the
     settings with the sheet message, and pay with `BoostContext` of the action `BoostAction.Boost`. With no wallet,
     set and give `boostNoWalletText()`. Else set and give `boostStatusText(counts)`, and record
     `boostSpentSats(result)` when it is more than 0. In a `finally` block, subtract the amount from
     `reservedSats`. Log one line at the start and one line at the end, as part 1 does.
   - Do not use the trigger, the overrides or the paid block set (ADR 0047 §Manual boost).
3. Add `ui/BoostSheet.kt` with a state holder that a unit test can reach:
   - The state keeps the target of the moment that the sheet opens. It also keeps the amount text (from **Boost
     amount**), the message (empty), the sending flag and the result text.
   - The amount is `boostParseAmount(text)`. When it is null, the group shows `boostAmountRangeText()` in the
     `danger` color, and **Send** is not active.
   - Each message edit goes through `boostCutMessage`.
   - The group shows `boostRoutingFeeEstimate(preview)` and the button text `boostSendButton(amount ?: 0)`.
   - **Send** runs one send only. After the result, the result text replaces the group, and **Cancel** becomes
     **Close**.
4. The **Auto-boost** section of the sheet (ADR 0048 item 56, without the auto-boost line):
   - One row for each override target of the target: the release of the payload (`BoostOverrideTarget.Release`) and
     the station (`BoostOverrideTarget.Station`). The row text is `boostOverrideTitle(target)` and its value is
     `boostOverrideValue(choice)`. A tap opens the existing override sheet for that target.
   - **Auto-boost settings** with `boostAutoBoostSettingsValue(enabled, amount)`. A tap closes the sheet and opens
     Settings at the Auto-boost screen, as the Boosts row of `AppFrame.kt:226` does.
   - The footer `boostAutoBoostFooter()`.
5. Add `ui/BoostRoutes.kt` for **Payments** (ADR 0048 item 55). It shows nothing when the preview has no shares.
   - The bar: one segment for each `segments` item, in the width of `fraction`. A segment with `fee` has stripes.
     The bar has the accessibility name `accessibilityName`.
   - The line `namesLine`.
   - Each group of `groups` with its `title`, its rows in the order of the lib, or `emptyText`.
   - A row shows `name`, the tag **fee** when `fee` is true, `shortAddress`, a bar of `fraction`,
     `percentageText` and `satsText`. A tap opens the row in place: `fullAddress` with **Copy** (the system
     clipboard), and `typeText` and `sharesText`, or `feeText` for a fee row.
   - The footer `boostPaymentsFooter(target, amount)`.
   - Use the tokens of `tokens/tokens.json` for the colors (musicindex ADR 0082 R-ROUTES-7). Do not add a color.
6. Make the player heart a button that opens the sheet, and add the **Boost** button to the mini player. Each button
   is active only when a wallet is connected and `manualTarget` is not null. Each one has the accessibility name
   "Boost". The player heart keeps its state description of part 1.
7. Add the new texts to `strings.xml`: **Boost**, **Cancel**, **Close**, **Amount**, **Message**, **Payments**,
   **Auto-boost settings**, **fee** and **Copy**. Reuse each string that exists.

## Acceptance criteria

### Mechanical

1. `scripts/build-musicindex-ffi.sh` names `91002a4fe49644d964c90310cbadbea2c626baaf`.
2. `AutoBoostModelTest`: `manualTarget` is null with no heard payload. It is the station target after a payable
   payload is heard for the selected track. It is null after the value ended.
3. `AutoBoostModelTest`: `manualPreview` gives the shares of the lib preview for a heard payload, and no shares with
   no target.
4. `AutoBoostModelTest`: `sendManualBoost` with a `Pay` decision pays once with the action `boost`. `reservedSats`
   is the amount during the payment and 0 after it. The limit store gets `boostSpentSats(result)`, also when the
   spent sats are more than the daily limit. The status is the status text of the result.
5. `AutoBoostModelTest`: `sendManualBoost` with no target gives the skip text and pays nothing. With no wallet text,
   it gives `boostNoWalletText()` and records nothing.
6. `BoostSheetStateTest`: the amount starts at **Boost amount**. A text that `boostParseAmount` rejects gives the
   range text and no send. A long message is cut by `boostCutMessage`. A second send during a send does nothing.
   After the result, the state has the result text and the close label.
7. `BoostSheetStateTest`: the target of the state does not change when the model target changes after the sheet
   opens.
8. A Compose semantics test: for a test preview, the **Payments** section shows the names line of `boostRoutes`.
   It also shows the group titles and the row names in the order of the lib. A tap on a row shows its full address and **Copy**.
9. A Compose semantics test: the player heart and the mini player **Boost** button are not enabled with no manual
   target or with no wallet, and are enabled with both.
10. The review finds no Kotlin arithmetic on sats, msat, percentages or fractions other than the width of a bar
    segment from `fraction`.
11. `scripts/check.sh` passes.

### Visual

1. On the emulator, the heart opens the boost sheet while a station song with a value block plays. The sheet shows
   the title, the artist, the send group, **Auto-boost** and **Payments** in this sequence.
2. **Payments** shows the bar with a striped fee segment, the names line, **Recipients** and **Fees**. A tap on a
   row opens it with the full address and **Copy**.
3. With the test wallet, **Send** shows a result text in the sheet, and **Cancel** becomes **Close**. The group
   **Last boost** of the Boosts screen shows the same text.

## Checks

```bash
cd build/gate-tree && MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets \
  env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
./gradlew --stop
```

## Rules For The Delegate

- Write each comment and each document in Simplified Technical English. The skill is
  `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree and report it. The main session reviews the diff, runs the
  gate and commits.
- Write no Kotlin copy of a lib rule (musicindex ADR 0117 R-CORE-1). Do not round or format a number in Kotlin.
- Do not change files in `~/build/musicindex-lib`.
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files. Run `./gradlew --stop`
  after each build. Run one build at a time.
- Stop and report when a step needs a design choice that this file does not give.

## Open Points

1. The item 39 points of task wallet-007 stay open.

## Choices

1. Task writer choice: the on-demand target goes to slice 4 part 4, because it needs the value read of L10. The
   sheet of this part has the station target only.
2. Task writer choice: the retry stays in slice 6. The orchestrator message of 2026-12-13 names the retry for slice
   5 part 2. The iPhone retry sends the parts of one history entry again (`BoostModel.swift:640-715`), and the
   history is slice 6 (orchestrator choice of 2026-12-12 in the plan). `boostRetrySpentSats` goes to slice 6 with
   it.

## Result

Steps 1 to 7 are implemented. The binding uses musicindex-lib `91002a4fe49644d964c90310cbadbea2c626baaf`.
The sheet keeps its target and field text through a configuration change.
Manual payments use the payer runner with the action `boost`.
The daily limit does not stop manual payments. The limit store records the spent sats from the binding.

The new tests cover the manual target, preview, payment action, reservation, limit record, missing wallet and cancellation.
They also cover amount checks, message length, duplicate sends, the fixed target, row sequence, row expansion and button states.
A Robolectric test checks the text that **Copy** puts on the system clipboard.

The gate passed in `build/gate-tree`: 370 tests, with 9 new tests and no failures, errors or skips.
The main session then removed the test of the pin value, because each pin change breaks it. 369 tests remain.
The build and Android lint passed. The gate log is `build/wallet-009-verified.log`.
Gradle stopped after each build.

The arithmetic inspection found only sats reservations and bar geometry in the new production code.
The binding gives the payment amounts, fractions, percentages and number texts.
The emulator checks remain open. No adb command ran. The emulator did not stop.

No commit was made. The `.git` folder was not changed.

Changed files:

- `AGENTS.md`
- `scripts/build-musicindex-ffi.sh`
- `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/BoostRoutes.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerScreen.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/BoostSheetStateTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/ManualBoostSemanticsTest.kt`
- `docs/tasks/wallet-task-009.md`

## Review

An independent review (gpt-6-astra, high) gave four findings. The main session corrected three:

1. The sheet sent the payment in `viewModelScope`. When the activity closed during a payment, the reservation went
   away but no spent sats were recorded. The send now runs in the scope of `AutoBoostModel`.
2. The override rows gave the song title as the name of each override. The release row now uses the album, and the
   station row uses the station name. The test `manualOverrideRowsNameTheAlbumAndTheStation` checks the names.
3. The heart merged the text of its amount with its state description. The heart again uses
   `clearAndSetSemantics`, with the button role and the tap action in it.

Open: a sheet can stay open while eight other payloads arrive. Its target then has no payload in the pairing cache,
and **Send** gives the skip text. The iPhone code has the same behavior (`BoostModel.swift:505-555`). This is
not corrected here.

The gate passed after the corrections: 370 tests, with no failures, errors or skips.

## The emulator walk

The walk used the APK of the reviewed tree, the test wallet text and HeyCitizen Test Radio. The main session saw
these results on 2026-12-14. A person did not check them yet. The shots are in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet9-shots/`.

1. Visual criterion 1 is shown. With the wallet connected and a relay song, the mini player shows an active **Boost**
   button (`v3-playing.png`). The button and the player heart open the sheet (`v4-sheet.png`, `v8-heart-sheet.png`).
   The sheet shows the song, **Amount**, **Message**, the routing fee estimate and **Send 100 sats**. It also shows
   the Auto-boost section with two override rows, **Auto-boost settings** and **Payments** (`v4-sheet2.png`,
   `v4-sheet3.png`).
2. Visual criterion 2 is shown in part. A row expands to the full address, **Copy**, the type and the shares
   (`v5-expanded.png`). This station has no fee row, so the walk did not show the fee stripes. The summary bar above
   the names shows its three parts as one bar with no gap.
3. Visual criterion 3 is shown. **Send** gives "The boost failed. No payment was sent." and **Close**
   (`v6-sent.png`). Boosts then shows the same text under **Last boost** (`v8-boosts.png`). The test wallet has no
   real relay, so no payment was possible.

Open: the fee stripes need a station with a fee split. The gap between the parts of the summary bar is a question
for the comparison with the iPhone sheet.

## Corrections after the walk

The orchestrator sent two corrections on 2026-12-14.

1. Defect: the summary bar. musicindex ADR 0082 R-ROUTES-1 items 5 and 6 and R-ROUTES-4 item 3 own the bar.
   `RouteSummaryBar` in `BoostRoutes.kt` now draws one segment for each recipient. The bar is 8 dp high, with a
   gap of 2 dp and a capsule clip on the full bar.

   The pure function `routeSegmentWidths` gives each small segment
   the minimum width of 3 dp first, and shares the remaining width by fraction. `RouteSegmentWidthsTest` checks a
   minimum segment, a narrow bar, an empty list and the sum of the widths. The meters of the rows did not change.
2. Operator choice (orchestrator): the sheet target keeps the payload that it had when the sheet opened.
   `AutoBoostModel.pinnedManualTarget` makes an on-demand target with the payload of the pairing cache at that
   time. **Send** and the fee estimate use that target. The footer of **Payments** still uses the station target.

   `openSheetKeepsItsPayloadWhenNinePayloadsArrive` sends nine payloads while the sheet is open, and checks that
   **Send** pays one time. The orchestrator sends the same change to the iPhone code. The lib does not change.

The share track color is the share color at an opacity of 20 %. Thus, a stripe of that color on the share color
cannot be seen. For this reason, the first draw showed no stripes. A fee segment now fills with the share
track color and draws share stripes on it. Each stripe is 2 dp wide at a right angle to the stripe. The stripes
on musicindex.org have the same width.

The iPhone `BoostShareFill` draws the share track stripes on top of the share color. Thus, the iPhone fee segment
shows no stripes. This is an inference from the code, not from a shot.

The shot `routes-bar.png` in the same shot folder shows two splits from a Robolectric render. The first split is
Artist 80, Band 19 and Producer fee 1. The second split is Artist 60, Band 30 and Producer fee 10. The two panels
at the bottom are enlarged. The small fee segment is 3 dp wide. The test that made the shot is not committed.

The gate passed: 374 tests, with no failures, errors or skips.
