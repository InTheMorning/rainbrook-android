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

Not started.
