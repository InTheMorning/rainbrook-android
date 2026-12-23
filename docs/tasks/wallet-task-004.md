# Task wallet-004: The Boosts And Auto-boost Settings

Date: 2026-12-12. Owner: Rainbrook ADR 0048 items 12, 14 to 18 and 26 to 29, Rainbrook ADR 0039 and Rainbrook ADR
0047 §Settings and §Where auto-boost applies. These items also bind this app. The files are in
`~/build/xcode/rainbrook/docs/adr/`.

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 4,
part 1. Open point 1 gives the proposed parts.

Musicindex ADR 0117 R-CORE-1 puts each rule in musicindex-lib. This task writes no Kotlin copy of a rule.

Status: the task can start. Lib part L7 is in lib `689dd9e`, which the orchestrator accepted on 2026-12-12. The
orchestrator accepted the parts of open point 1 on 2026-12-12.

## Goal

1. Settings has the row **Boosts** after **Wallet**. Its value is "Auto-boost on" or "Auto-boost off" (ADR 0048
   item 12).
2. The Boosts screen has the rows of ADR 0048 items 26 and 27: the wallet notice, **Auto-boost** and the group
   **Each boost**. The group **Last boost** and the row **Boost history** are not in this task (open point 2).
3. The Auto-boost screen has the groups **Auto-boost**, **Limit** and **Where it applies** of ADR 0048 item 29. The
   group **Overrides** is not in this task (open point 1).
