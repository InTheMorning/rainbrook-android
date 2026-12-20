package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.wallet.TestWalletKeys
import org.rainbrook.rainbrook.wallet.WalletModel
import org.rainbrook.rainbrook.wallet.WalletSecretStore
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.AutoBoostHeart

// With no wallet, a tap on the player heart or the mini player Boost button opens the wallet screen in Settings, and
// not the boost sheet (operator request of 2026-12-20, task boost-wallet-001).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoostWalletTapTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()

    private var nav by mutableStateOf(NavState())
    private var sheets = 0

    private fun show(walletConnected: Boolean, control: @Composable (onBoost: () -> Unit) -> Unit) {
        val wallet = WalletModel(WalletSecretStore(temporary.root, TestWalletKeys()), CoroutineScope(Dispatchers.Unconfined))
        nav = NavState().openPlayer()
        compose.setContent {
            MaterialTheme {
                val onBoost = { nav = nav.afterBoostTap(walletConnected) { sheets++ } }
                if (nav.playerOpen) control(onBoost)
                else if (nav.selected == Destination.Settings && nav.stacks.getValue(Destination.Settings).last() == Page.Wallet)
                    WalletScreen(wallet) {}
            }
        }
    }

    private fun assertWalletScreen() {
        compose.onNodeWithText("Paste").assertExists()
        assertFalse(nav.playerOpen)
        assertEquals(listOf(Page.Root(Destination.Settings), Page.Wallet), nav.stacks.getValue(Destination.Settings))
        assertEquals(0, sheets)
    }

    @Test fun heartTapWithNoWalletOpensTheWalletScreen() {
        show(walletConnected = false) { AutoBoostHeartView(AutoBoostHeart(0.0, null, "Auto-boost"), false, onBoost = it) }
        compose.onNodeWithContentDescription("Boost").assertIsEnabled().performClick()
        assertWalletScreen()
    }

    @Test fun miniBoostTapWithNoWalletOpensTheWalletScreen() {
        show(walletConnected = false) { MiniBoostButton(false, false, it) }
        compose.onNodeWithContentDescription("Boost").assertIsEnabled().performClick()
        assertWalletScreen()
    }

    @Test fun heartWithAWalletAndNoTargetIsNotActive() {
        show(walletConnected = true) { AutoBoostHeartView(AutoBoostHeart(0.0, null, "Auto-boost"), true, onBoost = it) }
        compose.onNodeWithContentDescription("Boost").assertIsNotEnabled().performClick()
        assertEquals(NavState().openPlayer(), nav)
        assertEquals(0, sheets)
    }
}
