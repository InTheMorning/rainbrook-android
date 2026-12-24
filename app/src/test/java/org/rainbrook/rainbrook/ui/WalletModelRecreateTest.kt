package org.rainbrook.rainbrook.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.wallet.NwcSessionRunner
import org.rainbrook.rainbrook.wallet.TestWalletKeys
import org.rainbrook.rainbrook.wallet.WalletModel
import org.rainbrook.rainbrook.wallet.WalletSecretStore
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.rainbrook.rainbrook.wallet.text
import uniffi.musicindex_ffi.NwcCipher
import uniffi.musicindex_ffi.NwcSession
import uniffi.musicindex_ffi.NwcSessionEffect
import uniffi.musicindex_ffi.NwcTestResult
import uniffi.musicindex_ffi.nwcConnectedText
import uniffi.musicindex_ffi.nwcKeysendWarning
import java.io.File

// A configuration change, such as a rotation or a theme change, makes the activity again. The wallet model, its
// test text, its warning and a running test must stay.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WalletModelRecreateTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun validUri(): String {
        val cases = JSONObject(File(System.getProperty("musicindex.nwcCases")!!).readText()).getJSONArray("uris")
        return (0 until cases.length()).map(cases::getJSONObject)
            .single { it.getString("name") == "one relay, uppercase key and secret" }.getString("uri")
    }

    private class GatedDriver : NwcSessionRunner {
        val result = NwcTestResult.Success("My wallet", listOf("get_info"), NwcCipher.NIP44_V2)
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        override suspend fun run(uri: String, session: NwcSession): NwcSessionEffect {
            calls++
            gate.await()
            return NwcSessionEffect.TestFinished(result)
        }
    }

    @Test fun recreateKeepsTheModelTheRunningTestAndTheTestText() {
        val driver = GatedDriver()
        val store = WalletSecretStore(temporary.root, TestWalletKeys())
        var created = 0
        var model: WalletModel? = null
        fun content(activity: ComponentActivity) {
            activity.setContent {
                model = walletModel { created++; WalletModel(store, dispatcher = Dispatchers.Unconfined, driver = driver) }
            }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        content(controller.get())
        val first = model!!
        runBlocking { first.connect(validUri()).join() }
        first.test()
        assertTrue(first.state.value.testing)

        controller.recreate()
        content(controller.get())
        assertSame(first, model)
        assertTrue(first.state.value.testing)

        driver.gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        val text = nwcConnectedText(driver.result.alias, driver.result.methods.size.toUInt(), "en")
        assertEquals(text, first.state.value.testResult?.text("en"))
        assertEquals(nwcKeysendWarning(driver.result.methods, "en"), first.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })

        controller.recreate()
        content(controller.get())
        assertSame(first, model)
        assertEquals(text, first.state.value.testResult?.text("en"))
        assertEquals(nwcKeysendWarning(driver.result.methods, "en"), first.state.value.testedMethods?.let { nwcKeysendWarning(it, "en") })
        assertEquals(1, created)
        assertEquals(1, driver.calls)
        controller.closeComposeActivity()
    }
}
