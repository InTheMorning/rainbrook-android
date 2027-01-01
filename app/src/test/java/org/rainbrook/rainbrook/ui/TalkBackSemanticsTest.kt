package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.player.DownloadSettingsStore
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.QueueSettingsStore
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.ShownTrack
import uniffi.musicindex_ffi.BrowseTab
import org.rainbrook.rainbrook.search.PodcastSearchCase
import org.rainbrook.rainbrook.search.testSearchModel
import org.rainbrook.rainbrook.station.MemoryStationValues
import org.rainbrook.rainbrook.station.StationStore
import org.rainbrook.rainbrook.station.StationsModel
import org.rainbrook.rainbrook.wallet.WalletState
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

/**
 * The semantics of the screens that the TalkBack audit examined (docs/tasks/talkback-task-001.md, mechanical
 * criteria 1 to 9). Each test reads the merged semantics tree, which is the tree that TalkBack reads.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TalkBackSemanticsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()

    @After fun cleanup() = store.clear()

    private fun string(id: Int, vararg arguments: Any) = RuntimeEnvironment.getApplication().getString(id, *arguments)

    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun SemanticsNode.description() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun List<SemanticsNode>.withText(text: String) = firstOrNull { text in it.texts() }

    private fun List<SemanticsNode>.withDescription(text: String) = firstOrNull { text in it.description() }

    @Test fun stationEditorShowsTheErrorBeforeTheFirstField() {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val store = StationStore(MemoryStationValues())
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            error("No HTTP request was expected")
        }, { 0L }, scope, Dispatchers.Main.immediate, Dispatchers.Main.immediate, language = MutableStateFlow("en"))
        try {
            withContent({ StationEditorScreen(null, model, {}) {} }) { nodes ->
                assertNull(nodes().withText(string(R.string.delete_station)))
                val fields = nodes().filter { it.config.contains(SemanticsProperties.EditableText) }
                val setStream = fields[1].config[SemanticsActions.SetText].action!!
                assertTrue(setStream(AnnotatedString("invalid")))
                val save = requireNotNull(nodes().withText(string(R.string.save_station)))
                assertTrue(save.config[SemanticsActions.OnClick].action!!.invoke())
                val tree = await("station editor error", nodes) {
                    it.any { node -> node.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite }
                }
                val error = tree.first { it.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite }
                val firstField = tree.first { it.config.contains(SemanticsProperties.EditableText) }
                assertTrue(tree.indexOf(error) < tree.indexOf(firstField))
            }
        } finally {
            model.close()
            scope.cancel()
        }
    }

    // musicindex ADR 0140 R-STATION-3 item 4: the fields keep their meaning when the second stream is selected.
    @Test fun stationEditorKeepsTheTwoFieldsWithTheAlternateStreamSelected() {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val store = StationStore(MemoryStationValues())
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            error("No HTTP request was expected")
        }, { 0L }, scope, Dispatchers.Main.immediate, Dispatchers.Main.immediate, language = MutableStateFlow("en"))
        try {
            val first = "https://first.example/live"
            val second = "https://second.example/live"
            model.send(StationEvent.AddTyped("typed", "Typed", first, second, ""))
            model.send(StationEvent.SelectStream("typed", model.views.value.rows.single().candidates[1]))
            val selected = model.views.value.rows.single()
            assertEquals(listOf(second, first), selected.candidates.flatMap { it.sources })
            withContent({ StationEditorScreen("typed", model, {}) {} }) { nodes ->
                val fields = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.EditableText)?.text }
                assertEquals(listOf("Typed", first, second, ""), fields)
                val save = requireNotNull(nodes().withText(string(R.string.save_station)))
                assertTrue(save.config[SemanticsActions.OnClick].action!!.invoke())
            }
            assertEquals(selected, model.views.value.rows.single())
        } finally {
            model.close()
            scope.cancel()
        }
    }

    @Test fun stationEditorDeletesOnceAndClosesWithUndo() {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val store = StationStore(MemoryStationValues())
        val list = store.load("https://node.example", "en")
        list.update(StationEvent.AddTyped("typed", "Typed", "https://stream.example/live", "", ""))
        val model = StationsModel(list, store, { _, _, _ -> error("Unexpected HTTP request") }, { 0L },
            scope, Dispatchers.Main, Dispatchers.Main, language = MutableStateFlow("en"))
        val events = mutableListOf<String>()
        try {
            withContent({
                StationEditorScreen("typed", model, { events.add(it.station.id) }) { events.add("closed") }
            }) { nodes ->
                val delete = requireNotNull(nodes().withText(string(R.string.delete_station)))
                assertTrue(delete.boundsInRoot.height >= 48 * RuntimeEnvironment.getApplication().resources.displayMetrics.density)
                val click = delete.config[SemanticsActions.OnClick].action!!
                click()
                click()
                await("the editor closes", nodes) { events.contains("closed") }
                assertEquals(listOf("typed", "closed"), events)
                assertTrue(model.views.value.rows.isEmpty())
            }
        } finally {
            model.close()
            scope.cancel()
        }
    }

    @Test fun myStationsReadsAgainAfterSegmentNavigationAndLifecycleChanges() {
        val owner = Owner()
        owner.lifecycle.currentState = Lifecycle.State.STARTED
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val store = StationStore(MemoryStationValues())
        var reads = 0
        val list = store.load("https://node.example", "en")
        list.update(StationEvent.AddFeed("station", "feed", MediumGroup.MUSIC, "live", "Station", null))
        val model = StationsModel(list, store, { _, _, _ ->
            reads++
            HttpResult(404, byteArrayOf())
        }, { 0L }, scope, Dispatchers.Main.immediate, Dispatchers.Main.immediate, language = MutableStateFlow("en"))
        val live = mutableStateOf(true)
        val segment = mutableStateOf(LiveSegment.MY_STATIONS)
        try {
            withContent({
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    if (live.value) StationListWhileVisible(model, segment.value)
                }
            }) { nodes ->
                fun checkReads(expected: Int) = nodes().let { assertEquals(expected, reads) }
                checkReads(1)
                segment.value = LiveSegment.MUSIC
                checkReads(1)
                segment.value = LiveSegment.MY_STATIONS
                checkReads(2)
                live.value = false
                nodes()
                live.value = true
                checkReads(3)
                owner.lifecycle.currentState = Lifecycle.State.CREATED
                nodes()
                owner.lifecycle.currentState = Lifecycle.State.STARTED
                checkReads(4)
            }
        } finally {
            model.close()
            scope.cancel()
        }
    }

    @Test fun undoPillShowsTheButtonWordWithNoEmptyText() {
        var undo: ULong? = null
        withContent({ UndoPill(Pill(1u, "", 1u, "Undo remove all", null)) { undo = it } }) { nodes ->
            val tree = nodes()
            assertEquals(listOf("Undo remove all"), tree.flatMap { it.texts() })
            val button = requireNotNull(tree.withText("Undo remove all"))
            assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1uL, undo)
        }
    }

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private fun library(lifecycle: Lifecycle): LibraryContent {
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> throw IOException("No network in the test") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), privateHttp = { throw IOException("No network in the test") }, language = MutableStateFlow("en"))
        store.put("library", library)
        return library
    }

    /** Calls [nodes] until [condition] is true. The fake network answers at once, so a few turns of the looper suffice. */
    private fun await(what: String, nodes: () -> List<SemanticsNode>, condition: (List<SemanticsNode>) -> Boolean): List<SemanticsNode> {
        var last = nodes()
        repeat(100) {
            if (condition(last)) return last
            last = nodes()
        }
        throw AssertionError("The screen did not reach the state: $what")
    }

    // Criterion 1: a drag gesture is not available to TalkBack, so the handle has the moves of the row menu.
    @Test fun dragHandleHasMoveActionsThatMoveTheRow() {
        val moves = mutableListOf<Pair<Int, Int>>()
        withContent({ PlaylistReorderHandle(1, 3, false, { from, to -> moves += from to to }, Modifier) }) { nodes ->
            val handle = requireNotNull(nodes().withDescription(string(R.string.reorder)))
            val actions = handle.config[SemanticsActions.CustomActions]
            assertEquals(listOf(string(R.string.move_up), string(R.string.move_down)), actions.map { it.label })
            assertTrue(actions.all { it.action() })
            assertEquals(listOf(1 to 0, 1 to 3), moves)
        }
    }

    @Test fun dragHandleOfTheEdgeRowsHasOnlyTheMovesThatExist() {
        withContent({ PlaylistReorderHandle(0, 2, false, { _, _ -> }, Modifier) }) { nodes ->
            val actions = nodes().withDescription(string(R.string.reorder))!!.config[SemanticsActions.CustomActions]
            assertEquals(listOf(string(R.string.move_down)), actions.map { it.label })
        }
        withContent({ PlaylistReorderHandle(1, 2, false, { _, _ -> }, Modifier) }) { nodes ->
            val actions = nodes().withDescription(string(R.string.reorder))!!.config[SemanticsActions.CustomActions]
            assertEquals(listOf(string(R.string.move_up)), actions.map { it.label })
        }
    }

    // Criterion 2: the second line has its own spoken text, and the merged row keeps the title.
    @Test fun playlistTrackRowKeepsTheTitleWithASecondLine() {
        withContent({
            PlaylistTrackRow("Song title", false, rowLines(RowList.PlaylistPage, RowItem(RowItemKind.TRACK, credit = "Some artist", durationSecs = 185L), "en"), null, CoverSource.Index,
                androidx.compose.ui.graphics.Color.Gray, false, null, more = {}, onClick = {})
        }) { nodes ->
            val row = requireNotNull(nodes().withText("Song title"))
            assertTrue(row.texts().toString(), row.texts().contains("Some artist, 3 minutes 5 seconds"))
            assertTrue(row.description().toString(), row.description().isEmpty())
            assertNull(row.config.getOrNull(SemanticsProperties.ContentDescription))
        }
    }

    @Test fun playbackRowIncludesMediumQuality() {
        withContent({
            SettingsRoot(rememberLazyListState(), "", WalletState(), false,
                downloadSettings = uniffi.musicindex_ffi.defaultDownloadSettings(), onLibrary = {},
                onBoosts = {}, onPlayback = {}, onWallet = {}, onSavedFilter = {},
                nodeAddress = uniffi.musicindex_ffi.defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {})
        }) { nodes ->
            val playback = requireNotNull(nodes().withText(string(R.string.playback)))
            assertTrue(playback.config.contains(SemanticsActions.OnClick))
            assertTrue("Medium" in playback.texts())
        }
    }

    // ADR 0012 R-LOOK-2 item 7: the icon has no spoken text, and the value follows the title.
    @Test fun settingsRootRowsReadTheirTitleAndValueOnly() {
        withContent({
            SettingsRoot(rememberLazyListState(), "", WalletState(), true,
                downloadSettings = uniffi.musicindex_ffi.defaultDownloadSettings(), onLibrary = {},
                onBoosts = {}, onPlayback = {}, onWallet = {}, onSavedFilter = {},
                nodeAddress = "https://node.example", onNode = {}, onDiagnostics = {}, onAbout = {})
        }) { nodes ->
            val all = nodes()
            for (texts in listOf(listOf("Library", "Auto-download off"), listOf("Playback", "Medium"), listOf("Saved filter", "Off"),
                listOf("Wallet", "Not connected"), listOf("Boosts", "Auto-boost on"), listOf("Node", "node.example"))) {
                val row = requireNotNull(all.withText(texts.first())) { "No row ${texts.first()}" }
                assertEquals(texts, row.texts())
                assertTrue(row.config.contains(SemanticsActions.OnClick))
                assertNull(row.config.getOrNull(SemanticsProperties.ContentDescription))
            }
        }
    }

    @Test fun nodeRowShowsTheHostWithoutThePortOrPath() {
        assertEquals("node.example", nodeHost("https://node.example:8443/catalog"))
    }

    @Test fun settingsRootShowsLibraryBeforePlaybackWithTheDownloadSetting() {
        val defaults = defaultDownloadSettings()
        val settings = mutableStateOf(defaults)
        var openedLibrary = false
        withContent({
            SettingsRoot(rememberLazyListState(), "", WalletState(), false,
                downloadSettings = settings.value, onLibrary = { openedLibrary = true },
                onBoosts = {}, onPlayback = {}, onWallet = {}, onSavedFilter = {},
                nodeAddress = defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {})
        }) { nodes ->
            val initial = nodes()
            val library = requireNotNull(initial.withText("Library"))
            val playback = requireNotNull(initial.withText("Playback"))
            assertTrue(library.boundsInRoot.top < playback.boundsInRoot.top)
            assertTrue(library.config[SemanticsActions.OnClick].action!!.invoke())
            assertTrue(openedLibrary)

            for (music in listOf(false, true)) for (podcasts in listOf(false, true)) {
                settings.value = defaults.copy(music = defaults.music.copy(autoDownload = music),
                    podcasts = defaults.podcasts.copy(autoDownload = podcasts))
                val updated = requireNotNull(nodes().withText("Library"))
                val value = downloadSettingsView(settings.value, "en").libraryValue
                assertEquals(listOf("Library", value), updated.texts())
            }
        }
    }

    @Config(qualifiers = "w320dp-h800dp")
    @Test fun librarySettingsSwitchesHaveNamesAndChangeTheStoredSettings() {
        val settings = DownloadSettingsStore(RuntimeEnvironment.getApplication())
        settings.set(podcasts = false, autoDownload = false, wifiOnly = true)
        settings.set(podcasts = true, autoDownload = false, wifiOnly = true)
        val view = downloadSettingsView(settings.settings.value, "en")
        withContent({ LibrarySettingsScreen(settings) {} }) { nodes ->
            assertNotNull(nodes().withText("Library"))
            val tree = nodes()
            val switches = tree.filter { it.config.contains(SemanticsProperties.ToggleableState) }
            assertEquals(4, switches.size)
            for ((index, group) in listOf(view.music, view.podcasts).withIndex()) {
                val heading = requireNotNull(tree.withText(group.heading))
                assertTrue(heading.config.contains(SemanticsProperties.Heading))
                val automatic = switches[index * 2]
                val wifi = switches[index * 2 + 1]
                assertTrue(heading.boundsInRoot.top < automatic.boundsInRoot.top)
                assertEquals(listOf(group.autoDownloadLabel, group.autoDownloadHelp), automatic.texts())
                assertEquals(listOf(group.wifiOnlyLabel), wifi.texts())
                assertEquals(Role.Switch, automatic.config[SemanticsProperties.Role])
                assertEquals(Role.Switch, wifi.config[SemanticsProperties.Role])
                assertEquals(ToggleableState.Off, automatic.config[SemanticsProperties.ToggleableState])
                assertEquals(ToggleableState.On, wifi.config[SemanticsProperties.ToggleableState])
                assertTrue(automatic.config[SemanticsActions.OnClick].action!!.invoke())
                assertTrue(wifi.config[SemanticsActions.OnClick].action!!.invoke())
            }
            assertEquals(DownloadSettings(DownloadTypeSettings(true, false), DownloadTypeSettings(true, false)),
                settings.settings.value)
            assertEquals(listOf(ToggleableState.On, ToggleableState.Off, ToggleableState.On, ToggleableState.Off),
                nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.ToggleableState) })
        }
    }

    // Criterion 3: TalkBack reads one switch node with its label and value.
    @Test fun playbackHasOnlyTheChimeSwitchAndClickChangesTheSetting() {
        val settings = QueueSettingsStore(RuntimeEnvironment.getApplication())
        val label = string(R.string.chime_while_connecting)
        val before = settings.chimeWhileConnecting()
        withContent({ PlaybackSettingsScreen {} }) { nodes ->
            val initial = nodes()
            val chime = initial.single { it.config.contains(SemanticsProperties.ToggleableState) }
            assertEquals(Role.Switch, chime.config[SemanticsProperties.Role])
            assertTrue(label in chime.texts())
            assertNull(initial.withText(downloadSettingsView(defaultDownloadSettings(), "en").music.autoDownloadLabel))
            assertEquals(if (before) ToggleableState.On else ToggleableState.Off, chime.config[SemanticsProperties.ToggleableState])
            assertTrue(chime.texts().contains(string(R.string.chime_while_connecting_help)))
            assertTrue(chime.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(!before, settings.chimeWhileConnecting())
            val after = nodes().filter { it.config.contains(SemanticsProperties.ToggleableState) }.withText(label)!!
            assertEquals(if (before) ToggleableState.Off else ToggleableState.On, after.config[SemanticsProperties.ToggleableState])
        }
    }

    // Criterion 4: the state of the Follow button is the follow state. It is not the name of the artist. TalkBack reads
    // the state word "Followed" or "Not followed".
    @Test fun followButtonStateIsTheFollowState() {
        val owner = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val library = library(owner)
        val follow = Follow(FollowKind.ARTIST_NAME, "some-artist", "Some Artist")
        withContent({ FollowCircleButton(follow, library) }) { nodes ->
            val button = requireNotNull(nodes().withDescription(string(R.string.follow)))
            assertEquals(ToggleableState.Off, button.config[SemanticsProperties.ToggleableState])
            assertEquals(string(R.string.not_followed), button.config[SemanticsProperties.StateDescription])
            assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
            val followed = await("the button follows", nodes) { list ->
                list.withDescription(string(R.string.follow))?.config?.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On
            }
            assertEquals(string(R.string.followed),
                followed.withDescription(string(R.string.follow))!!.config[SemanticsProperties.StateDescription])
            assertFalse(followed.any { "Some Artist" in it.description() })
        }
    }

    // The link marker: TalkBack adds a period after the description, so the description has no period at its end.
    @Test fun linkMarkerDescriptionHasNoPeriodAtItsEnd() {
        val marker = LinkMarkerPresentation(LinkMarker.FILLED, "The credit is linked to the release.")
        withContent({ LinkStateMarker(marker, androidx.compose.ui.graphics.Color.Red) }) { nodes ->
            val descriptions = nodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            assertEquals(listOf("The credit is linked to the release"), descriptions)
        }
    }

    // Criterion 5: the row that opens in place is a button with a state that changes after a click.
    @Test fun routeRowIsAButtonWithAnOpenState() {
        val payload = requireNotNull(decodeLiveValue("""{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"name":"Artist","type":"node","address":"${"02" + "11".repeat(32)}","split":80},{"name":"Producer","type":"lnaddress","address":"producer@merchant.io","split":20}]}}""".toByteArray()))
        val preview = boostManualPreview(1000, payload.destinations)
        val row = boostRoutes(preview.shares, string(R.string.language_tag)).groups.first().rows.first()
        withContent({ BoostRoutes(preview, ManualBoostTarget.OnDemand("Song", "Artist", payload), 1000) }) { nodes ->
            fun node() = requireNotNull(nodes().withText(row.name))
            assertEquals(Role.Button, node().config[SemanticsProperties.Role])
            assertEquals(string(R.string.state_closed), node().config[SemanticsProperties.StateDescription])
            assertEquals(string(R.string.route_show_address), node().config[SemanticsActions.OnClick].label)
            assertTrue(node().config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(string(R.string.state_open), node().config[SemanticsProperties.StateDescription])
            assertEquals(string(R.string.route_hide_address), node().config[SemanticsActions.OnClick].label)
            val headings = nodes().filter { it.config.contains(SemanticsProperties.Heading) }.flatMap { it.texts() }
            assertTrue(headings.toString(), string(R.string.payments) in headings)
        }
    }

    // Criterion 6: TalkBack reads the status text of the player when it changes.
    @Test fun playerStatusTextHasALiveRegion() {
        // The Auto-boost heart of the player reads the shared playback model.
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val view = PlayerScreenView("Connecting", MainControl.PLAY, true, true, null, null)
        withContent({
            PlayerScreen("Station", view, ShownTrack("Artist", "Song", null, CoverSource.Index), {}, {}, true,
                TransportSource.ICECAST_STATION, null, null, {}, {}, {}, false, {})
        }) { nodes ->
            val status = requireNotNull(nodes().withText("Connecting"))
            assertEquals(LiveRegionMode.Polite, status.config[SemanticsProperties.LiveRegion])
        }
    }

    // Criterion 7: a queue row is one focus stop with the title and the artist.
    @Test fun queueRowIsOneNodeWithTitleAndArtist() {
        val item = QueueItem(group = MediumGroup.MUSIC, id = "id", feedGuid = "feed", trackGuid = "track",
            title = "Queue title", artist = "Queue artist", imageUrl = null, audioUrl = "https://example.com/a.mp3",
            candidates = emptyList(), durationSeconds = 185.0, isExplicit = false, versions = emptyList())
        withContent({ QueueItemRow(item) }) { nodes ->
            val rows = nodes().filter { it.texts().isNotEmpty() }
            assertEquals(rows.toString(), 1, rows.size)
            assertTrue(rows.single().texts().containsAll(listOf("Queue title", "Queue artist")))
        }
    }

    // Criterion 5: a segment of the tray reads its spoken label one time. The emulator walk heard "Podcasts. Podcasts."
    @Test fun traySegmentReadsItsSpokenLabelOneTime() {
        withContent({ Tray(listOf("A", "B"), "A", label = { "Shown $it" }, onSelect = {}, accessibilityLabel = { "Spoken $it" }) }) { nodes ->
            val segments = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }
            assertEquals(listOf(listOf("Spoken A"), listOf("Spoken B")), segments.map { it.description() })
            segments.forEach { assertTrue(it.texts().toString(), it.texts().isEmpty()) }
        }
    }

    // Criterion 8: the More button of a row has the title of the row in its name.
    @Test fun moreButtonNameHasTheRowTitle() {
        withContent({ LibraryItemMore(LibraryItem.Track("feed", "track"), "Song title", null) }) { nodes ->
            val button = requireNotNull(nodes().withDescription(string(R.string.more_named, "Song title")))
            assertTrue(button.config.contains(SemanticsActions.OnClick))
        }
    }

    // Criterion 9: the search field keeps its name when it has text, and the group titles are headings.
    @Test fun searchFieldHasANameAndGroupTitlesAreHeadings() {
        val owner = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val empty = """{"data":[],"pagination":{"has_more":false,"cursor":null,"limit":200},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
        val model = testSearchModel(store, owner) { url, _, _ ->
            if (PodcastSearchCase.isPodcast(url)) HttpResult(200, PodcastSearchCase.body) else HttpResult(200, empty)
        }
        val library = library(owner)
        withContent({
            SearchRoot(model, library, rememberLazyListState(), BrowseTab.entries.associateWith { rememberLazyListState() }, {}, {})
        }) { nodes ->
            model.submit(PodcastSearchCase.TEXT)
            val shown = await("the podcast section", nodes) { list ->
                list.any { node -> node.config.contains(SemanticsProperties.Heading) && "Podcasts" in node.texts() }
            }
            val field = shown.first { it.config.contains(SemanticsProperties.EditableText) }
            assertEquals(listOf(string(R.string.search_field)), field.description())
            assertNotNull(shown.first { node -> node.config.contains(SemanticsProperties.Heading) && "Podcasts" in node.texts() })
        }
    }
}
