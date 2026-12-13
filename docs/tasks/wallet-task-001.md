# Task wallet-001: Connect A Wallet On The Wallet Screen

Date: 2026-12-12. Owner: Rainbrook ADR 0007 §Settings, §Validation and §Storage, and Rainbrook ADR 0048 items 12,
19, 20, 24 and 25. The items also bind this app. The files are in `~/build/xcode/rainbrook/docs/adr/`. The platform
part is [ADR 0011](../adr/0011-the-wallet-connection-is-encrypted-with-a-keystore-key.md) of this app.
The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md).

Status: accepted by the orchestrator on 2026-12-12 as parity step 6 slice 1. Do not start before lib gap L1 is in a
gated lib revision. The orchestrator sent L1 to lib.

## Goal

1. Settings has the row **Wallet** after **Playback**. The row shows "Connected" or "Not connected".
2. With no wallet, the Wallet screen shows **Paste**, the footer that tells how to connect, and the error text of the
   last attempt.
3. **Paste** reads the clipboard one time. A correct NWC URI is stored and the screen shows the wallet. An incorrect
   text shows the error text of the binding, and the stored connection does not change.
4. With a wallet, the screen shows the relay host, the wallet key prefix and the `lud16` address if the URI has one.
   The footer is "The boost settings are on the Boosts screen." **Disconnect** is in a group of its own, and it has
   a confirmation.
