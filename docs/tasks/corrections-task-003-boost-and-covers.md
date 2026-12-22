# Corrections Task 003: The Boost Sheet, The Covers And The Network State

Owner: Rainbrook ADR 0058 items 14, 29, 39 and 41, Rainbrook ADR 0022 §The artwork retry, Rainbrook ADR 0047
§Threading and musicindex ADR 0026.

Source: a message from the orchestrator session on 2026-12-22, items 9, 13, 15, 17 and 22 of the audit.

Status: complete on 2026-12-22, apart from design item 7. The notice for an address that
does not open has no text yet.

## Files

- Read: the owner records in `~/build/xcode/rainbrook/docs/adr/` and `~/build/musicindex/docs/adr/`. Read
  `~/build/xcode/rainbrook/Rainbrook/` for the example behavior.
- Change, below `app/src/main/java/org/rainbrook/rainbrook/`: `boost/`, `cover/`, `wallet/QrScanner.kt`,
  `MainActivity.kt`, `PlaybackService.kt`, `ui/AppFrame.kt`, `ui/BoostSheet.kt`, `ui/BoostSettingsScreens.kt`,
  `ui/PlayerScreen.kt`, `ui/TrackArtwork.kt` and `res/values/strings.xml`. Also change the tests of these files.
- Do not change other files. A different delegate changes Search, the Library and the settings pages.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Accessibility semantics | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/AccessibilitySemantics.kt | `politeLiveRegion()` and `loadingLabel()` own the notices. |
| Cover loader | extend | app/src/main/java/org/rainbrook/rainbrook/cover/CoverLoader.kt | It is the one loader of each cover. |
| Boost history file | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostHistoryStore.kt | It reads and writes the history. |
| Network state | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | The service already has a `NetworkCallback`. |

## Design

1. **Waiting for the network.** `waitingForNetwork` of the two `PlayerScreenInput` calls in `MainActivity.kt` gets
   the true state: the app must connect, and no network path exists (ADR 0058 items 39 and 41). Copy the condition of
   `waitingForNetwork` in `RadioPlayer.swift`.
2. **The artwork retry.** The player screen and the mini player load an artwork with no image again after 2, 5, 10
   and 30 seconds, then stop until the artwork changes. When the network returns, the load starts again at once. The
   placeholder stays during the wait (ADR 0022 §The artwork retry). The intervals are in one function with a unit
   test. A row cover has no retry.
3. **Auto-boost settings from the boost sheet.** The boost sheet comes back with its amount, message and target after
   the listener closes the settings (ADR 0058 item 14).
4. **Sats sent today.** The value of `ui/BoostSettingsScreens.kt` changes at once after each payment while the screen
   is open, and at the start of a new local day (ADR 0058 item 29).
5. **The notices.** Each status, error and result text in `ui/BoostSheet.kt` and `wallet/QrScanner.kt` uses
   `politeLiveRegion()`, and each progress indicator uses `loadingLabel()` (musicindex ADR 0026).
6. **The history read.** `BoostHistoryStore` reads the file on an I/O thread (ADR 0047 §Threading). An entry that the
   app adds before the read ends must stay, and must not replace the stored entries.
7. **An address that does not open.** When `openUri` fails in `ui/AppFrame.kt`, the app shows a notice. Use a present
   text and the present notice component of the app. If no present text fits, stop and report the text that is
   necessary.

## Acceptance Criteria

Mechanical, each with a unit test or a Robolectric test at the layer that owns the rule:

1. The player shows the waiting state with no network path, and does not show it with a path.
2. The retry times are 2, 5, 10 and 30 seconds. A new artwork and the return of the network start them again.
3. The boost sheet keeps the amount, the message and the target through the settings page.
4. The value of the sats changes after a payment with no new open of the screen.
5. The semantics tree of the boost sheet and of the scanner has the live region and the loading label.
6. The history read does not run on the caller thread. An entry added before the end of the read is in the file
   together with the stored entries.
7. A failed `openUri` gives the notice.

Visual: none.
