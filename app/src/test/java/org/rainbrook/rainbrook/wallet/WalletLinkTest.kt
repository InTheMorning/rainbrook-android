package org.rainbrook.rainbrook.wallet

import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WalletLinkTest {
    @get:Rule val temporary = TemporaryFolder()
    // The keys 3G and 2G are valid points. The secrets are test values.
    private val first = link("f9308a019258c31049344f85f89d5229b531c845836f99b08601f113bce036f9", "one.example", '5')
    private val second = link("c6047f9441ed7d6d3045406e95c07cd85c778e4b8cef3ca7abac09b95c709ee5", "two.example", '7')

    private fun link(key: String, host: String, secret: Char) =
        "nostr+walletconnect://$key?relay=wss://$host&secret=" + "0".repeat(63) + secret

    private fun store() = WalletSecretStore(temporary.newFolder(), TestWalletKeys())
    private fun TestScope.model(secrets: WalletSecrets) =
        WalletModel(secrets, this, StandardTestDispatcher(testScheduler))

    @Test fun aLinkAsksBeforeTheAppStoresTheConnection() = runTest {
        val store = store()
        val model = model(store)
        model.openLink(first).join()
        assertEquals(WalletLink.Connect(nwcWalletSummary(first)), model.link.value)
        assertNull(store.read().uri)
        assertFalse(model.link.value.toString().contains("0".repeat(63)))
        model.acceptLink(model.link.value!!).join()
        assertEquals(WalletLink.Connected, model.link.value)
        assertEquals(parseNwcUri(first).uri, store.read().uri)
        assertEquals(nwcWalletSummary(first), model.state.value.summary)
    }

    @Test fun aDifferentWalletNeedsASecondAnswer() = runTest {
        val store = store()
        val model = model(store)
        model.connect(first).join()
        model.openLink(second).join()
        val question = model.link.value!!
        model.acceptLink(question).join()
        assertEquals(WalletLink.Replace(nwcWalletSummary(first)), model.link.value)
        assertEquals(parseNwcUri(first).uri, store.read().uri)
        // A second tap on Connect does not accept Replace.
        model.acceptLink(question).join()
        assertEquals(parseNwcUri(first).uri, store.read().uri)
        model.acceptLink(model.link.value!!).join()
        assertEquals(WalletLink.Connected, model.link.value)
        assertEquals(parseNwcUri(second).uri, store.read().uri)
        assertEquals(nwcWalletSummary(second), model.state.value.summary)
    }

    @Test fun theStoredWalletNeedsNoSecondAnswer() = runTest {
        val model = model(store())
        model.connect(first).join()
        model.openLink(first).join()
        model.acceptLink(model.link.value!!).join()
        assertEquals(WalletLink.Connected, model.link.value)
    }

    @Test fun cancelKeepsTheStoredWalletAtEachQuestion() = runTest {
        val store = store()
        val model = model(store)
        model.connect(first).join()
        repeat(2) { answers ->
            model.openLink(second).join()
            val question = model.link.value!!
            if (answers == 1) model.acceptLink(question).join()
            model.closeLink().join()
            assertNull(model.link.value)
            model.acceptLink(question).join()
            assertNull(model.link.value)
            assertEquals(parseNwcUri(first).uri, store.read().uri)
        }
    }

    @Test fun aSecondLinkDoesNotChangeAnOpenQuestion() = runTest {
        val store = store()
        val model = model(store)
        model.openLink(first).join()
        val question = model.link.value!!
        model.openLink(second).join()
        model.openLink("nostr+walletconnect://bad").join()
        assertSame(question, model.link.value)
        model.acceptLink(question).join()
        assertEquals(parseNwcUri(first).uri, store.read().uri)
    }

    @Test fun anIncorrectLinkShowsTheParseErrorAndKeepsTheWallet() = runTest {
        val store = store()
        val model = model(store)
        model.connect(first).join()
        val bad = first.substringBefore("&secret")
        val error = assertThrows(NwcException::class.java) { parseNwcUri(bad) }
        model.openLink(bad).join()
        val result = model.link.value as WalletLink.NotConnected
        assertEquals(nwcErrorText(error, "en"), result.error.text("en"))
        assertEquals(parseNwcUri(first).uri, store.read().uri)
        assertNull(model.state.value.error)
    }

    @Test fun aStorageFailureIsNotShownAsConnected() = runTest {
        val model = model(object : WalletSecrets {
            override fun read() = WalletRead(null)
            override fun write(uri: String): Unit = error("write")
            override fun delete() = Unit
        })
        model.openLink(first).join()
        model.acceptLink(model.link.value!!).join()
        assertEquals(WalletLink.NotConnected(WalletError.Storage), model.link.value)
    }

    // Rainbrook ADR 0007 §Connection link item 4.
    @Test fun anUnreadableStoredConnectionStoresNothing() = runTest {
        var written = false
        val model = model(object : WalletSecrets {
            override fun read() = WalletRead(failed = true)
            override fun write(uri: String) { written = true }
            override fun delete() = Unit
        })
        model.openLink(first).join()
        model.acceptLink(model.link.value!!).join()
        assertEquals(WalletLink.NotConnected(WalletError.Storage), model.link.value)
        assertFalse(written)
    }

    @Test fun theManifestOpensTheAppForAWalletLink() {
        val context = RuntimeEnvironment.getApplication()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(first)).addCategory(Intent.CATEGORY_BROWSABLE)
        val found = context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name }
        assertEquals(listOf(WalletLinkActivity::class.java.name), found)
    }

    /** Alby Hub lists these methods for a sub-wallet that can pay (`GetPermittedMethods`). */
    @Test fun aSubWalletCanPayKeysendAndInvoices() {
        val info = NwcWalletInfo(listOf("pay_invoice", "pay_keysend", "multi_pay_invoice", "multi_pay_keysend",
            "get_balance", "get_info", "make_invoice", "lookup_invoice", "list_transactions", "notifications"),
            NwcCipher.NIP44_V2)
        assertNull(nwcKeysendWarning(info.methods, "en"))
        listOf(NwcRequest.PayKeysend(21_000uL, "02" + "ab".repeat(32), emptyList()), NwcRequest.PayInvoice("lnbc1"))
            .forEach { assertTrue(nwcRequestEvent(first, info, it, 1uL).eventJson.isNotEmpty()) }
    }
}
