package org.rainbrook.rainbrook.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.MainActivity
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.wallet.WalletError
import org.rainbrook.rainbrook.wallet.WalletLink
import org.rainbrook.rainbrook.wallet.WalletLinkActivity
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.NwcException
import uniffi.musicindex_ffi.NwcWalletSummary
import uniffi.musicindex_ffi.nwcStorageFailureText
import uniffi.musicindex_ffi.parseNwcUri

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class WalletLinkDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun eachStepShowsItsTextAndButtons() {
        val wallet = NwcWalletSummary("relay.example", "f9308a01", null)
        var link by mutableStateOf<WalletLink>(WalletLink.Connect(wallet))
        val events = mutableListOf<Any>()
        compose.setContent { WalletLinkDialog(link, { events += it }, { events += "close" }) }
        compose.onNodeWithText("Connect this wallet?").assertExists()
        compose.onNodeWithText("A link asks to connect this wallet. Relay: relay.example. Wallet: f9308a01…").assertExists()
        compose.onNodeWithText("Connect").performClick()
        compose.onNodeWithText("Cancel").performClick()
        val replace = WalletLink.Replace(wallet)
        link = replace
        compose.onNodeWithText("Replace the connected wallet?").assertExists()
        compose.onNodeWithText("Rainbrook deletes the connection to the wallet f9308a01… on relay.example. " +
            "To connect it again, you need its connection text.").assertExists()
        compose.onNodeWithText("Replace").performClick()
        link = WalletLink.Connected
        compose.onNodeWithText("Wallet connected").assertExists()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText("OK").performClick()
        link = WalletLink.NotConnected(WalletError.Storage)
        compose.onNodeWithText("The wallet is not connected").assertExists()
        compose.onNodeWithText(nwcStorageFailureText("en")).assertExists()
        val error = assertThrows(NwcException::class.java) { parseNwcUri("nostr+walletconnect://abc") }
        link = WalletLink.NotConnected(WalletError.Connection(error))
        compose.onNodeWithText("This is not a wallet connection link.").assertExists()
        compose.onNodeWithText("The wallet is not connected").assertDoesNotExist()
        assertEquals(listOf(WalletLink.Connect(wallet), "close", replace, "close"), events)
    }

    // ADR 0011 R-WALLET-2 item 2: Android keeps the start intent of MainActivity in its records.
    @Test fun theLinkGoesToTheAppInMemoryAndNotToTheMainActivity() {
        val text = "nostr+walletconnect://key?secret=5"
        val activity = Robolectric.buildActivity(WalletLinkActivity::class.java,
            Intent(Intent.ACTION_VIEW, Uri.parse(text))).create().get()
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertNull(started.data)
        assertNull(started.extras)
        assertTrue(activity.isFinishing)
        assertEquals(text, (activity.application as RainbrookApplication).walletLink.value)
    }
}