4. Each field edit, each stored value and each default comes from lib. The app stores each change immediately (ADR 0048
   items 16 and 17). The screens have no Done, Cancel or Save (item 14).

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Boost settings rules | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At lib `689dd9e`: `boostSettingsConstants`, `boostEditAmount`, `boostEditMinimumPlaySeconds`, `boostEditDailyLimit`, `boostEditMessage`, `boostEditSenderName`, `boostEditAppName`, `boostStoredAmountSats`, `boostStoredMinimumPlaySeconds`, `boostStoredAppName`, `boostCutMessage` and `boostCutName`. |
| Daily limit rules | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | `dailyLimitConstants`, `storedDailySats`, `spendingLimitFromStored` and `dayKey`. |
| Live block defaults | reuse | /home/citizen/build/musicindex-lib/ffi/src/relay.rs | `RelayBlockSelection()` with its UniFFI defaults gives the four switch defaults. |
| Preference store | extend | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | The pattern: the SharedPreferences file `rainbrook` and a binding function for each read. The new stores use the same file. Do not add DataStore. |
| Screen model holder | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | `walletModel` gives the holder pattern: `viewModel(factory = viewModelFactory { initializer { ... } })`. The boost settings model uses the same pattern. Do not add a second pattern. |
| Settings rows and pages | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Add `Page.Boosts` and `Page.AutoBoost`, the row in `SettingsRows.rows` and the route keys. |
| Switch and radio rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | `PlaybackSettingsScreen` has the switch row and the radio group with `selectableGroup`. Use the same rows. |
| Wallet state | reuse | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt | The Boosts screen reads `WalletState` to know if a wallet is connected. |
| Lib case reader | extend | app/src/test/java/org/rainbrook/rainbrook/NwcUriCaseTest.kt | It reads a case file from `vendor/musicindex-ffi/cases/`. The new tests read `settings-cases.json` and `limit-cases.json` in the same way. |

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0048-the-tabs-settings-pages-player-and-boost-sheet.md` items 12, 14 to 18 and
  26 to 29.
- `~/build/xcode/rainbrook/docs/adr/0039-a-custom-daily-limit-and-no-limit.md` items 1 to 7.
- `~/build/xcode/rainbrook/docs/adr/0047-boosts.md` §Settings and §Where auto-boost applies.
- As the example only: `~/build/xcode/rainbrook/Rainbrook/BoostsSettingsView.swift`,
  `AutoBoostSettingsView.swift`, `DailyLimitPicker.swift`, `Core/BoostSettings.swift` and
  `Core/SpendingLimit.swift`. The Swift `SettingsEdit` is an old copy. Use the lib functions of L7.
- `~/build/musicindex-lib/docs/tasks/` api task 035 and `~/build/musicindex-lib/ffi/tests/kotlin/boost/BoostCases.kt`
  at lib `689dd9e`: how a runner reads a settings case.
- `docs/adr/0002-*.md` only if a new dependency seems necessary. This task needs none.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `scripts/build-musicindex-ffi.sh`: `lib_revision` becomes `689dd9e497eee2c20398ccebb35226a0b71557d7`. Add
  `api/cases/boost/settings-cases.json` and `api/cases/boost/limit-cases.json` to `case_files`, and name them in the
  comment at line 10. Then run the script. It writes `vendor/musicindex-ffi/`, which Git excludes.
- New: `app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsStore.kt`,
  `boost/SpendingLimitStore.kt` and `boost/BoostSettingsModel.kt`.
- New: `app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt`.
- `navigation/NavState.kt`, `ui/SettingsScreens.kt`, `ui/AppFrame.kt` and `res/values/strings.xml`.
- New tests in `app/src/test/java/org/rainbrook/rainbrook/boost/`, and the navigation tests that list the Settings
  rows.
- `AGENTS.md`: the present state of Settings, the lib revision and the case files.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.
- The player, the relay clients and `PlaybackService`. Open point 1 puts them in a later part.

## What to build

1. **The settings store.** `BoostSettingsStore` reads and writes the SharedPreferences file `rainbrook`. It uses the
   key names of the iPhone app, with the prefix `rainbrook.autoBoost.`: `isEnabled`, `amountSats`, `message`,
   `senderName`, `appName`, `minimumPlaySeconds`, `stationsAndLiveItems`, `oncePerSongEachDay`, `liveBlocks.music`,
   `liveBlocks.chapter`, `liveBlocks.podcast` and `liveBlocks.other`.
   - A read with no stored value gives the lib default: `boostSettingsConstants()` for the switches and the texts,
     `boostStoredAmountSats(null)`, `boostStoredMinimumPlaySeconds(null)` and `boostStoredAppName(null)`, and
     `RelayBlockSelection()` for the four block switches.
   - A read of a stored number goes through `boostStoredAmountSats(stored)` or
     `boostStoredMinimumPlaySeconds(stored)`. A read of the app name goes through `boostStoredAppName(stored)`.
   - A write of the message goes through `boostCutMessage`. A write of the sender name or the app name goes through
     `boostCutName`.
2. **The limit store.** `SpendingLimitStore` uses the keys `rainbrook.dailyLimitSats`, `rainbrook.dailyLimitOff`,
   `rainbrook.spentSats` and `rainbrook.spentDay`.
   - `limit(today)` gives `spendingLimitFromStored(dailySats, off, spentSats, spentDay, today)`.
   - `storedDailySats()` gives `storedDailySats(stored)`.
   - `setDailyLimit(Sats { sats })` writes the amount and sets the off key to false. `setDailyLimit(NoLimit)` sets
     the off key to true and keeps the amount key (ADR 0039 item 5).
   - `today` comes from `dayKey(year, month, day)` with the local calendar of the phone. The store takes the clock
     as a parameter for the tests.
   - This task writes no spent amount. Slice 5 records the paid parts.
3. **The model.** `BoostSettingsModel : ViewModel` holds a `StateFlow` of the screen state: each switch, each field
   text, each field error, the daily limit choice, the custom field text and error, and the sats sent today.
   - A field edit calls the lib edit function with the text and the stored value. `Valid` writes the value and
     removes the error. `Invalid` keeps the stored value and shows the lib text below the field (ADR 0048 item 17).
   - The model stores a switch change and a daily limit choice immediately (item 16).
   - The daily limit choices are `dailyLimitConstants().choices`, then **Custom**, then **No limit**. A choice of
     **Custom** starts the field with the last amount, or with `storedDailySats()` after **No limit** (ADR 0039
     item 2). **Custom** stays selected when its amount is equal to a choice of the list.
   - The sats sent today is `limit(today).spentSats`. Lib gives 0 when the stored day is not today.
   - `AppFrame` gets the model through a holder function in `ui/SettingsScreens.kt` with the pattern of
     `walletModel`. The Settings row, the Boosts screen and the Auto-boost screen use the same model.
4. **The Boosts screen**, title **Boosts**.
   - With no connected wallet: "Boosts need a wallet." and **Connect a Wallet**, which opens the Wallet screen. The
     other rows show and are disabled (ADR 0048 item 26).
   - **Auto-boost**: a row with "On" or "Off" and a chevron. It opens the Auto-boost screen.
   - The group **Each boost**: **Boost amount** with "sats", **Boost message**, **From** with the hint "Your name",
     and **App name** with the hint of `boostSettingsConstants().defaultAppName`. Each field shows its error below
     it. The amount field uses the number keyboard.
5. **The Auto-boost screen**, title **Auto-boost**.
   - The group **Auto-boost**: the switch **Auto-boost**, the field **Minimum play time** with "seconds", and the
     switch **Once per song each day**. The footer is "Auto-boost pays your boost amount of N sats, unless an
     override applies.", with the stored amount.
   - The group **Limit**: **Daily limit** as a radio group, the field **Sats each day** when **Custom** is selected,
     and **Sats sent today** with "N sats". The footer is "The daily limit stops auto-boost, not a manual boost."
   - The group **Where it applies**: the switch **Stations and live items**, the label **Live show blocks** and the
     switches **Songs**, **Chapters**, **Show** and **Other blocks**. The four block switches are disabled when
     **Stations and live items** is off. The footer "Turn on Stations and live items to use these." shows only then.
6. **The row.** Settings shows **Boosts** after **Wallet**, with "Auto-boost on" or "Auto-boost off" and a chevron.
7. Each label is a string resource. Use the iPhone label text without a change.

## Acceptance criteria

### Mechanical

Each criterion has a test in `app/src/test/`. `scripts/check.sh` runs each test.

1. A model test replays each `edit_amount`, `edit_minimum_play_seconds`, `edit_message`, `edit_sender_name` and
   `edit_app_name` step of `vendor/musicindex-ffi/cases/settings-cases.json` through the model with a fake store.
   For `valid`, the store has the value and the field has no error. For `invalid`, the store keeps the earlier value
   and the field error is the text of the case.
2. A model test replays each `edit_daily_limit` step through the custom field in the same way. A valid edit stores
   `Sats { sats }` in the limit store.
3. A store test replays each `stored_limit` step of `limit-cases.json` through `SpendingLimitStore` with a fake
   preference file and a fake day. `limit(today)` is the `limit` of the case.
4. A store test: with no stored values, each read of `BoostSettingsStore` gives the lib default, and the four block
   switches give the values of `RelayBlockSelection()`.
5. A store test: a choice of **No limit** keeps the amount key. A later choice of **Custom** starts the field with
   that amount.
6. A model test: a switch change and a daily limit choice are in the store after the call, with no other step.
7. A model test: **Custom** stays selected when its amount is equal to a list choice.
8. A navigation test: `SettingsRows.rows` has `Page.Boosts` after `Page.Wallet`. The route keys of `Page.Boosts` and
   `Page.AutoBoost` read back to the same page.
9. The binding is at lib `689dd9e`: `boostEditAmount` resolves in the unit tests.
10. `scripts/check.sh` passes.

### Visual

A person must examine these items on the emulator or a phone. Report each item as open until that examination is
complete.

1. The Settings row **Boosts** shows "Auto-boost off" at the first start, and "Auto-boost on" after the switch is
   on.
2. With no wallet, the Boosts screen shows the notice and **Connect a Wallet**, and the other rows are disabled. A
   tap on **Connect a Wallet** opens the Wallet screen.
3. With a wallet, the Boosts screen and the Auto-boost screen show the rows of §What to build in that sequence.
4. An invalid **Boost amount** shows the lib error below the field. The value after a restart of the app is the last
   valid value.
5. **Custom** shows the field **Sats each day**. **No limit** removes the field.
6. With **Stations and live items** off, the four block switches are disabled and the footer shows.
7. The two screens are correct in the dark theme and after a rotation. A field text that is not valid stays after
   a rotation.

## Open Points

1. Orchestrator choice, 2026-12-12: slice 4 has three parts, each with one task file and one commit. This
   task is part 1.
   - Part 1: this task.
   - Part 2: the overrides. The **Auto-boost** item of ⋯ on a release page (ADR 0048 item 32.4; the crate gives
     `PageMenuItem.AUTO_BOOST`, and `PageMenu.supported` removes it now), the override sheet and the group
     **Overrides**. The orchestrator answered two questions. (a) Lib has no stored form for the override list. The iPhone app keeps
     its own Swift JSON form. Lib gives the stored form of `DailySongRecord` and, from L6, of the history. The
     recommendation is a lib read and write of the override list, as a new lib part. (b) ADR 0048 item 29 names
     four targets: a release, an episode, a show and a station. `BoostOverrideTarget` of lib and the iPhone code
     have only a release and a station.
   - Part 3: the player. The trigger, the pairing, the heart and the song record file. The app has no relay value
     feed now: no file in `app/src/main` reads a `RelayValuePayload`. The pairing needs that feed. Lib gives
     `decodeLiveValue` and `decodeMetadataSnapshot`.
   - Lib part L9 gives the stored form of the override list. Part 2 uses the release target and the station target
     of lib. Part 3 has the relay value feed as a platform part of the app.
   - Reason: the three parts have different stores, different screens and different checks. One commit would hold
     about 15 production files.
2. Orchestrator choice, 2026-12-12: the group **Last boost** shows a boost result, and slice 5 makes the first
   result. The row **Boost history** opens the history of slice 6. This task adds neither, so that no row opens a screen that does not exist. Slice 5
   adds **Last boost** and slice 6 adds **Boost history**.

## Checks

- Start the gate with this command, from the repository root:

  ```sh
  MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh > build/gate/wallet4-codex.log 2>&1
  ```

- Stop Gradle with `./gradlew --stop` after each gate. Do not start two builds at the same time.
- Put logs and other temporary files in `build/`, not in `/tmp`. Remove the temporary files that you made at the
  end.
- Do not start an emulator.

## Report

Write §Result: the changed files, the result of each mechanical criterion, and the test count before and after. Do
not commit. Leave each change in the working tree. The main session reads the diff and makes the commit.

## Result

Implemented on 2026-12-12. The changes stay in the working tree. No commit was made.

### Changed files

- `AGENTS.md`
- `app/build.gradle.kts`
- `app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsStore.kt`
- `app/src/main/java/org/rainbrook/rainbrook/boost/SpendingLimitStore.kt`
- `app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/boost/BoostSettingsModelTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/boost/BoostSettingsStoreTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/wallet/WalletModelTest.kt`
- `scripts/build-musicindex-ffi.sh`
- `docs/tasks/wallet-task-004.md`, only this section.

The binding script also regenerated the excluded folder `vendor/musicindex-ffi/` at the required revision.
The existing changes to the plan and to the earlier sections of this task stay as found.

### Mechanical criteria

| Criterion | Result | Checks |
| --- | --- | --- |
| 1 | Pass | The model test reads all 46 non-limit field edit steps from `settings-cases.json`. |
| 2 | Pass | The same test reads all 29 `edit_daily_limit` steps through the custom field. |
| 3 | Pass | The store test reads all 11 `stored_limit` steps with test preferences and a fixed clock. |
| 4 | Pass | The store test compares each missing value with its binding default. |
| 5 | Pass | The test selects No limit, constructs a new store, and selects Custom with the saved amount. |
| 6 | Pass | The model test checks each switch and daily limit selection immediately after the call. |
| 7 | Pass | The model test keeps Custom selected when its amount equals a list selection. |
| 8 | Pass | The navigation tests check the row sequence and the two page keys. |
| 9 | Pass | The field tests call `boostEditAmount` from lib `689dd9e497eee2c20398ccebb35226a0b71557d7`. |
| 10 | Pass | `scripts/check.sh` passed with exit 0. |

Before: 307 tests in the existing unit test reports. After: 320 tests, 0 failures and 0 errors.

The lib behavior differs from §What to build item 3: `spendingLimitFromStored` preserves the stored day and spent amount.
The last stored-limit case requires that behavior.
The model calls `spendingLimitRecording(limit, 0, today)` for the display, so lib resets an earlier day's total to 0.
This call writes no spending and adds no Kotlin day rule.

### Visual criteria

| Criterion | Result |
| --- | --- |
| 1: Settings row values | Pass for "Auto-boost off". The "on" value needs a wallet and is open. |
| 2: Wallet notice, disabled rows and Wallet navigation | Pass on the emulator |
| 3: Connected screen content and row sequence | Open: needs a wallet |
| 4: Invalid amount and restart persistence | Open: needs a wallet |
| 5: Custom field and No limit | Open: needs a wallet |
| 6: Disabled live block switches and footer | Open: needs a wallet |
| 7: Dark theme, rotation and invalid field text | Pass for the screen with no wallet, in the dark theme and in landscape. The field text after the screen turns needs a wallet and is open. |

### Main session check

The main session examined the diff and started the gate in `build/gate-tree`. The gate passed with exit 0:
320 tests, 0 failures and 0 errors. The earlier count was 308.

The main session examined the app on the emulator with no wallet. The screenshots are
`build/emulator/dl-shots/b1-*.png` and `b3-*.png`. The emulator has no wallet connection, so a person must examine
the open items on a phone with a wallet.

### Check with the test wallet

On 2026-12-13 the main session connected a test NWC wallet on the emulator and examined items 1 to 7 again.
All seven visual items pass. The shots and their dumps are in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet4-shots/`, with `README.md` as the index.

