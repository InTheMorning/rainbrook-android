# Task wallet-002: Scan The Wallet Connection QR Code

Date: 2026-12-12. Owner: Rainbrook ADR 0007 §QR code scanning and Rainbrook ADR 0048 items 19 and 24. The items
also bind this app. The files are in `~/build/xcode/rainbrook/docs/adr/`. The slice list is in
[the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 2.

Status: accepted by the orchestrator on 2026-12-12. The task changes the
Wallet screen of [task wallet-001](wallet-task-001.md), so it starts after wallet-001 is committed. Thus it also
waits for lib part L1.

## Goal

1. With no wallet, the Wallet screen shows **Scan QR Code** below **Paste**.
2. A tap asks for camera access only at that time. With no access, the screen shows "Allow camera access in Settings
   to scan a QR code." and does not open the scanner.
3. The scanner reads QR codes. It gives each text to the same connect step as **Paste**. It closes after the first
   correct NWC URI. A QR code that is not a wallet connection shows the L1 text for it, and the scanner stays open.
4. A phone with no camera does not show **Scan QR Code**.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Connect step of Paste | new | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt | Searched `app/src/main` at `3c7dbaf`: the file does not exist yet. Task wallet-001 makes it, and this task then extends it. The scanner gives its text to the same function. |
| NWC URI parse | reuse | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | `parseNwcUri` through the connect step. |
| Wallet texts | new | /home/citizen/build/musicindex-lib/ffi/src/nwc.rs | Searched `ffi/src` at `b73ce84`: no text. Lib part L1 must also give the text for a scanned text that is not a wallet connection. The iPhone text is "This QR code is not a wallet connection." |
| Camera preview and frames | new | app/src/main/java/org/rainbrook/rainbrook/wallet/QrScanner.kt | Searched `app/src/main` and `gradle/libs.versions.toml`: no camera code and no camera library. CameraX `camera-camera2`, `camera-lifecycle` and `camera-view` 1.7.0. |
| QR decoder | new | app/src/main/java/org/rainbrook/rainbrook/wallet/QrScanner.kt | Searched the same places: no barcode code. ZXing `com.google.zxing:core` 3.5.4 decodes the luminance plane of each CameraX frame. |

## License check

The main session read the POM files on 2026-12-12. Orchestrator choice, 2026-12-12: CameraX with ZXing
core.

| Library | Version | License in the POM | ADR 0002 R-FDROID-2 |
| --- | --- | --- | --- |
| `com.google.zxing:core` | 3.5.4 | Apache License 2.0 (parent POM `zxing-parent` 3.5.4) | Free. Not a Google Play Services part. |
| `androidx.camera:camera-core` | 1.7.0 | Apache License 2.0 and BSD-3-Clause | Free. |
| `androidx.camera:camera-camera2` | 1.7.0 | Apache License 2.0. It uses `dagger` (Apache License 2.0). | Free. |
| `androidx.camera:camera-lifecycle`, `camera-view` | 1.7.0 | Apache License 2.0, as the other CameraX modules (the implementer reads the two POMs and writes the result in §Result) | Free. |

The CameraX POMs name `camera-mlkit-vision` only as a version constraint, not as a dependency. Do not add
`camera-mlkit-vision` or a `com.google.mlkit` module. They need Google Play Services.

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0007-nwc-wallet-configuration.md` §QR code scanning.
- `~/build/xcode/rainbrook/Rainbrook/WalletSettingsView.swift` and `QRScannerView.swift`, as the example only.
- `docs/adr/0002-the-first-distribution-path-is-f-droid.md`.
- The files of task wallet-001.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `gradle/libs.versions.toml` and `app/build.gradle.kts`: the four CameraX modules and ZXing core.
- `app/src/main/AndroidManifest.xml`: `android.permission.CAMERA`, and `<uses-feature
  android:name="android.hardware.camera.any" android:required="false"/>`.
- New: `app/src/main/java/org/rainbrook/rainbrook/wallet/QrScanner.kt`.
- `wallet/WalletModel.kt`, `ui/SettingsScreens.kt` and `res/values/strings.xml` for the screen labels.
- New tests in `app/src/test/java/org/rainbrook/rainbrook/wallet/`.
- `AGENTS.md`: the present state of the Wallet screen.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.

## What to build

1. **The button.** **Scan QR Code** shows only when `PackageManager.FEATURE_CAMERA_ANY` is present.
2. **The permission.** A tap asks for `CAMERA` with the activity result API. The app does not ask at start.
3. **The scanner.** A full-screen view with the CameraX preview, the text "Scan the connection QR code of your
   wallet." and **Cancel**. An `ImageAnalysis` analyzer decodes each frame with ZXing `QRCodeReader`, off the main
   thread. It gives each decoded text to the connect step of `WalletModel`.
4. **The result.** A correct URI closes the scanner, and the Wallet screen shows the wallet. Each other text shows
   the L1 text in the scanner. The scanner stays open.
5. **No rule in Kotlin.** The connect step is the one of wallet-001. The scanner does not examine the text.

## Acceptance criteria

### Mechanical

Each criterion has a test in `app/src/test/`. `scripts/check.sh` runs each test.

1. The decoder of `QrScanner.kt` decodes a QR image that the test makes with ZXing `QRCodeWriter` from a correct URI
   of the lib case file. The result is that URI.
2. `WalletModel` gives the scanned text and the pasted text to the same function. A test with a correct URI and a
   test with an incorrect text give the same state as the paste tests of wallet-001.
3. A Robolectric test of the merged manifest finds the `CAMERA` permission and the camera feature with
   `required="false"`.
4. `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` contains no `com.google.mlkit`, no
   `com.google.android.gms` and no `camera-mlkit-vision`.
5. `scripts/check.sh` passes.

### Visual

A person must examine these items on the emulator or a phone. Report each item as open until that examination is
complete.

1. The camera permission request shows only after a tap on **Scan QR Code**.
2. **Scan QR Code** reads the connection QR code of Alby Hub on a different screen, and the Wallet screen then shows
   the wallet. If the emulator camera cannot read the QR code, write that in §Result. This item
   is then a check for a person on a phone.
3. A different QR code shows the L1 text, and the scanner stays open.
4. With the camera access refused, the screen shows the access text and no scanner.

## Open Points

1. Open finding, 2026-12-12: when the camera does not start, the Wallet screen shows the camera access text. This
   text is for a refused permission. The orchestrator accepted the slice with this finding. No change now.

## Report

Write §Result: the changed files, the result of each mechanical criterion, the two POM licenses of the license check,
and the test count before and after. Do not commit. Leave each change in the working tree. The main session reads
the diff and makes the commit.

## Result

Implemented. The changes remain in the working tree. No commit was made.

Changed files:

- `AGENTS.md`
- `gradle/libs.versions.toml`
- `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/org/rainbrook/rainbrook/wallet/QrScanner.kt`
- `app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/test/java/org/rainbrook/rainbrook/wallet/QrScannerTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/wallet/CameraManifestTest.kt`
- `app/src/test/java/org/rainbrook/rainbrook/wallet/WalletModelTest.kt`
- `docs/tasks/wallet-task-002.md` (this section only)

`WalletModel` parses each text in one connect step. Paste and scans use that step.
An accepted scan closes the scanner before storage. Storage continues in the model scope after the scanner closes.
A refused text shows `nwcNotAWalletConnectionText()` in the scanner and keeps the scanner open.

The Wallet screen uses the specified footer when Scan QR Code shows. Without a camera, it keeps the wallet-001 footer.
CameraX gives frames to ZXing on a background thread. The scanner closes each frame and releases its camera when removed.

Mechanical results:

| Criterion | Result | Test |
| --- | --- | --- |
| 1. QR decoding | Pass | `QrScannerTest` makes a QR image from a lib case URI and checks the decoded text. It also checks padded frames and a blank frame. |
| 2. One connect step | Pass | `WalletModelTest` compares scan and Paste results, retained storage, scanner error text, and storage errors. It checks the callback before storage. |
| 3. Merged manifest | Pass | `CameraManifestTest` checks the CAMERA permission and the two optional camera features through Robolectric. |
| 4. Free dependencies | Pass | The release dependency command returned 0. Its report contains no `com.google.mlkit`, `com.google.android.gms`, or `camera-mlkit-vision`. |
| 5. Gate | Pass | The specified gate command returned 0. The log is `build/gate/wallet2-codex.log`. |

The dependency report is `build/gate/wallet2-dependencies.log`.
`./gradlew --stop` returned 0 after the dependency command.
The manifest also makes `android.hardware.camera` optional. This prevents the CAMERA permission from requiring a rear camera.
The gate generates a release artifact list for the dependency test. The test refuses each prohibited module.

License check, 2026-12-12:

| POM | License |
| --- | --- |
| `androidx.camera:camera-lifecycle:1.7.0` | Apache License 2.0 |
| `androidx.camera:camera-view:1.7.0` | Apache License 2.0 |

The POMs came from the Google Maven repository. The copies are `build/camera-lifecycle-1.7.0.pom` and `build/camera-view-1.7.0.pom`.

The test count increased from 289 to 297. All 297 tests passed, with no failures, errors, or skipped tests.
The gate also passed the APK build, Android lint, ADR links, and entity token checks.
`./gradlew --stop` returned 0 after each gate run. No builds ran at the same time.
The APK lists the two camera features as optional, with no implied camera requirement.

Visual results:

| Item | Result |
| --- | --- |
| 1. Permission request only after a tap | Pass on the emulator. The app start shows no request. The request shows after the tap on Scan QR Code. Shots `s1-light-wallet-empty` and `s1-light-permission`. |
| 2. Alby Hub connection QR code | Open. The emulator camera shows no QR code. A person must read the QR code from a different screen with a phone. |
| 3. Other QR code keeps the scanner open | Open. The emulator camera shows no QR code. A person must examine the error text and the scanner on a phone. |
| 4. Refused camera access | Pass on the emulator. "Don't allow" shows the access text and opens no scanner. Shot `s1-light-denied`. |

The main session examined the emulator on 2026-12-12. After the permission grant, the scanner opens with Cancel and the scanner text, and Cancel closes it. Shots `q1-light-scanner`, `q1-dark-scanner` and `q1-light-after-cancel`. The shots are in `~/build/musicindex-research/check-apks/rainbrook-android-wallet2-shots/`.
A camera start failure also shows the access text.
The main session ran the gate again: 297 tests, with no failures and no errors.
The binding remains at `b45bbe5`. The binding build script and musicindex-lib remain unchanged.
