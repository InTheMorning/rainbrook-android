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

None.

## Report

Write §Result: the changed files, the result of each mechanical criterion, the two POM licenses of the license check,
and the test count before and after. Do not commit. Leave each change in the working tree. The main session reads
the diff and makes the commit.

## Result

Not started.
