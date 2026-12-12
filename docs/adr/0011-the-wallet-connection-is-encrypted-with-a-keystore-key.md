# ADR 0011: The Wallet Connection Is Encrypted With A Keystore Key

- Status: accepted on 2026-12-12 by the orchestrator session for parity step 6, with option A. No test enforces
  each rule, so this record stays current.
- Date: 2026-12-12
- Owner: Rainbrook ADR 0007 §Storage owns the storage rules of the wallet connection, and they also bind this app.
  This record owns only the platform part of this app: the key, the file, the backup rules and the failure
  behavior.
- Bar: difficult to change. A change of the key or of the file form makes each stored connection unreadable, and
  each user must then paste the connection again. An agent can also make the opposite choice by mistake: the usual
  Android advice names `EncryptedSharedPreferences`, and the default backup rules copy `shared_prefs` and
  `filesDir` to the cloud backup.
- Uses: musicindex ADR 0117 R-CORE-1 and R-CORE-4, and ADR 0123 R-NWC-2 item 1. The Rainbrook iPhone file
  `Rainbrook/KeychainSecretStore.swift` is the example.

## Terms

- The **connection** is the canonical NWC URI that `parseNwcUri` of the binding gives. It contains the client
  secret. A person with the secret can spend from the wallet. The wallet budget is the maximum. It is an established term of
  NIP-47.
- The **Android Keystore** is the system service that keeps a key in a hardware module or in a system service. The
  app can use the key, but it cannot read the key bytes. It is an established Android term.
- **Auto Backup** is the Android backup of app files to the cloud account of the user, and the device-to-device
  transfer. It is an established Android term.

## Context

Rainbrook for Android has no wallet. Parity step 6 adds the NWC wallet connection of Rainbrook ADR 0007. The iPhone
app keeps the connection in the Keychain with `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`:

- The app can read the connection while the phone is locked, after the first unlock. An auto-boost pays during
  locked playback.
- The connection does not go into a backup, and it does not go to a different device.

The manifest of this app has no `android:allowBackup` attribute. Thus Auto Backup is on, and it copies
`shared_prefs`, `filesDir` and the databases. It does not copy `noBackupFilesDir` or `cacheDir`.

The candidates are:

| Candidate | Good | Bad |
| --- | --- | --- |
| A. An AES-256-GCM key in the Android Keystore, and the encrypted connection in a file in `noBackupFilesDir` | No new dependency. The key does not leave the device, and the file is not in a backup. This agrees with `ThisDeviceOnly`. The key is available after the first unlock, also while the phone is locked. | About 60 lines of platform code. A lost key makes the file unreadable. |
| B. `EncryptedSharedPreferences` of `androidx.security:security-crypto` | Less code. | AndroidX deprecated all its APIs in `security-crypto` 1.1.0-alpha07 (2025-04-09) and 1.1.0-beta01 (2025-06-04), "in favour of existing platform APIs and direct use of Android Keystore" (AndroidX security release notes, examined on 2026-12-12). It adds Tink. Its file is in `shared_prefs`, so Auto Backup copies it unless a rule excludes it. A restored file with no key gives an error at each read. |
| C. The connection as plain text in a file in `noBackupFilesDir` | Least code. File-based encryption of the system encrypts it at rest. | A person with root access or a file copy of an unlocked phone reads the secret. It is less than the iPhone Keychain gives. |
| D. Tink with a Keystore master key | A maintained library with key rotation. | A new dependency for one value. |

## Decision

### R-WALLET-1: The Keystore key

1. The app makes one AES-256-GCM key in the Android Keystore, with the alias `rainbrook.wallet`. The key has the
   purposes encrypt and decrypt, block mode GCM and no padding.
2. The key requires no user authentication and no unlocked device. The app must read the connection while the
   phone is locked, after the first unlock (Rainbrook ADR 0007 §Storage).
3. The key does not require StrongBox. Not each device has StrongBox.

### R-WALLET-2: The file

1. The file is `noBackupFilesDir/wallet/connection.bin`. It contains the GCM IV and the encrypted connection. The
   app writes it atomically, through a temporary file and a rename.
2. The connection is stored only in this file. It does not go into `SharedPreferences`, `filesDir`, a log, a crash
   report, an error text or a notification.
3. **Disconnect** deletes the file and the key.

### R-WALLET-3: The backup rules

1. Auto Backup and the device transfer do not copy the file, because it is in `noBackupFilesDir`.
2. The Keystore key is not in a backup. A restored phone thus has no wallet, and the user pastes the connection
   again.
3. A future backup rules file must not include `noBackupFilesDir/wallet`.

### R-WALLET-4: A failed read

1. If the file does not decrypt, or if the key is missing, the app deletes the file and the key. Settings › Wallet
   then shows no wallet and the storage text. The app does not stop.
2. The store calls run off the main thread.

## Mechanical checks

These checks have a Robolectric or JVM test. Each failure message names this record.

1. A write and a read give the same connection. A delete gives no connection.
2. The stored file does not contain the bytes of the secret.
3. The file is below `noBackupFilesDir`.
4. A file with changed bytes gives no connection and no exception, and the file is gone after the read.

Robolectric has no Android Keystore. The test uses a fake key provider through the store interface. The real
Keystore path is a visual check.

## Visual Checks

A person must examine these items on a phone. Report each item as open until that examination is complete.

1. After a restart of the phone and one unlock, a locked phone reads the stored connection.
2. A reinstall of the app gives no wallet.

## Consequences

- The store has an interface with two parts: the Keystore key provider and the file. The tests use a fake key
  provider.
- The app has no new dependency.
- A key that the system loses, for example after a change of the lock screen on some devices, removes the wallet.
  The user pastes the connection again.

## Open Points

1. The app-wide `android:allowBackup` value is open. The manifest has no attribute now, so Auto Backup is on. This
   record needs only `noBackupFilesDir`.