### Orchestrator decisions of 2026-12-13

- Operator choice: after a restart, a Custom daily limit of 1000 shows as the list selection "1000 sats".
  This is correct, because the store keeps only the amount and the No limit value (Rainbrook ADR 0039 item 5).
  The iPhone app shows the same result.
- Operator choice: the amount field stored each valid keystroke. A delete from 100 to 0 stored 1, and the
  error said "stays 1 sats". This is a defect.
- Correction: the field now stores its value only when the edit ends, on IME
  Done or when the focus leaves the field. An invalid text keeps the value from before the edit, and the
  error names that value. The test `numberFieldsStoreOnlyWhenTheEditEnds` checks this at the model layer.
  The text "1 sats" is lib text, and the orchestrator sends it to lib.
- Operator choice: the main session applied the same rule to the minimum play time and **Sats each day**.
  A Custom commit does nothing after the listener selects a different limit
  (`customCommitDoesNothingAfterAnotherChoice`).
- Operator choice: the rows "Auto-boost" and "Sats sent today" started 16 dp to the right of the headings,
  and the wallet state had an empty band above "Auto-boost". This is a defect. The two rows are now plain
  rows with the same start as the headings and a minimum height of 48 dp. The page column has no top
  padding, so the first row starts at the same height as the first row of the Settings screen.

The gate passed after the corrections with exit 0: 322 tests, 0 failures and 0 errors.
The new shots d02, d06 and d08 replace the earlier ones in the shots folder. The new shots d08a and d08b
show the error while the field has focus, and the amount 100 after the Boosts screen opens again.
