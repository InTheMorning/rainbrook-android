# Task ios-defects-001: The iPhone Defects Of 2026-12-15 On Android

Date: 2026-12-15. The orchestrator session sent three defects that the rainbrook session found and corrected on the
iPhone. The operator asked this app to examine each defect and to correct it if it occurs on Android.

Status: done on 2026-12-15.

Operator choice (sent by the orchestrator): the switch "Once per song each day" stays with no change.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| App frame with the mini player | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | The mini player is in a `Column` below the page area. A page can not go behind it. |
| Keyboard padding of a page | new | app/src/main/java/org/rainbrook/rainbrook/ui/KeyboardPadding.kt | Searched `imePadding` and `WindowInsets` in `app/src/main/java` and `~/build/musicindex-lib`. Only the station editor and two sheets use `imePadding`. A sheet has its own window, so its full keyboard padding is correct. No page padding existed. |

## Results

1. **The mini player covers the Settings pages: does not occur.** `AppFrame.kt` puts the mini player in the
   `Column` of the frame, below the `Box(Modifier.weight(1f))` of the page. The emulator check: the last row
   "Other blocks" of Auto-boost ends at y 1959, and the mini player starts at y 2054. Playback, Saved filter,
   Diagnostics, Boosts and Wallet also end above the mini player.
2. **The station editor does not keep "Live value address" in view: occurs on a low screen.** In portrait at font
   scale 1.0 the field stays in view.

   In landscape the editor page was blank after the tap. The page area ended at
   y 504, above the keyboard top at y 515. The editor also added `imePadding()`, the full keyboard height of about
   565 px. That left no height for the fields.

   Correction: `Modifier.keyboardPadding()` pads only the part of the keyboard that covers the node. The editor uses
   it in place of `imePadding()`. Its scroll container keeps the focused field in view. After the correction, the
   focused field shows at y 133 to 280 in landscape, above the keyboard, with no manual scroll.
3. **The minimum play time row has no name: does not occur.** `BoostFieldRow` gives the name as the `label` of an
   `OutlinedTextField`. With a value, the label stays on the top border of the field. The emulator shot shows
   "Minimum play time" above "60 seconds".

## Criteria

Mechanical:

1. `KeyboardCoverTest` proves the padding values. A node above the keyboard gets 0. A node behind the keyboard gets
   the covered part. A node to the bottom of the window gets the full keyboard. With no keyboard, the value is 0.
   Met.
2. `scripts/check.sh` passes. Met.

Visual (done by the agent on the emulator, Android API 36, 1080 × 2400):

1. Each Settings page ends above the mini player. Met.
2. In portrait and in landscape, "Live value address" stays above the keyboard after the tap, with no manual
   scroll. Met.
3. The row "Minimum play time" shows its name with the value 60. Met.

The shots are in `~/build/musicindex-research/check-apks/rainbrook-android-ios-defects-shots/`.
