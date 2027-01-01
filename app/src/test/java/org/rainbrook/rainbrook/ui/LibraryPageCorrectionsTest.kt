package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.MenuEntry
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.library.listIndex
import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.LibraryBinding
import org.rainbrook.rainbrook.search.shownNote
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp-mdpi")
class LibraryPageCorrectionsTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @After fun closeLibrary() { compose.runOnUiThread { store.clear() } }

    @Test fun personalPlaylistsShowAlphabeticalHeadingsOnlyForNameSorts() {
        val files = LibraryFiles(temporary.root)
        savePlaylist(files, "Øystein", emptyList())
        val library = open(files)
        compose.waitUntil(10_000) { library.playlists.value.playlists.isNotEmpty() }
        compose.setContent {
            MaterialTheme { LibraryRoot(LibraryState().select(LibrarySegment.Playlists), library, rememberLazyListState(), {}, {}) }
        }
        for (sort in listOf(ListSort.A_TO_Z, ListSort.Z_TO_A, ListSort.NEWEST)) {
            compose.runOnUiThread { library.sort(LibraryList.PLAYLISTS, sort) }
            compose.waitUntil(10_000) { library.views.value.lists.sorts[LibrarySegment.Playlists.listIndex] == sort }
            compose.onNodeWithText("Øystein").assertExists()
            val heading = compose.onNode(hasText("O").and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
            if (sort == ListSort.NEWEST) heading.assertDoesNotExist() else heading.assertExists()
        }
    }

    @Test fun libraryAndSearchShowTheMatchedTrackWithoutAFilterNote() {
        val files = LibraryFiles(temporary.root)
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            val release = seed.view("en").releases.first()
            val track = release.tracks.first().copy(title = "Matching song", artworkUrl = null)
            LibraryModel().use { model ->
                LibraryBinding(model, files).update(LibraryEvent.AddRelease(release.copy(artworkUrl = null, tracks = listOf(track))))
            }
        }
        val library = open(files, "role:artist")
        compose.runOnUiThread { library.search("Matching song") }
        compose.waitUntil(10_000) { library.views.value.lists.search.isNotEmpty() }
        compose.setContent {
            MaterialTheme {
                val view by library.views.collectAsState()
                CompositionLocalProvider(LocalPlaylistContent provides library) {
                    Column {
                        LibrarySearchRow(view.lists.search.first()) {}
                        LibraryRoot(LibraryState().select(LibrarySegment.Releases), library, rememberLazyListState(), {}, {})
                    }
                }
            }
        }
        compose.onAllNodesWithText("of the saved filter", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Matching song").assertExists()
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun savedShowInSearchDrawsTheMatchedEpisodeOnTheThirdLine() {
        val cases = File(requireNotNull(System.getProperty("musicindex.libraryPodcastCases"))).readText()
        val stored = org.json.JSONObject(cases).getJSONArray("cases").getJSONObject(0).getJSONArray("steps")
            .getJSONObject(0).getJSONObject("event").getJSONObject("library")
        val row = LibraryModel().use { model ->
            model.update(LibraryEvent.Load(stored.toString().toByteArray(), null))
            model.update(LibraryEvent.Search("B one"))
            model.view("en").lists.search.filterIsInstance<LibrarySearchRow.Release>().single()
        }
        assertEquals("B one", row.matchedTrack)
        compose.setContent { MaterialTheme { LibrarySearchRow(row) {} } }
        val title = compose.onNodeWithText(row.release.title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val textLayout = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        val credit = compose.onNode(hasText("Show · ${row.release.artist}") and textLayout, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val match = compose.onNode(hasText("B one") and textLayout, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(title.bottom <= credit.top && credit.bottom <= match.top)
    }

    // Musicindex ADR 0180 R-ROWTEXT-4 gives the show name before the date.
    @Config(qualifiers = "en-rUS-w400dp-h900dp-mdpi")
    @Test fun savedEpisodesInSearchShowTheShowNameBeforeTheDate() {
        val files = LibraryFiles(temporary.root)
        val cases = File(requireNotNull(System.getProperty("musicindex.libraryPodcastCases"))).readText()
        files.saveLibrary(org.json.JSONObject(cases).getJSONArray("cases").getJSONObject(0).getJSONArray("steps")
            .getJSONObject(0).getJSONObject("event").getJSONObject("library").toString().toByteArray())
        val library = open(files)
        compose.waitUntil(10_000) { library.views.value.allTracks.isNotEmpty() }
        val tracks = library.views.value.allTracks
        val dated = tracks.single { it.title == "B two" }
        compose.setContent {
            MaterialTheme {
                Column { for (title in listOf("B two", "B undated", "B Song")) LibraryTrackRow(tracks.single { it.title == title }) {} }
            }
        }
        val date = org.rainbrook.rainbrook.page.PageDates.date(requireNotNull(dated.pubDate), java.util.Locale.US)
        compose.onNode(hasText("B two") and hasText("Episode, beta Talk") and hasText(date)).assertExists()
        compose.onNode(hasText("B undated") and hasText("Episode, beta Talk") and !hasText(date)).assertExists()
        compose.onNode(hasText("B Song") and hasText("Track, Bea")).assertExists()
    }

    // musicindex ADR 0149 R-PODSEARCH-1 item 6: an episode stored with the word "Show" gets "Episode" at the load.
    @Config(qualifiers = "en-rUS-w400dp-h900dp-mdpi")
    @Test fun anEpisodeStoredAsShowHasTheWordEpisodeInSearch() {
        val files = LibraryFiles(temporary.root)
        val cases = File(requireNotNull(System.getProperty("musicindex.libraryPodcastCases"))).readText()
        val stored = org.json.JSONObject(cases).getJSONArray("cases").getJSONObject(0).getJSONArray("steps")
            .getJSONObject(0).getJSONObject("event").getJSONObject("library").toString()
        val earlier = stored.replace("\"typeWord\":\"Episode\"", "\"typeWord\":\"Show\"")
        assertNotEquals(stored, earlier)
        files.saveLibrary(earlier.toByteArray())
        val library = open(files)
        compose.runOnUiThread { library.search("B two") }
        compose.waitUntil(10_000) { library.views.value.lists.search.isNotEmpty() }
        val row = library.views.value.lists.search.filterIsInstance<LibrarySearchRow.Track>().single { it.track.title == "B two" }
        compose.setContent { MaterialTheme { Column { LibrarySearchRow(row) {} } } }
        compose.onNode(hasText("B two") and hasText("Episode, beta Talk")).assertExists()
        compose.onAllNodesWithText("Show, ", substring = true).assertCountEquals(0)
    }

    @Test fun savedFilterNoteAppearsOnlyBelowThePublicPlaylistsHeadingInBothLayouts() {
        val files = LibraryFiles(temporary.root)
        savePlaylist(files, "Favorites", emptyList())
        val options = nodeOptions(200u, """{"capabilities":["playlist_links"],
            "include_params":{"feed_list":["link_facts"]},
            "list_filters":{"feeds/recent":{"feed":["not_host"]}}}""".toByteArray())
        val library = compose.runOnUiThread {
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            LibraryContent(files, { _, _, _ ->
                HttpResult(200, """{"data":[],"pagination":{"has_more":false,"cursor":null},
                "meta":{"api_version":"v1","node_pubkey":"test"}}""".toByteArray())
            }, { 0 }, { 1800000000 }, Dispatchers.Main.immediate, Dispatchers.Main.immediate,
                owner.lifecycle, MutableStateFlow("-host:wavlake.com -artist:Ada"), MutableStateFlow(options),
                language = MutableStateFlow("en")).also {
                store.put("library", it)
                it.follow(Follow(FollowKind.CURATOR, "curator", "Saved curator"))
            }
        }
        val state = mutableStateOf(LibraryState().select(LibrarySegment.Playlists))
        compose.setContent {
            MaterialTheme { LibraryRoot(state.value, library, rememberLazyListState(), {}, {}) }
        }
        compose.waitUntil(10_000) { library.views.value.publicFilter.shownNote() != null }
        val note = requireNotNull(library.views.value.publicFilter.shownNote())
        val heading = compose.onNodeWithText(playlistsSectionTitle(PlaylistsSection.PUBLIC_LIST, "en"))
        for (layout in LibraryLayout.entries) {
            compose.runOnIdle { state.value = state.value.choose(MenuEntry.View(layout)) }
            compose.onNodeWithText("Favorites").assertExists()
            compose.onNodeWithText("Saved curator").assertExists()
            compose.onAllNodesWithText(note).assertCountEquals(1)
            assertTrue(heading.fetchSemanticsNode().boundsInRoot.bottom <=
                compose.onNodeWithText(note).fetchSemanticsNode().boundsInRoot.top)
        }
        compose.runOnIdle { state.value = state.value.copy(segment = LibrarySegment.Releases) }
        compose.onNodeWithText(note).assertDoesNotExist()
    }

    @Test fun twoPersonalPlaylistTilesShareALineAndEachOpensItsPage() {
        val files = LibraryFiles(temporary.root)
        saveTwoPlaylists(files)
        val library = open(files)
        compose.waitUntil(10_000) { library.playlists.value.playlists.size == 2 }
        val pages = mutableListOf<Page>()
        val list = LazyListState()
        compose.setContent {
            MaterialTheme { LibraryRoot(playlistTiles(), library, list, {}, { pages += it }) }
        }
        compose.onAllNodesWithTag("library-tile").assertCountEquals(2)
        val first = compose.onNodeWithText("Alpha").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText("Beta").fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, second.top, .01f)
        assertNotEquals(first.left, second.left)
        compose.onNodeWithText("Alpha").assert(hasText("1 track"))
        compose.onNodeWithText("Your playlist · on this phone").assertDoesNotExist()
        compose.onNodeWithContentDescription("Your playlist · on this phone").assertDoesNotExist()
        compose.onNodeWithText("Alpha").performClick()
        compose.onNodeWithText("Beta").performClick()
        assertEquals(listOf<Page>(Page.PersonalPlaylist("alpha", "Alpha"), Page.PersonalPlaylist("beta", "Beta")), pages)

        // The early covers use the keys of the lines that the list shows, and the width of each column.
        compose.runOnIdle {
            val sections = playlistsSections(library.playlistSnapshot.value, library.views.value,
                library.views.value.lists.sorts[LibrarySegment.Playlists.listIndex])
            val early = playlistLines(sections, emptyMap(), LibraryLayout.Tiles).earlyRows(listOf(100.dp, 101.dp))
            assertEquals(1, early.size)
            assertEquals(listOf(100.dp, 101.dp), early.single().covers.map { it.size })
            assertTrue(list.layoutInfo.visibleItemsInfo.any { it.key == early.single().key })
        }
    }

    @Test fun aCuratorAndAPublicPlaylistHaveTiles() {
        val files = LibraryFiles(temporary.root)
        val library = open(files)
        compose.runOnUiThread {
            library.follow(Follow(FollowKind.CURATOR, "curator", "Saved curator"))
            library.follow(Follow(FollowKind.PLAYLIST, "list", "Saved list"))
        }
        val pages = mutableListOf<Page>()
        val list = LazyListState()
        compose.setContent {
            MaterialTheme { LibraryRoot(playlistTiles(), library, list, {}, { pages += it }) }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("library-tile").fetchSemanticsNodes().size == 2 }
        compose.onNodeWithText("Saved curator").performClick()
        compose.onNodeWithText("Saved list").performClick()
        assertEquals(listOf(Page.Curator("curator", "Saved curator"), Page.Playlist("list", "Saved list")), pages)
        compose.runOnIdle {
            val sections = playlistsSections(library.playlistSnapshot.value, library.views.value,
                library.views.value.lists.sorts[LibrarySegment.Playlists.listIndex])
            val keys = playlistLines(sections, emptyMap(), LibraryLayout.Tiles).earlyRows(listOf(100.dp, 100.dp))
                .map { it.key }
            assertEquals(2, keys.size)
            assertTrue(list.layoutInfo.visibleItemsInfo.map { it.key }.containsAll(keys))
        }
    }

    private fun playlistTiles() = LibraryState().select(LibrarySegment.Playlists).choose(MenuEntry.View(LibraryLayout.Tiles))

    private fun saveTwoPlaylists(files: LibraryFiles) {
        PlaylistsModel().use { playlists ->
            var json: ByteArray? = null
            for ((id, name) in listOf("alpha" to "Alpha", "beta" to "Beta")) {
                val track = privateTrack().copy(artworkUrl = "http://127.0.0.1:1/$id.png")
                val effects = playlists.update(PlaylistsEvent.Create(id, name,
                    listOf(PersonalPlaylistEntry("entry-$id", track)), 0uL))
                json = effects.filterIsInstance<PlaylistsEffect.SavePlaylists>().single().json
            }
            files.savePlaylists(requireNotNull(json))
        }
    }

    @Test fun pullToRefreshReadsThePrivateFeeds() {
        val files = LibraryFiles(temporary.root)
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes())
        val requests = AtomicInteger()
        val library = compose.runOnUiThread {
            LibraryContent(files, { _, _, _ -> error("Unexpected request") }, { 0 }, { 1800000000 },
                Dispatchers.Main.immediate, Dispatchers.Main.immediate, owner.lifecycle, MutableStateFlow(""),
                privateHttp = {
                    requests.incrementAndGet()
                    throw IOException("Network failed")
                }, language = MutableStateFlow("en")).also { store.put("library", it) }
        }
        compose.setContent {
            MaterialTheme { LibraryRoot(LibraryState().select(LibrarySegment.Releases), library, rememberLazyListState(), {}, {}) }
        }
        compose.waitUntil(10_000) { requests.get() == 1 }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performTouchInput { swipeDown() }
        compose.waitUntil(10_000) { requests.get() == 2 }
    }

    @Test fun aReversedPlaylistHidesMoveActionsAndPlaysInTheShownOrder() {
        val files = LibraryFiles(temporary.root)
        val first = privateTrack().copy(title = "First song")
        val last = first.copy(feedGuid = "feed", trackGuid = "last", title = "Last song")
        savePlaylist(files, "Favorites", listOf(first, last))
        val library = open(files)
        val queues = mutableListOf<org.rainbrook.rainbrook.page.PageQueue>()
        compose.waitUntil(10_000) { library.playlists.value.playlists.isNotEmpty() }
        compose.setContent {
            MaterialTheme {
                PersonalPlaylistScreen(Page.PersonalPlaylist("playlist", "Favorites"), library, {}, { queues.add(it) }, { _, _ -> })
            }
        }
        val drag = androidx.compose.ui.test.hasContentDescription("Reorder")
        val moves = SemanticsMatcher("playlist move actions") {
            it.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { action ->
                action.label == "Move up" || action.label == "Move down"
            }
        }
        fun reverse(reversed: Boolean) {
            compose.onNode(androidx.compose.ui.test.hasContentDescription("More")).performClick()
            val entry = pageReverseItem(PageKind.PERSONAL_PLAYLIST, 2u, reversed, "en")!!
            compose.onNode(androidx.compose.ui.test.hasContentDescription(entry.accessibleName)).performClick()
        }
        compose.onAllNodes(drag, useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodes(moves, useUnmergedTree = true).assertCountEquals(2)
        reverse(false)
        compose.onAllNodes(drag, useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodes(moves, useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Last song").performClick()
        compose.runOnIdle {
            assertEquals(listOf(last.trackGuid, first.trackGuid), queues.single().items.map { it.trackGuid })
            assertEquals(0, queues.single().start)
        }
        reverse(true)
        compose.onAllNodes(drag, useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodes(moves, useUnmergedTree = true).assertCountEquals(2)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun deletePlaylistClosesThePageAndUndoRestoresItsTracks() =
        checkPlaylistDeletion(listOf(privateTrack().copy(title = "Playlist track")))

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun deletePlaylistIsAvailableOnAnEmptyPlaylistPage() = checkPlaylistDeletion(emptyList())

    private fun checkPlaylistDeletion(tracks: List<LibraryTrack>) {
        val files = LibraryFiles(temporary.root)
        val page = Page.PersonalPlaylist("playlist", "Favorites")
        savePlaylist(files, page.name, tracks)
        val library = open(files)
        compose.waitUntil(10_000) { library.playlists.value.playlists.isNotEmpty() }
        val original = library.playlists.value
        var nav by mutableStateOf(NavState().select(Destination.Library).state.push(page))
        val errorColor = Color.Red
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(error = errorColor)) {
                val pill by library.pill.collectAsState()
                Box(Modifier.fillMaxSize()) {
                    val shown = nav.stacks.getValue(nav.selected).last()
                    if (shown is Page.PersonalPlaylist && !nav.playerOpen) {
                        PersonalPlaylistScreen(shown, library, { nav = nav.back().state }, {}, { _, _ -> }) {
                            nav = nav.closePersonalPlaylist(Destination.Library, shown.id).state
                        }
                    }
                    FrameNoticePill(null, "", pill, null, Modifier.align(Alignment.BottomCenter), onUndo = { number ->
                        library.undo(number) { restored ->
                            nav = nav.openRestoredPlaylist(Page.PersonalPlaylist(restored.id, restored.name)).state
                        }
                    }, onNotifications = {})
                }
            }
        }
        compose.onNodeWithContentDescription("More").performClick()
        val menuItem = hasAnyAncestor(isPopup()) and hasClickAction()
        val delete = compose.onNode(menuItem and hasText("Delete Playlist"))
        val last = compose.onAllNodes(menuItem).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }
        assertEquals(last.id, delete.fetchSemanticsNode().id)
        compose.onAllNodesWithText("Delete Playlist").assertCountEquals(1)
        assertTrue(compose.onNodeWithText("Delete Playlist", useUnmergedTree = true).colors().any { it.near(errorColor) })
        delete.performClick()
        compose.onNodeWithText(page.name).assertDoesNotExist()
        compose.onNodeWithText("Delete Playlist").assertDoesNotExist()
        compose.onNodeWithText("Deleted \"${page.name}\"").assertExists()
        compose.runOnIdle {
            assertEquals(listOf(Page.Root(Destination.Library)), nav.stacks.getValue(Destination.Library))
            assertTrue(library.playlists.value.playlists.isEmpty())
            nav = nav.select(Destination.Search).state.openPlayer()
        }
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText(page.name).assertExists()
        compose.runOnIdle {
            assertEquals(original, library.playlists.value)
            assertEquals(listOf(Page.Root(Destination.Library), page), nav.stacks.getValue(Destination.Library))
            assertEquals(Destination.Library, nav.selected)
            assertEquals(false, nav.playerOpen)
        }
        tracks.singleOrNull()?.let {
            compose.onNodeWithText(it.title).assertExists()
            compose.runOnIdle {
                library.removePlaylistEntry(page.id, original.playlists.single().entries.single())
                nav = nav.back().state
            }
            compose.onNodeWithText("Undo").performClick()
            compose.onNodeWithText(page.name).assertDoesNotExist()
            compose.runOnIdle { assertEquals(original, library.playlists.value) }
        }
    }

    @Test fun privateMarksAreSpokenInThePlaylistAndQueue() {
        val files = LibraryFiles(temporary.root)
        val privateTrack = privateTrack().copy(title = "Private song")
        val indexTrack = privateTrack.copy(feedGuid = "feed", trackGuid = "track", title = "Index song")
        savePlaylist(files, "Favorites", listOf(privateTrack, indexTrack))
        val library = open(files)
        compose.waitUntil(10_000) { library.playlists.value.playlists.isNotEmpty() }
        compose.setContent {
            MaterialTheme {
                Column {
                    for (track in listOf(privateTrack, indexTrack)) {
                        QueueItemRow(QueueItem(group = track.group, id = track.trackGuid, feedGuid = track.feedGuid, trackGuid = track.trackGuid,
                            title = track.title + " in queue", artist = null, imageUrl = null, audioUrl = track.audioUrl,
                                candidates = track.candidates, durationSeconds = null, isExplicit = track.isExplicit,
                                versions = track.versions))
                    }
                    PersonalPlaylistScreen(Page.PersonalPlaylist("playlist", "Favorites"), library, {}, {}, { _, _ -> })
                }
            }
        }
        for (title in listOf("Private song", "Private song in queue")) {
            compose.onNodeWithText(title).assert(hasText("Private"))
        }
        for (title in listOf("Index song", "Index song in queue")) {
            compose.onNodeWithText(title).assert(!hasText("Private"))
        }
    }

    @Test fun expandedRoutesShowOnlySuppliedCustomFacts() {
        val destination = RelayValueDestination(RelayDestinationKind.Node("node"), "Receiver", 1.0, false, "1234", "Value")
        val share = BoostShare(destination, 100.0, 1000)
        val row = BoostRouteRow(share, "Receiver", "node", "node", "Lightning node", "Shares: 1 of 1",
            false, 1.0, "100\u00A0%", "1", null)
        val other = row.copy(name = "Other", share = share.copy(destination = destination.copy(customKey = null, customValue = null)))
        compose.setContent { MaterialTheme { Column { RouteRow(row); RouteRow(other) } } }
        compose.onNodeWithText("Other").performClick()
        compose.onNodeWithText("Custom key").assertDoesNotExist()
        compose.onNodeWithText("Custom value").assertDoesNotExist()
        compose.onNodeWithText("Receiver").performClick()
        for (text in listOf("Custom key", "1234", "Custom value", "Value")) compose.onNodeWithText(text).assertExists()
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aLongPlaylistNameWrapsInARowAndEndsWithAnEllipsisInThePicker() {
        val files = LibraryFiles(temporary.root)
        val name = "Playlist title ".repeat(20).dropLast(1) + "!"
        savePlaylist(files, name, emptyList())
        val library = open(files)
        compose.waitUntil(10_000) { library.playlists.value.playlists.isNotEmpty() }
        val playlist = library.playlists.value.playlists.single()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.8f)) {
                    Column {
                        PersonalPlaylistRow(playlist) { }
                        PlaylistPicker(library) {}
                    }
                }
            }
        }
        val titles = compose.onAllNodesWithText(playlist.name, useUnmergedTree = true)
        assertEquals(1, titles.fetchSemanticsNodes().size)
        // Rainbrook ADR 0044 item 51: from this text size, a row has no line limit.
        val row = layout(titles[0])
        assertTrue(row.lineCount > 2)
        assertFalse(row.isLineEllipsized(row.lineCount - 1))
        compose.runOnIdle { library.selectPlaylist(listOf(privateTrack())) }
        assertEquals(2, titles.fetchSemanticsNodes().size)
        assertTwoLines(titles[1])
    }

    private fun layout(node: androidx.compose.ui.test.SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        return layouts.single()
    }

    private fun assertTwoLines(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
        val layout = layout(node)
        assertTrue(layout.lineCount in 1..2)
        assertTrue(layout.isLineEllipsized(layout.lineCount - 1))
    }

    private fun open(files: LibraryFiles, filter: String = ""): LibraryContent = compose.runOnUiThread {
        LibraryContent(files, { _, _, _ -> error("Unexpected request") }, { 0 }, { 1800000000 },
            Dispatchers.Main.immediate, Dispatchers.Main.immediate, owner.lifecycle, MutableStateFlow(filter), language = MutableStateFlow("en"))
            .also { store.put("library", it) }
    }

    private fun privateTrack(): LibraryTrack = LibraryModel().use { model ->
        model.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
        model.view("en").allTracks.single().copy(artworkUrl = null)
    }

    private fun savePlaylist(files: LibraryFiles, name: String, tracks: List<LibraryTrack>) {
        PlaylistsModel().use { playlists ->
            val entries = tracks.mapIndexed { index, track -> PersonalPlaylistEntry("entry-$index", track) }
            val effects = playlists.update(PlaylistsEvent.Create("playlist", name, entries, 0uL))
            files.savePlaylists(effects.filterIsInstance<PlaylistsEffect.SavePlaylists>().single().json)
        }
    }
}
