# Parity Step 6: The Wallet And The Boosts

- Date: 2026-12-12
- Status: accepted by the orchestrator session on 2026-12-12. This plan states no rule. Rainbrook ADR 0007, ADR
  0023, ADR 0038, ADR 0039, ADR 0047 and ADR 0048 own the behavior, and they also bind this app. musicindex ADR 0117 R-CORE-1
  and ADR 0121 R-IO-1 put each client rule in musicindex-lib.
- Lib revision examined: musicindex-lib `b73ce84`.

## The Platform Part And The Lib Part

Kotlin holds only the platform part: the relay socket, the HTTPS calls, the secret store, the files, the clock and
the screens. Each rule comes from the binding.

### What lib has now

These are in `ffi/src/nwc.rs` and `ffi/src/boost.rs`. I examined the code at `b73ce84`.

- The NWC events: `parseNwcUri`, `nwcWalletInfo`, `nwcRequestEvent` and `nwcResponse` (musicindex ADR 0123
  R-NWC-2). The requests are `GetInfo`, `PayInvoice` and `PayKeysend` with TLV records.
- The auto-boost signals: `BoostTrigger`, `BoostPairing`, `AutoBoostHeartMark`, `autoBoostHeart`,
  `autoBoostLineBefore`, `autoBoostLineAfter` and `boostRunningPlayedSeconds`.
- The split and the decision: `boostShares`, `boostParts`, `boostDecide`, `boostDecideOnDemand` and
  `boostDecideManual`.
- The overrides: `boostSetOverride`, `boostValidOverrides`, `boostOverrideAmount`, `boostOnDemandTarget` and
  `boostAmountRange`.
- The daily limit: `spendingLimitRemaining`, `spendingLimitPermits`, `spendingLimitRecording`,
  `spendingLimitFromStored`, `storedDailySats`, `dailyLimitConstants` (with the choices) and `dayKey`.
- The daily song record: `DailySongRecord` with its file form, and `dailySongIdentity`.
- The result texts: `BoostResult`, `boostResultFailed`, `boostStatusText`, `boostRetryText`, `boostSkipText` and
  `boostNoWalletText`.

### What lib does not have

The orchestrator inference is correct. The boost payer, the history, the retry and the NWC session are not in lib.
The search also found more gaps. Each gap is a Swift rule in the iPhone app now. The paths are relative to
`~/build/xcode/rainbrook/Rainbrook`.

| Gap | iPhone source | Evidence at `b73ce84` |
| --- | --- | --- |
| L1. The wallet summary and the wallet texts: the relay host, the 8-character key prefix, the four parse error texts, the connected text, the keysend warning, the storage text and the test error texts | `Core/WalletSummary.swift`, `Core/WalletStatusText.swift`, `Core/NWCConnection.swift` | `NwcError` has no text function. No function gives a summary of `NwcConnection`. |
| L2. The Nostr relay messages and the NWC session: `REQ`, `CLOSE` and `EVENT` from the client, `EVENT`, `EOSE`, `OK` and `CLOSED` from the relay, the info subscription, the subscription before the request, the `OK` refusal and the 10-second limit | `Core/RelayMessage.swift`, `Core/NWCClient.swift`, `Core/NWCPayment.swift` | No `REQ`, `EOSE` or subscription code in `ffi/src` or `nwc/src`. |
| L3. The boost record: the TLV record 7629169 for each part, with the sender, the context and the action | `Core/BoostRecord.swift` (Rainbrook ADR 0023) | No 7629169 in lib. |
| L4. The Lightning address and LNURL steps: the well-known URL, the keysend answer, the LNURL-pay callback and the invoice answer | `Core/LightningAddress.swift` | No LNURL or Lightning address code in `ffi/src`. `value/src/lib.rs` only shortens an address. |
| L5. The payer: the sequence of the parts, the part outcome, the `BoostResult` counts and the limit record after each part | `Core/BoostPayer.swift` | No payment sequence in lib. |
| L6. The history: the history entry, the capacity of 200, the history file form and the history texts. L5 (musicindex-lib api task 036) gives the part result types and the retry payment. | `Core/BoostHistory.swift` | Only `boostRetryText`. |
| L7. The boost settings: the edit result of each text field and number field (Rainbrook ADR 0048 item 18), with the daily limit field, the default amount, the message and name lengths, the default app name, the minimum play time range and default, and the parse of an amount and of a play time | `Core/BoostSettings.swift` | Only `boostAmountRange`. |
| L8. The boost sheet: the route rows and their text, the routing fee preview and the sheet texts | `Core/BoostRoutes.swift`, `Core/BoostRoutingFee.swift`, `Core/BoostSheetText.swift` | `boostShares` gives the shares. No row text or fee preview. Musicindex ADR 0082 owns the look. |
| L9. The stored form of the override list: the read and the write, in JSON, with cases from the iPhone form | `Core/BoostOverride.swift` | No read or write of the override list. |
| L10. The value of an on-demand track: the request `GET /v1/feeds/{feed_guid}/tracks/{track_guid}?include=payment_routes` and the decode of `payment_routes` into a `RelayTrackPlay`. Task wallet-006 found this gap on 2026-12-13, at lib `c0f36ff`. | `Core/MusicIndexAPI.swift` (`valuePlay`), `BoostModel.swift` (`startOnDemandPlay`) | `onDemandPayload` and `payableDestination` are in `ffi/src/relay.rs`. No FFI function reads or decodes `payment_routes`. |

