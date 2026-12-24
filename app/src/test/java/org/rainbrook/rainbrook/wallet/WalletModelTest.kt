package org.rainbrook.rainbrook.wallet

import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.*
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class WalletModelTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun uriCase(name: String): String {
        val cases = JSONObject(File(System.getProperty("musicindex.nwcCases")!!).readText()).getJSONArray("uris")
        return (0 until cases.length()).map(cases::getJSONObject).single { it.getString("name") == name }.getString("uri")
    }
    private fun validUri() = uriCase("one relay, uppercase key and secret")

    @Test fun validPasteStoresTheCanonicalUriAndBindingSummary() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        model.connect(validUri()).join()
        val canonical = parseNwcUri(validUri()).uri
        assertEquals(canonical, store.read().uri)
        assertEquals(nwcWalletSummary(canonical), model.state.value.summary)
        assertEquals(R.string.wallet_connected, model.state.value.rowValue)
        assertFalse(model.state.value.busy)
        assertNull(model.state.value.error)
    }

    @Test fun incorrectPasteKeepsTheWalletAndUsesBindingErrorText() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        model.connect(validUri()).join()
        val before = model.state.value.summary
        val canonical = store.read().uri
        val invalid = uriCase("https scheme")
        val error = assertThrows(NwcException::class.java) { parseNwcUri(invalid) }
        model.connect(invalid).join()
        assertEquals(canonical, store.read().uri)
        assertEquals(before, model.state.value.summary)
        val code = model.state.value.error as WalletError.Connection
        assertEquals(error::class, code.error::class)
        assertEquals(nwcErrorText(error, "en"), code.text("en"))
        assertTrue(code.text("fr").isNotEmpty())
        val secret = invalid.substringAfter("secret=").substringBefore('&')
        assertFalse(model.state.value.toString().lowercase().contains(secret.lowercase()))
        assertFalse(model.state.value.toString().contains(invalid))
    }

    @Test fun validScanUsesThePasteConnectStepAndAcceptsBeforeStorage() = runTest {
        val pasteStore = WalletSecretStore(temporary.newFolder(), TestWalletKeys())
        val scanStore = WalletSecretStore(temporary.newFolder(), TestWalletKeys())
        val dispatcher = StandardTestDispatcher(testScheduler)
        val paste = WalletModel(pasteStore, this, dispatcher)
        val scan = WalletModel(scanStore, this, dispatcher)
        paste.connect(validUri()).join()
        var accepted = false
        assertTrue(scan.connectScanned(validUri()) {
            assertNull(scanStore.read().uri)
            accepted = true
        }.await())
        assertTrue(accepted)
        assertEquals(paste.state.value, scan.state.value)
        assertEquals(pasteStore.read().uri, scanStore.read().uri)
    }

    @Test fun invalidScanKeepsTheWalletAndShowsOnlyTheScannerText() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        model.connect(validUri()).join()
        val before = model.state.value
        val uri = store.read().uri
        val invalid = uriCase("https scheme")
        assertFalse(model.connectScanned(invalid) { fail("Invalid text must not close the scanner.") }.await())
        assertEquals(before.copy(scanError = WalletError.Scan), model.state.value)
        assertEquals(nwcNotAWalletConnectionText("en"), model.state.value.scanError?.text("en"))
        assertEquals(uri, store.read().uri)
        assertFalse(model.state.value.toString().contains(invalid))
        model.clearScanError()
        assertEquals(before, model.state.value)
        assertTrue(model.connectScanned(validUri()).await())
        assertEquals(before, model.state.value)
    }

    @Test fun scanStorageFailureStillAcceptsTheUriAndMatchesPaste() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val paste = WalletModel(FailedSecrets(), this, dispatcher)
        val scan = WalletModel(FailedSecrets(), this, dispatcher)
        paste.connect(validUri()).join()
        var accepted = false
        assertTrue(scan.connectScanned(validUri()) { accepted = true }.await())
        assertTrue(accepted)
        assertEquals(paste.state.value, scan.state.value)
    }

    @Test fun summaryIncludesTheOptionalAddress() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        val uri = uriCase("lud16 and two relays")
        model.connect(uri).join()
        assertEquals(nwcWalletSummary(uri), model.state.value.summary)
        assertEquals("user@example.com", model.state.value.summary!!.lud16)
    }

    @Test fun loadRestoresTheSummary() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        store.write(parseNwcUri(validUri()).uri)
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        model.load().join()
        assertEquals(nwcWalletSummary(validUri()), model.state.value.summary)
    }

    @Test fun failedReadShowsTheStorageTextAndNoWallet() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        store.write(parseNwcUri(validUri()).uri)
        store.file.writeBytes(byteArrayOf(0))
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        model.load().join()
        assertNull(model.state.value.summary)
        assertEquals(WalletError.Storage, model.state.value.error)
        assertEquals(nwcStorageFailureText("en"), model.state.value.error?.text("en"))
        assertEquals(R.string.wallet_not_connected, model.state.value.rowValue)
    }

    @Test fun disconnectStaysRemovedAfterAnotherLoad() = runTest {
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        val model = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        model.connect(validUri()).join()
        model.disconnect().join()
        val restarted = WalletModel(store, this, StandardTestDispatcher(testScheduler))
        restarted.load().join()
        assertEquals(WalletState(busy = false), restarted.state.value)
    }

    private class FakeDriver : NwcSessionRunner {
        var calls = 0
        var cancelled = false
        var result: NwcTestResult = NwcTestResult.Success("My wallet", listOf("get_info"), NwcCipher.NIP44_V2)
        var waiting = false
        override suspend fun run(uri: String, session: NwcSession): NwcSessionEffect {
            calls++
            if (waiting) try { kotlinx.coroutines.awaitCancellation() } finally { cancelled = true }
            return NwcSessionEffect.TestFinished(result)
        }
    }

    @Test fun testSuccessUsesTheBindingTextsAndFailureKeepsTheWarning() = runTest {
        val driver = FakeDriver()
        val model = WalletModel(WalletSecretStore(temporary.root, TestWalletKeys()), this,
            StandardTestDispatcher(testScheduler), driver)
        model.connect(validUri()).join()
        model.test().join()
        val success = driver.result as NwcTestResult.Success
        assertEquals(nwcConnectedText(success.alias, success.methods.size.toUInt(), "en"), model.state.value.testResult?.text("en"))
        val warning = nwcKeysendWarning(success.methods, "en")
        assertNotNull(warning)
        assertEquals(warning, model.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
        driver.result = NwcTestResult.Failure(NwcTestFailure.Timeout)
        model.test().join()
        assertEquals(nwcTestFailureText(NwcTestFailure.Timeout, "en"), model.state.value.testResult?.text("en"))
        assertEquals(warning, model.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
        assertFalse(model.state.value.testing)
        driver.result = NwcTestResult.Success(null, listOf("get_info", "pay_keysend"), NwcCipher.NIP44_V2)
        model.test().join()
        assertNull(model.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
    }

    @Test fun testDoesNotStartWithoutAWalletOrDuringAnotherTestAndDisconnectCancels() = runTest {
        val driver = FakeDriver().apply { waiting = true }
        val model = WalletModel(WalletSecretStore(temporary.root, TestWalletKeys()), this,
            StandardTestDispatcher(testScheduler), driver)
        model.test().join()
        assertEquals(0, driver.calls)
        model.connect(validUri()).join()
        val running = model.test()
        runCurrent()
        assertTrue(model.state.value.testing)
        model.test().join()
        assertEquals(1, driver.calls)
        model.disconnect().join()
        running.join()
        assertTrue(driver.cancelled)
        assertFalse(model.state.value.testing)
        assertNull(model.state.value.testResult?.text("en"))
        assertNull(model.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
    }

    @Test fun loadConnectScanAndDisconnectClearBothTexts() = runTest {
        val driver = FakeDriver()
        val model = WalletModel(WalletSecretStore(temporary.root, TestWalletKeys()), this,
            StandardTestDispatcher(testScheduler), driver)
        model.connect(validUri()).join()
        repeat(4) { operation ->
            model.test().join()
            assertNotNull(model.state.value.testResult?.text("en"))
            assertNotNull(model.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
            when (operation) {
                0 -> model.load().join()
                1 -> model.connect(validUri()).join()
                2 -> model.connectScanned(validUri()).await()
                3 -> model.disconnect().join()
            }
            assertNull(model.state.value.testResult?.text("en"))
            assertNull(model.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
        }
    }

    @Test fun aNewConnectionCancelsAnEarlierTest() = runTest {
        val driver = FakeDriver().apply { waiting = true }
        val model = WalletModel(WalletSecretStore(temporary.root, TestWalletKeys()), this,
            StandardTestDispatcher(testScheduler), driver)
        model.connect(validUri()).join()
        val running = model.test()
        runCurrent()
        model.connect(validUri()).join()
        running.join()
        assertTrue(driver.cancelled)
        assertNull(model.state.value.testResult?.text("en"))
        assertFalse(model.state.value.testing)
    }

    private class FailedSecrets : WalletSecrets {
        override fun read(): WalletRead = error("read")
        override fun write(uri: String): Unit = error("write")
        override fun delete(): Unit = error("delete")
    }

    @Test fun writeFailureShowsOnlyTheStorageText() = runTest {
        val model = WalletModel(FailedSecrets(), this, StandardTestDispatcher(testScheduler))
        model.connect(validUri()).join()
        assertEquals(WalletState(error = WalletError.Storage, busy = false), model.state.value)
    }

    @Test fun deleteFailureKeepsTheSummaryAndShowsTheStorageText() = runTest {
        val secrets = object : WalletSecrets {
            override fun read() = WalletRead(parseNwcUri(validUri()).uri)
            override fun write(uri: String) = Unit
            override fun delete(): Unit = error("delete")
        }
        val model = WalletModel(secrets, this, StandardTestDispatcher(testScheduler))
        model.load().join()
        val summary = model.state.value.summary
        model.disconnect().join()
        assertEquals(summary, model.state.value.summary)
        assertEquals(WalletError.Storage, model.state.value.error)
        assertEquals(nwcStorageFailureText("en"), model.state.value.error?.text("en"))
    }

    @Test fun unexpectedReadFailureDoesNotStopTheModel() = runTest {
        val model = WalletModel(FailedSecrets(), this, StandardTestDispatcher(testScheduler))
        model.load().join()
        assertEquals(WalletState(error = WalletError.Storage, busy = false), model.state.value)
    }

    @Test fun walletStackIsSaved() {
        val nav = NavState().select(Destination.Settings).state.push(Page.Wallet)
        assertEquals(nav, NavState.decode(nav.encode()))
        assertEquals(Page.Root(Destination.Settings), nav.back().state.stacks.getValue(Destination.Settings).last())
    }

    @Test fun walletHasNoKotlinUriOrSummaryRules() {
        val folder = File("src/main/java/org/rainbrook/rainbrook/wallet")
        assertTrue(folder.isDirectory)
        folder.walkTopDown().filter { it.extension == "kt" }.forEach {
            assertFalse(it.name, Regex("substring|take\\(8\\)|startsWith\\(\"nostr").containsMatchIn(it.readText()))
        }
    }
}
