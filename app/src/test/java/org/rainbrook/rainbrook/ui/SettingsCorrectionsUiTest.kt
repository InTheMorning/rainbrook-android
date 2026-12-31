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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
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
import org.rainbrook.rainbrook.node.NodeCenter
import org.rainbrook.rainbrook.node.NodeSettingsModel
import org.rainbrook.rainbrook.node.NodeStore
import org.rainbrook.rainbrook.node.NodeValues
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayButtonAction
import org.rainbrook.rainbrook.player.QueueSettingsStore
import org.rainbrook.rainbrook.player.SeekBarStyle
import org.rainbrook.rainbrook.player.StreamQuality
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.MemorySavedFilterValues
import org.rainbrook.rainbrook.search.SavedFilterEditor
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.wallet.WalletState
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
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

    @Test
    @Config(qualifiers = "w360dp-h520dp", fontScale = 2f)
    fun nodeFieldsHaveLabelsAndErrorsFollowReset() {
        val store = NodeStore(object : NodeValues {
            override fun read(key: String): String? = null
            override fun write(values: Map<String, String?>) = Unit
        })
        val model = NodeSettingsModel(NodeCenter(store, HttpUrlConnectionTransport(), Dispatchers.Main) { 0 })
        models.put("node", model)
        compose.setContent { MaterialTheme { NodeSettingsScreen(model) {} } }
        val fields = listOf("nodeAddress" to "Node address", "nodeIndex" to "Index", "nodeImageCache" to "Image cache")
        val error = "The address is not valid: use the https or http scheme."
        for ((tag, label) in fields) {
            val field = compose.onNode(hasContentDescription(label) and hasSetTextAction())
            field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag))
            field.performScrollTo().performTextReplacement("ftp://node.example")
            compose.onNodeWithTag("nodeSave").performScrollTo().performClick()
            compose.onNodeWithTag("nodeResult").assertTextEquals(error).assertIsDisplayed()
            field.performScrollTo().performTextReplacement("")
        }
        compose.onNode(hasContentDescription("Node address") and hasSetTextAction())
            .performTextReplacement("https://node.example?query")
        compose.onNodeWithTag("nodeSave").performScrollTo().performClick()
        compose.onNodeWithTag("nodeResult").assertTextEquals("The address is not valid: the base has an invalid form.")
        val tags = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().tags().toList()
        assertTrue(tags.indexOf("nodeReset") in 0 until tags.indexOf("nodeResult"))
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
                    downloadSettings = uniffi.musicindex_ffi.defaultDownloadSettings(), onLibrary = {}, onBoosts = {}, onPlayback = {}, onWallet = {},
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
                    downloadSettings = uniffi.musicindex_ffi.defaultDownloadSettings(), onLibrary = {}, onBoosts = {}, onPlayback = {}, onWallet = {},
                    onSavedFilter = {}, nodeAddress = defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {},
                    showExplicit = showExplicit, onShowExplicit = { showExplicit = it })
            }
        }
        compose.onNodeWithText(liveStatement("en")).assertExists()
        compose.onNodeWithText("Show explicit content").performClick()
        compose.runOnIdle { assertTrue(showExplicit) }
        compose.onNodeWithText(liveStatement("en")).assertExists()
    }

    @Test fun playbackMenusStoreChoicesAndTheRootShowsTheQuality() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = QueueSettingsStore(context)
        compose.runOnUiThread {
            PlaybackCenter.initialize(context)
            PlaybackCenter.setEndAction(QueueEndAction.STOP)
            PlaybackCenter.setPlayButtonAction(PlayButtonAction.PLAY)
            PlaybackCenter.setSeekBarStyle(SeekBarStyle.PLAIN)
            settings.setStreamQuality(StreamQuality.MEDIUM)
            settings.setHlsBufferSeconds(30)
            settings.setChimeWhileConnecting(true)
        }
        var showPlayback by mutableStateOf(true)
        compose.setContent {
            RainbrookTheme {
                if (showPlayback) PlaybackSettingsScreen { showPlayback = false }
                else SettingsRoot(rememberLazyListState(), "", WalletState(), false, uniffi.musicindex_ffi.defaultDownloadSettings(),
                    onLibrary = {}, onBoosts = {}, onPlayback = {}, onWallet = {}, onSavedFilter = {},
                    nodeAddress = defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {})
            }
        }
        compose.onNode(hasText("Chime while connecting") and role(Role.Switch))
            .assertIsOn().assert(hasText("Plays a sound until the stream starts."))
        val queue = compose.onNode(hasText("At end of queue") and role(Role.DropdownList))
        queue.assert(hasText("What plays after the last track of the queue.")).performClick()
        val stop = queueEndActionLabel(QueueEndAction.STOP, "en")
        menuEntry(stop).assertIsSelected()
        val nextAction = QueueEndAction.entries.first { it != QueueEndAction.STOP }
        val action = queueEndActionLabel(nextAction, "en")
        menuEntry(action).assertIsNotSelected().performClick()
        queue.assert(hasText(action))

        val playButton = compose.onNode(hasText("Play button") and role(Role.DropdownList))
        val seekBar = compose.onNode(hasText("Seek bar") and role(Role.DropdownList))
        val quality = compose.onNode(hasText("Stream quality") and role(Role.DropdownList))
        assertTrue(queue.fetchSemanticsNode().boundsInRoot.bottom <= playButton.fetchSemanticsNode().boundsInRoot.top)
        assertTrue(playButton.fetchSemanticsNode().boundsInRoot.bottom <= seekBar.fetchSemanticsNode().boundsInRoot.top)
        assertTrue(seekBar.fetchSemanticsNode().boundsInRoot.bottom <= quality.fetchSemanticsNode().boundsInRoot.top)
        playButton.assert(hasText("Play")).performClick()
        menuEntry("Play Next").performClick()
        playButton.assert(hasText("Play Next"))

        seekBar.assert(hasText("Plain")).performClick()
        menuEntry("Plain").assertIsSelected()
        menuEntry("Colors").performClick()
        seekBar.assert(hasText("Colors"))
        // Robolectric can keep PlaybackCenter between tests. Read its settings store.
        val playbackSettings = ReflectionHelpers.getField<QueueSettingsStore>(PlaybackCenter, "settings")
        assertEquals(SeekBarStyle.COLORS, playbackSettings.seekBarStyle())

        quality.assert(hasText("Medium")).performClick()
        menuEntry("High").performClick()
        quality.assert(hasText("High"))
        assertEquals(StreamQuality.HIGH, settings.streamQuality())

        val buffer = compose.onNode(hasText("HLS buffer") and role(Role.DropdownList))
        buffer.performScrollTo().assert(hasText("30 seconds")).performClick()
        menuEntry("90 seconds").performClick()
        buffer.assert(hasText("90 seconds"))
        assertEquals(90, settings.hlsBufferSeconds())

        compose.runOnIdle { showPlayback = false }
        compose.onNodeWithText("High").assertExists()
        compose.runOnIdle {
            PlaybackCenter.setEndAction(QueueEndAction.STOP)
            PlaybackCenter.setPlayButtonAction(PlayButtonAction.PLAY)
            PlaybackCenter.setSeekBarStyle(SeekBarStyle.PLAIN)
            settings.setStreamQuality(StreamQuality.MEDIUM)
        }
        compose.onNodeWithText("Medium").assertExists()
    }

    @Test fun settingsBoostFieldsExposeTheBindingErrors() {
        val model = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        models.put("boost", model)
        var autoBoost by mutableStateOf(false)
        compose.setContent {
            RainbrookTheme {
                if (autoBoost) AutoBoostScreen(model, true, {})
                else BoostsScreen(model, true, {}, {}, { autoBoost = true }, {})
            }
        }
        val longText = "a".repeat(201)
        editBoostField("Your name", longText) { model.state.value.senderName.error?.text("en") }
        editBoostField("Boost amount", "0") { model.state.value.amountSats.error?.text("en") }
        editBoostField("Boost message", longText) { model.state.value.message.error?.text("en") }
        compose.onNodeWithText("Auto-boost").performScrollTo().performClick()
        editBoostField("Minimum play time", "-1") { model.state.value.minimumPlaySeconds.error?.text("en") }

        val limit = compose.onNode(hasText("Daily limit") and role(Role.DropdownList))
        compose.onNode(hasContentDescription("Sats each day")).assertDoesNotExist()
        limit.performScrollTo().performClick()
        menuEntry("Custom").assertIsNotSelected().performClick()
        limit.assert(hasText("Custom"))
        editBoostField("Sats each day", "0") { model.state.value.customLimit.error?.text("en") }
        limit.performScrollTo().performClick()
        menuEntry("Custom").assertIsSelected()
        menuEntry("No limit").performClick()
        compose.onNode(hasContentDescription("Sats each day")).assertDoesNotExist()
    }

    private fun editBoostField(label: String, value: String, error: () -> String?) {
        val field = compose.onNode(hasContentDescription(label) and hasSetTextAction())
        field.performScrollTo().performTextReplacement(value)
        val text = compose.runOnIdle { requireNotNull(error()) }
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, text))
        compose.onNodeWithText(text).assertExists()
    }

    private fun menuEntry(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))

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
        compose.onNode(hasText("Daily limit") and role(Role.DropdownList)).assertIsEnabled()
        compose.onNode(role(Role.RadioButton)).assertDoesNotExist()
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