## The Slices

Each slice is one task file and one commit. Slice 4 has three parts, and each part is one task file and one commit. A slice starts only after the lib gaps in its row are in a gated lib
revision.

| Slice | Content | Lib gaps | Android platform part |
| --- | --- | --- | --- |
| 1 | The **Wallet** row of Settings and the Wallet screen: **Paste**, the summary and **Disconnect** (Rainbrook ADR 0048 items 12 and 24) | L1 | The secret store of ADR 0011 and the clipboard read |
| 2 | **Scan QR Code** | None | The camera and a QR decoder. CameraX with ZXing core, both Apache-2.0 (ADR 0002 R-FDROID-2). The slice 2 task file records the license check. |
| 3 | **Test Connection** and the keysend warning | L2 | An OkHttp WebSocket for the relay. OkHttp is in the app now. |
| 4, part 1 | The **Boosts** row and screen (Rainbrook ADR 0048 items 12, 26 and 27), and the Auto-boost screen with the daily limit (item 29, ADR 0039). No overrides group. | L7 | The settings store, the limit store and the clock |
| 4, part 2 | The overrides: the **Auto-boost** item of ⋯ on a release page, the override sheet and the group **Overrides**. The targets are a release and a station, as in lib `BoostOverrideTarget`. | L9 | The override store, which keeps the bytes of the L9 form |
| 4, part 3 | The trigger, the pairing and the heart in the player, and the daily song record file | L7 | The relay value feed: the app reads the relay value events with `decodeLiveValue` and `decodeMetadataSnapshot` of lib. Also the song record file, the clock and the play events. |
| 5 | The boost sheet, the manual boost, the auto-boost payment and the group **Last boost** of the Boosts screen | L3, L4, L5, L8 | The NWC pay requests over the slice 3 socket, and the HTTPS calls of L4 through OkHttp |
| 6 | The history, **Retry** and the row **Boost history** of the Boosts screen | L6 | The history file and the history screen |

## Open Points

1. The lib tasks for L1 to L10. The orchestrator sends them to `lib`. Kotlin copies no Swift rule while it waits.

## Choices

- Orchestrator choice, 2026-12-12: slice 2 uses CameraX with ZXing core.
- Orchestrator choice, 2026-12-12: slice 4 has three parts: the settings, the overrides and the player. The group
  **Last boost** goes to slice 5, and the row **Boost history** goes to slice 6.
- Orchestrator choice, 2026-12-12: lib owns the stored form of the override list (L9). Part 2 of slice 4 starts when
  L9 is in a gated lib revision.
- Orchestrator choice, 2026-12-12: part 2 of slice 4 uses the release target and the station target of lib. The
  orchestrator asks the rainbrook session about the four targets of Rainbrook ADR 0048 item 29. Each change comes
  through lib.
- Orchestrator choice, 2026-12-12: the relay value feed is a platform part of the app, in part 3 of slice 4.
- Orchestrator choice, 2026-12-13: each count text uses the count text function of lib L8, for example "5,000
  sats" and "1 sat". The change occurs when L8 is in a gated lib revision. The daily limit choices show "5000 sats"
  and "10000 sats" now.
