# Task boost-wallet-001: A Boost Tap With No Wallet Opens The Wallet Screen

Date: 2026-12-20. Source: the orchestrator session. Operator words: "grey-out boost button when wallet is not set up
should open the wallet setup page". The same task goes to Rainbrook for iPhone.

Operator choice, 2026-12-20: with no wallet connected, the player heart and the mini player **Boost** button are gray
but active. A tap opens the wallet screen of Settings, not the boost sheet. This changes Rainbrook ADR 0047 §The heart
item 6 and Rainbrook ADR 0048 item 2. Those records are in the Rainbrook repository, and that session changes them.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Navigation state | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `openWallet` closes the player, selects Settings and pushes `Page.Wallet` one time. |
| Player heart | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AutoBoostHeart.kt | `boostTapActive` and `afterBoostTap` give the rule of the two controls. |
| Mini player Boost button | extend | app/src/main/java/org/rainbrook/rainbrook/ui/MiniPlayer.kt | `MiniBoostButton` gets the wallet state and the target state. |
| Wallet screen | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | `WalletScreen` is the screen that the Settings root opens. |

## Design

The "no wallet" state is `WalletState.summary == null` of the app. It does not come from the lib, so the lib does not
change.

1. With no wallet, the heart and the mini player **Boost** button are gray and active. A tap calls
   `NavState.openWallet`: the player closes, Settings is selected, and `Page.Wallet` is on top of the Settings stack.
   If the wallet screen is on top of the stack, `openWallet` does not push it again.
2. With a wallet and no manual target, the two controls are gray and not active, as before.
3. With a wallet and a manual target, a tap opens the boost sheet, as before.
4. TalkBack reads the label "Boost". With no wallet, the state description ends with "Set up a wallet to boost". The
   Rainbrook session had not committed its words on 2026-12-20. If its words are different, change this text to
   agree with them.

## Acceptance Criteria

Mechanical:

1. With no wallet, a tap on the heart or on the mini player **Boost** button shows the wallet screen. The player is
   closed, the Settings stack ends with `Page.Wallet`, and no sheet opens. Tests:
   `BoostWalletTapTest.heartTapWithNoWalletOpensTheWalletScreen` and
   `BoostWalletTapTest.miniBoostTapWithNoWalletOpensTheWalletScreen`.
2. With a wallet and no manual target, the heart is not active, and a tap changes nothing. Tests:
   `BoostWalletTapTest.heartWithAWalletAndNoTargetIsNotActive` and
   `ManualBoostSemanticsTest.buttonsAreActiveWithNoWalletOrWithAManualTarget`.
3. With no wallet, the state description of each control ends with "Set up a wallet to boost". Test:
   `ManualBoostSemanticsTest.buttonsAreActiveWithNoWalletOrWithAManualTarget`.
4. `openWallet` keeps the other stacks and pushes the wallet screen one time. Test:
   `NavStateTest.openWalletClosesThePlayerAndPushesTheWalletOneTimeOnTheSettingsStack`.

Visual:

1. With no wallet, the player heart and the mini player **Boost** button are gray.
2. After a tap on the gray heart, the wallet screen of Settings shows.
