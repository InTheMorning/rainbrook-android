# Task wallet-012: The Wallet Connection Link

Date: 2026-12-25. The owners are these items:

- Rainbrook ADR 0007 §Connection link owns the rules of the questions.
- musicindex ADR 0123 R-NWC-2: the binding reads and checks the connection text.
- [ADR 0011](../adr/0011-the-wallet-connection-is-encrypted-with-a-keystore-key.md) owns the storage of the secret.

Operator choice, 2026-12-25, relayed by the orchestrator session: a sub-wallet must work in Rainbrook. The
Rainbrook session gave the English texts of the questions.

## Terms

- A **connection link** is a link with the scheme `nostr+walletconnect`. It has the same text as the QR code of a
  wallet. It is an established NIP-47 form.
- A **sub-wallet** is an isolated connection of Alby Hub with its own balance. It is an established Alby term.

## Goal

1. A connection link opens Rainbrook and asks a question before the app stores the connection.
2. When a different wallet is connected, a second question asks before the app replaces it.
3. A sub-wallet pays keysend recipients and lightning address recipients.

**Paste** and **Scan QR Code** exist and do not change. They show only while no wallet is connected.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Wallet model | extend | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletModel.kt | It owns the connect step and the lock. Add the question state. |
| Link entry | new | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletLinkActivity.kt | Searched `MainActivity.kt`. Android keeps the start intent of its task, thus the secret must not go there. |
| App frame | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | It makes the wallet model of the activity. |
| Link questions | new | app/src/main/java/org/rainbrook/rainbrook/ui/WalletLinkDialog.kt | Searched `ui/SettingsScreens.kt`, `ui/ReportContent.kt` and `ui/BoostSheet.kt`. Each has a question of one step for its own action. |
| Link steps | new | app/src/main/java/org/rainbrook/rainbrook/wallet/WalletLink.kt | Searched `wallet/` and `ui/`. `WalletState` holds the connected wallet, not a question. |

## Design

1. The steps are the question to connect, the question to replace, and the result.
2. The question to replace shows only when the stored connection is different.
3. A second link has no effect while a question is open.
4. No step holds the connection text. The model keeps it in memory until the answer.
5. `WalletLinkActivity` receives the link, gives it to the app in memory and closes. On the emulator, a link that
   started `MainActivity` stayed with its secret in the system record of the task (ADR 0011 R-WALLET-2 item 2).

## Acceptance Criteria

Mechanical, in `WalletLinkTest`, `WalletLinkDialogTest` and `BoostPayerRunnerTest`:

1. A link stores nothing before the answer. A different wallet needs the second answer.
2. **Cancel** at each question keeps the stored wallet.
3. A second tap on **Connect** does not accept **Replace**.
4. A second link does not change an open question.
5. An incorrect link gives the error of the binding and keeps the wallet.
6. The intent to `MainActivity` does not have the link. The manifest opens the app for the scheme.
7. With the method list of a sub-wallet, the binding makes a keysend request and an invoice request.
8. A refusal of the wallet keeps its code and its text in the payment part.
9. If the app cannot read the stored connection, a link stores nothing and shows the error.

Visual:

1. A tap on a link in a browser shows the first question above the current screen.
2. The operator connects a sub-wallet and sends a boost with keysend recipients and lightning address recipients.
   An agent cannot do this check, because it needs a wallet with sats.

## Operator Choice

2026-12-25, an orchestrator default: an incorrect link shows "This is not a wallet connection link." with the error of
the binding. The text is also true when a different wallet stays connected. A storage failure shows "The wallet is not
connected".

## Open Points

1. The app shows the wallet texts of the binding for `INSUFFICIENT_BALANCE` and `QUOTA_EXCEEDED`. musicindex-lib
   `6a35d6b` has clearer texts. The app gets them with the next binding revision.
2. The French texts are drafts.
3. The shown words need glossary rows (musicindex ADR 0087 R-WORD-13). The orchestrator session gets the list.
4. If the phone turns while a question is open above the **Information** sheet, the sheet then covers the question.
   The question stays open and shows again when the sheet closes. The app stores nothing before the answer.
