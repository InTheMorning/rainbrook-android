package org.rainbrook.rainbrook.ui

import android.content.Context
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.node.NodeCenter
import org.rainbrook.rainbrook.node.NodeSettingsModel
import org.rainbrook.rainbrook.node.NodeStore
import org.rainbrook.rainbrook.node.NodeValues
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.MemorySavedFilterValues
import org.rainbrook.rainbrook.search.SavedFilterEditor
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.wallet.WalletState
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.defaultNode
import uniffi.musicindex_ffi.savedFilterCheck
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import uniffi.musicindex_ffi.liveStatement

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp")
class SettingsCorrectionsUiTest {
    @get:Rule val compose = createComposeRule()
    private val models = ViewModelStore()
    private val invalidFilter = "foo:bar -kind:nonsense"

    @After fun closeModels() { compose.runOnUiThread { models.clear() } }

    @Test fun nodeErrorPrecedesTheAddressInTheSemanticsTree() {
        val store = NodeStore(object : NodeValues {
            override fun read(key: String): String? = null
            override fun write(values: Map<String, String?>) = Unit
        })
        val model = NodeSettingsModel(NodeCenter(store, HttpUrlConnectionTransport(), Dispatchers.Main) { 0 })
        models.put("node", model)
        compose.setContent { MaterialTheme { NodeSettingsScreen(model) {} } }
        val cases = mapOf(
            "ftp://node.example" to "The address is not valid: use the https or http scheme.",
            "https://node.example?query" to "The address is not valid: the base has an invalid form.",
            "http://node.example" to "The address is not valid: use a private IP address with http.",
        )
        for ((address, text) in cases) {
            compose.onNodeWithTag("nodeAddress").performTextReplacement(address)
            compose.onNodeWithTag("nodeSave").performClick()
            compose.onNodeWithTag("nodeResult").assertTextEquals(text)
        }
        val root = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val tags = root.tags().toList()
        assertTrue(tags.indexOf("nodeResult") in 0 until tags.indexOf("nodeAddress"))
    }

    @Test fun invalidSavedFilterShowsTheBindingErrors() {
        val store = SavedFilterStore(MemorySavedFilterValues(invalidFilter))
        val editor = SavedFilterEditor(store)
        compose.setContent { MaterialTheme { SavedFilterScreen(editor) {} } }
        val errors = savedFilterCheck(invalidFilter, "en").errors
        assertTrue(errors.isNotEmpty())
        errors.forEach { compose.onNodeWithText(it).assertExists() }
    }

    @Test fun publicPlaylistsSwitchFollowsSavedTextAndPersistsItsValue() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val filter = SavedFilterStore.create(context)
        val editor = SavedFilterEditor(filter)
        compose.setContent { MaterialTheme { SavedFilterScreen(editor) {} } }
        val label = "Apply to public playlists"
        val switch = compose.onNodeWithText(label)
        val field = compose.onNode(hasSetTextAction())
        switch.assertDoesNotExist()

        field.performTextReplacement("-artist:Ada")
        switch.assertDoesNotExist()
        field.performImeAction()
        switch.assertIsOn()
        switch.performClick()
        switch.assertIsOff()
        assertFalse(SavedFilterStore.create(context).publicPlaylists.value)

        field.performTextReplacement("")
        field.performImeAction()
        switch.assertDoesNotExist()
    }

    @Test fun settingsShowsTheInvalidSavedText() {
        compose.setContent {
            MaterialTheme {
                SettingsRoot(rememberLazyListState(), invalidFilter, WalletState(), false,
                    downloadWhatYouAdd = false, onLibrary = {}, onBoosts = {}, onPlayback = {}, onWallet = {},
                    onSavedFilter = {}, nodeAddress = defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {})
            }
        }
        compose.onNodeWithText(invalidFilter).assertExists()
    }

    @Test fun theLiveStatementShowsWithEachValueOfTheExplicitSetting() {
        var showExplicit by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                SettingsRoot(rememberLazyListState(), "", WalletState(), false,
                    downloadWhatYouAdd = false, onLibrary = {}, onBoosts = {}, onPlayback = {}, onWallet = {},
                    onSavedFilter = {}, nodeAddress = defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {},
                    showExplicit = showExplicit, onShowExplicit = { showExplicit = it })
            }
        }
        compose.onNodeWithText(liveStatement("en")).assertExists()
        compose.onNodeWithText("Show explicit content").performClick()
        compose.runOnIdle { assertTrue(showExplicit) }
        compose.onNodeWithText(liveStatement("en")).assertExists()
    }

    private fun SemanticsNode.tags(): Sequence<String> = sequence {
        config.getOrNull(SemanticsProperties.TestTag)?.let { yield(it) }
        for (child in children) yieldAll(child.tags())
    }
}
