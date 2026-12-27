package org.rainbrook.rainbrook.ui

import android.content.Context
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.about.AboutRows
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.boost.FakeLimit
import org.rainbrook.rainbrook.boost.FakeOverrides
import org.rainbrook.rainbrook.boost.FakeSettings
import org.rainbrook.rainbrook.boost.LimitChoice
import org.rainbrook.rainbrook.node.NodeCenter
import org.rainbrook.rainbrook.node.NodeSettingsModel
import org.rainbrook.rainbrook.node.NodeStore
import org.rainbrook.rainbrook.node.NodeValues
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.MemorySavedFilterValues
import org.rainbrook.rainbrook.search.SavedFilterEditor
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.wallet.WalletState
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.BoostOverride
import uniffi.musicindex_ffi.BoostOverrideChoice
import uniffi.musicindex_ffi.BoostOverrideTarget
import uniffi.musicindex_ffi.QueueEndAction
import uniffi.musicindex_ffi.contentConcernLabel
import uniffi.musicindex_ffi.defaultNode
import uniffi.musicindex_ffi.queueEndActionLabel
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

    @Test fun playbackControlsKeepTheirRolesAndStates() {
        compose.setContent { RainbrookTheme { PlaybackSettingsScreen {} } }
        val chime = compose.onNode(hasText("Chime while connecting") and role(Role.Switch))
        chime.assertIsOn().assert(hasText("Plays a sound until the stream starts."))
        assertHeading("At end of queue")
        val selected = PlaybackCenter.endAction.value
        for (action in QueueEndAction.entries) {
            val row = compose.onNode(hasText(queueEndActionLabel(action, "en")) and role(Role.RadioButton))
            if (action == selected) row.assertIsSelected() else row.assertIsNotSelected()
        }
    }

    @Test fun autoBoostControlsKeepTheirRolesAndStatesInTheSheet() {
        val target = BoostOverride(BoostOverrideTarget.Station("station"), "Test Station", BoostOverrideChoice.Never)
        val model = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides(listOf(target)))
        models.put("boost", model)
        compose.setContent { RainbrookTheme { AutoBoostScreen(model, true, {}, inSheet = true) } }
        val state = model.state.value
        val switches = listOf(
            "Auto-boost" to state.isEnabled,
            "Once per song each day" to state.oncePerSongEachDay,
            "Stations and live items" to state.stationsAndLiveItems,
            "Episodes without songs" to state.episodesWithoutSongs,
            "Songs" to state.music,
            "Chapters" to state.chapter,
            "Show" to state.podcast,
            "Other blocks" to state.other,
        )
        switches.forEach { (label, checked) ->
            val row = compose.onNode(hasText(label) and role(Role.Switch))
            if (checked) row.assertIsOn() else row.assertIsOff()
        }
        val limitChoices = model.choices.map { boostSatsText(it, "en") to LimitChoice.Amount(it) } +
            listOf("Custom" to LimitChoice.Custom, "No limit" to LimitChoice.NoLimit)
        limitChoices.forEach { (label, choice) ->
            val row = compose.onNode(hasText(label) and role(Role.RadioButton))
            if (state.limitChoice == choice) row.assertIsSelected() else row.assertIsNotSelected()
        }
        listOf("Auto-boost", "Limit", "Where it applies", "Live show blocks", "Overrides").forEach(::assertHeading)
    }

    @Test fun aboutLinksHaveOneActionPerRow() {
        val opened = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) { opened.add(uri) }
        }
        val onEmail: () -> Unit = { opened.add("email") }
        compose.setContent {
            RainbrookTheme {
                CompositionLocalProvider(LocalUriHandler provides handler, LocalContentConcern provides onEmail) {
                    AboutScreen({}, onLicenses = { opened.add("licenses") })
                }
            }
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (row in AboutRows.rows) {
            val text = row.label?.let(context::getString) ?: contentConcernLabel("en")
            val link = compose.onNode(hasText(text) and role(Role.Button))
            row.email?.let { link.assert(hasText(it)) }
            link.assertHasClickAction().performClick()
        }
        assertEquals(AboutRows.rows.map { it.address ?: if (it.email != null) "email" else "licenses" }, opened)
    }

    private fun role(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    private fun assertHeading(text: String) {
        compose.onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
    }

    private fun SemanticsNode.tags(): Sequence<String> = sequence {
        config.getOrNull(SemanticsProperties.TestTag)?.let { yield(it) }
        for (child in children) yieldAll(child.tags())
    }
}