5. The app does not show the secret, and the secret goes only into the store of ADR 0011.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| NWC URI parse | reuse | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | `parseNwcUri` gives the canonical URI and `NwcError` (musicindex ADR 0123 R-NWC-2 item 1). |
| Wallet summary and wallet texts | new | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | Searched `ffi/src/nwc.rs`, `ffi/src/boost.rs` and `nwc/src` at `b73ce84`: no summary of `NwcConnection` and no text for `NwcError`. Lib gap L1 of the plan. The orchestrator sends it to `lib`. Kotlin does not write it. |
| Settings rows | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Add `Page.Wallet` to `SettingsRows.rows` after `Page.Playback`, and its saved stack name. |
| Settings screens | extend | /home/citizen/build/rainbrook-android/app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | Add the row value and the Wallet screen beside the other Settings screens. |
| Wallet secret store | new | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletSecretStore.kt | Searched `app/src/main` for `KeyStore`, `EncryptedSharedPreferences` and `noBackupFilesDir`: only `DownloadFiles` uses `noBackupFilesDir`, for audio files. The iPhone example is `Rainbrook/KeychainSecretStore.swift`. ADR 0011 gives the form. |
| Wallet screen model | new | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt | Searched `app/src/main` for a wallet or NWC model: none. The iPhone example is `Rainbrook/WalletSettingsModel.swift`. It holds the state and calls the store and the binding off the main thread. |

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0007-nwc-wallet-configuration.md` §Settings, §Validation and §Storage.
- `~/build/xcode/rainbrook/docs/adr/0048-the-tabs-settings-pages-player-and-boost-sheet.md` items 12 to 25.
- `docs/adr/0011-the-wallet-connection-is-encrypted-with-a-keystore-key.md`.
- `~/build/xcode/rainbrook/Rainbrook/WalletSettingsView.swift` and `WalletSettingsModel.swift`, as the example only.
- The generated Kotlin names in the binding after `scripts/build-musicindex-ffi.sh`.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `scripts/build-musicindex-ffi.sh`: `lib_revision` is the gated lib revision with L1. The orchestrator gives it.
- New: `app/src/main/java/org/rainbrook/rainbrook/wallet/WalletSecretStore.kt` and `WalletModel.kt`.
- `navigation/NavState.kt`, `ui/SettingsScreens.kt`, the place that makes the Settings stack, and
  `res/values/strings.xml` for the screen labels.
- New tests in `app/src/test/java/org/rainbrook/rainbrook/wallet/`.
- `AGENTS.md`: replace "The app has no wallet screen and no NWC network client." with the present state.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.
- The boost code, the player and the relay clients.

## What to build

1. **The store.** `WalletSecretStore` follows ADR 0011 R-WALLET-1 to R-WALLET-4. It has a key provider interface
   with the Android Keystore version and a test version.
2. **Paste.** **Paste** is a button, not a text field. A tap reads the primary clip of `ClipboardManager` one time.
   The text goes to `parseNwcUri`. On success, the store writes the canonical URI of the result. On an error, the
   screen shows the L1 text of the `NwcError`. The error text does not contain the clipboard text.
3. **The summary.** The screen shows the L1 summary of the stored connection: the relay host, the key prefix and
   the `lud16` address.
4. **Disconnect.** A tap shows the confirmation "Disconnect the wallet?" with **Disconnect** and **Cancel**.
   **Disconnect** deletes the connection (R-WALLET-2 item 3).
5. **A failed read.** The screen shows no wallet and the L1 storage text (R-WALLET-4).
6. **No rule in Kotlin.** The app does not parse a URI, cut a key prefix or select an error text. If the binding does
   not give a value that the screen needs, stop and report it.

## Acceptance criteria

### Mechanical

Each criterion has a test in `app/src/test/`. `scripts/check.sh` runs each test.

1. `WalletSecretStore`: a write and a read give the same URI, and a delete gives no URI (ADR 0011 check 1).
2. The stored file does not contain the secret text of the URI (ADR 0011 check 2).
3. The file is below `noBackupFilesDir` (ADR 0011 check 3).
4. A file with changed bytes gives no URI and no exception, and the file is gone after the read (ADR 0011 check 4).
5. `WalletModel` with a correct URI from the lib case file stores the canonical URI of `parseNwcUri`, and its state
   gives the L1 summary.
6. `WalletModel` with an incorrect URI keeps the stored URI, and its state gives the L1 text of the error. The state
   text does not contain the secret.
7. `SettingsRows.rows` is **Playback**, **Wallet**, **Saved filter** and **Diagnostics**, and the row value of
   **Wallet** comes from `WalletModel`.
8. `rg -n "substring|take\(8\)|startsWith\(\"nostr" app/src/main/java/org/rainbrook/rainbrook/wallet` gives no
   result.
9. `scripts/check.sh` passes.

### Visual

A person must examine these items on the emulator or a phone. Report each item as open until that examination is
complete.

1. **Paste** with a copied Alby Hub URI shows the wallet. The secret does not show.
2. **Paste** with a different text shows the error text, and the screen keeps its state.
3. **Disconnect** with the confirmation removes the wallet. After a restart of the app, the wallet stays removed.
4. The Settings row shows "Connected" and "Not connected" correctly.
5. After a restart of the phone and one unlock, a locked phone reads the stored connection (ADR 0011 visual check 1).

## Operator Choices

None.

## Open Points

1. The Boosts row of Settings comes in slice 4, with its screen.
2. The clipboard text stays on the clipboard after **Paste**, as on the iPhone.

## Report

Write §Result: the changed files, the result of each mechanical criterion, and the test count before and after. Do
not commit. Leave each change in the working tree. The main session reads the diff and makes the commit.

## Result

Implemented. The changes remain in the working tree. No commit was made.

Changed files:

- `AGENTS.md`
- `app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`
- `app/src/main/java/org/rainbrook/rainbrook/wallet/WalletSecretStore.kt`
- `app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/navigation/NavStateTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/wallet/WalletSecretStoreTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/wallet/WalletModelTest.kt`
- `docs/tasks/wallet-task-001.md` (this section only)

Mechanical results:

| Criterion | Result | Test |
| --- | --- | --- |
| 1. Write, read and delete | Pass | `WalletSecretStoreTest.writeReadAndDelete` checks the URI and key deletion. |
| 2. No secret text in the file | Pass | `WalletSecretStoreTest.fileContainsNoSecretText` checks the encrypted file and temporary file removal. |
| 3. File below `noBackupFilesDir` | Pass | `WalletSecretStoreTest.fileIsBelowNoBackupFilesDir` checks the Android directory and file name. |
| 4. Changed bytes | Pass | `WalletSecretStoreTest.changedCiphertextRemovesTheFileAndKey` checks the read result, file removal and key removal. |
| 5. Correct URI | Pass | `WalletModelTest.validPasteStoresTheCanonicalUriAndBindingSummary` checks the canonical URI and binding summary. |
| 6. Incorrect URI | Pass | `WalletModelTest.incorrectPasteKeepsTheWalletAndUsesBindingErrorText` checks the stored URI, summary, error text and secret exclusion. |
| 7. Settings rows | Pass | `WalletModelTest.settingsSequenceAndWalletStackAreSaved` checks the sequence and saved stack. The model supplies the row value. |
| 8. No Kotlin URI rules | Pass | `WalletModelTest.walletHasNoKotlinUriOrSummaryRules` checks the prohibited source patterns. The specified `rg` command also gave no result. |
| 9. Gate | Pass | The specified gate command returned 0. The log is `build/gate/wallet1-codex.log`. |

The test count increased from 271 to 289. All 289 tests passed, with no errors or skipped tests.
The gate also passed the APK build, Android lint, ADR links and entity token checks.
`./gradlew --stop` returned 0 after the gate. No builds ran at the same time.

The binding remains at `b45bbe5`. The build script and musicindex-lib remain unchanged.
The wallet status words cite `~/build/musicindex/docs/glossary.md` in `strings.xml`.

Visual results:

| Item | Result |
| --- | --- |
| 1. Paste an Alby Hub URI without showing the secret | Open for an Alby Hub URI. On the emulator, the lib test URI "lud16 and two relays" shows the relay host, `abcdef01…` and the address. No screen dump and no byte of `connection.bin` contains the secret. |
| 2. Paste incorrect text and examine the error and retained state | Emulator: an empty clipboard shows "This is not a Nostr Wallet Connect link.", and the screen keeps Paste. A person must examine it on a phone. |
| 3. Confirm Disconnect and restart the app | Emulator: the dialog "Disconnect the wallet?" removes the wallet and `no_backup/wallet` is empty. After a forced stop, Settings shows "Not connected". A person must examine it on a phone. |
| 4. Examine Connected and Not connected on the Settings row | Emulator: each value shows in dark and in light, and "Connected" stays after a forced stop. A person must examine it on a phone. |
| 5. Read the connection while locked after a phone restart and one unlock | Open. A person must examine a phone. |
| ADR 0011: reinstall gives no wallet | Open. A person must examine a phone. |

The main session took the emulator shots. They are in
`~/build/musicindex-research/check-apks/rainbrook-android-wallet1-shots/`.
The main session ran the gate again after the last change: 289 tests, 0 failures.
