package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverLoader
import org.rainbrook.rainbrook.cover.CoverTestServer
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.createCoverLoader
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.MenuEntry
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import org.rainbrook.rainbrook.page.FeedPageModel
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.LibraryBinding
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w601dp-h900dp")
class EntityArtworkUiTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private val main = Dispatchers.Main
    private val scope = CoroutineScope(main)
    private val failed = HttpResult(404, byteArrayOf())

    @Before fun useLocalCoverLoader() {
        CoverLoader.testLoader = createCoverLoader(RuntimeEnvironment.getApplication(), temporary.newFolder())
    }

    @After fun cleanup() {
        CoverLoader.testLoader?.shutdown()
        CoverLoader.testLoader = null
        store.clear()
        scope.cancel()
    }

    @Test fun feedArtistHeaderUsesListedAndClaimedWorks() {
        val fixture = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until fixture.length()).map(fixture::getJSONObject)
            .single { it.getString("name") == "artist-publisher-works" }.getJSONArray("steps")
        var next = 1
        val model = FeedPageModel(FeedPageKind.ARTIST_PUBLISHER, "pub", { _, _, _ ->
            val body = steps.getJSONObject(next++).getJSONObject("event").getJSONObject("body")
            val feed = body.getJSONObject("data")
            feed.remove("image_url")
            val works = feed.getJSONArray("publisher")
            for (index in 0 until works.length()) {
                val work = works.getJSONObject(index)
                when (work.getString("music_feed_guid")) {
                    "r1" -> work.put("remote_feed_image_url", image("a"))
                    "r6" -> work.put("remote_feed_image_url", image("b"))
                }
            }
            HttpResult(200, body.toString().toByteArray())
        }, MutableStateFlow(options()), { 0L }, scope, main, main, language = MutableStateFlow("en"))
        try {
            val library = library()
            show { PublisherPageScreen(Page.ArtistPublisher("pub", "Kiza G"), model, {}, {}, {}, library,
                {}, { _, _ -> }, { emptyList() }, emptyFlow(), {}) }
            assertMosaic()
        } finally {
            model.close()
        }
    }

    @Test fun curatorPageHasTheHeadingPlaylistsAndTheClaimNote() {
        val fixture = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until fixture.length()).map(fixture::getJSONObject)
            .single { it.getString("name") == "curator-works" }.getJSONArray("steps")
        val body = steps.getJSONObject(1).getJSONObject("event").getJSONObject("body").toString().toByteArray()
        val model = FeedPageModel(FeedPageKind.CURATOR, "cur", { _, _, _ -> HttpResult(200, body) },
            MutableStateFlow(options()), { 0L }, scope, main, main, language = MutableStateFlow("en"))
        try {
            val library = library()
            show { PublisherPageScreen(Page.Curator("cur", "Curator C"), model, {}, {}, {}, library,
                {}, { _, _ -> }, { emptyList() }, emptyFlow(), {}) }
            val note = linkStateView(LinkState.CLAIM, "en").helpText
            // The rows of this page go in this sequence: heading, playlists, heading, claims, note.
            val tops = listOf("Playlists", "List One", "List Three", "Claims", "List Two", note).map { text ->
                compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value
            }
            assertEquals(tops.sorted(), tops)
            compose.onNode(isHeading() and hasText("Playlists")).assertExists()
        } finally {
            model.close()
        }
    }

    @Test fun nameOnlyArtistHeaderUsesRecentReleaseRows() {
        val rows = listOf("a", "b").joinToString(",") { id ->
            """{"feed_guid":"$id","title":"Release $id","feed_url":"https://feed.example/$id",
                "image_url":"${image(id)}","copy_count":0,"created_at":0,"updated_at":0,"explicit":false}"""
        }
        val body = """{"meta":{"api_version":"v1","node_pubkey":"node"},"data":[$rows],
            "pagination":{"has_more":false}}""".toByteArray()
        val model = ArtistNamePageModel("name:ada", { _, _, _ -> HttpResult(200, body) },
            MutableStateFlow(options()), MutableStateFlow(""), { true }, { 0L }, scope, main, main, language = MutableStateFlow("en"))
        try {
            val library = library()
            show { ArtistNameScreen(Page.ArtistName("name:ada", "Ada"), model, {}, {}, library,
                {}, { _, _ -> }, { emptyList() }, emptyFlow(), {}) }
            assertMosaic()
        } finally {
            model.close()
        }
    }

    @Test fun libraryArtistRowUsesSavedReleaseCovers() {
        showLibrary(LibrarySegment.Artists, LibraryLayout.Rows)
        assertMosaic()
    }

    @Test fun libraryArtistTileUsesSavedReleaseCovers() {
        showLibrary(LibrarySegment.Artists, LibraryLayout.Tiles)
        assertMosaic()
    }

    @Test fun failedOwnImageShowsTheMosaicAndNewArtworkStartsWithItsOwnImage() {
        val secondRequested = CountDownLatch(1)
        val release = CountDownLatch(1)
        CoverTestServer {
            if (it.requestURI.path == "/second") {
                secondRequested.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
            it.sendResponseHeaders(404, -1)
        }.use { server ->
            val mosaic = EntityCoverArt.Mosaic(listOf(null, null, null, null))
            val artwork = mutableStateOf(EntityCoverArt.Image(server.cover("/first"), next = mosaic))
            show { EntityArtworkView(artwork.value, 96.dp, Color.Blue, shape = RectangleShape) {} }
            try {
                assertMosaic()
                compose.runOnIdle { artwork.value = EntityCoverArt.Image(server.cover("/second"), next = mosaic) }
                compose.onNodeWithTag("entity-artwork-mosaic", useUnmergedTree = true).assertDoesNotExist()
                compose.waitUntil(5_000) { secondRequested.count == 0L }
            } finally {
                release.countDown()
            }
            assertMosaic()
        }
    }

    @Test fun personalPlaylistRowUsesEntryCovers() {
        showLibrary(LibrarySegment.Playlists)
        assertMosaic()
    }

    @Test fun personalPlaylistHeaderUsesEntryCovers() {
        val library = library()
        show { PersonalPlaylistScreen(Page.PersonalPlaylist("list", "Saved tracks"), library, {}, {}, { _, _ -> }) }
        assertMosaic()
    }

    private fun showLibrary(segment: LibrarySegment, layout: LibraryLayout = LibraryLayout.Rows) {
        val library = library()
        show { LibraryRoot(LibraryState(segment = segment).choose(MenuEntry.View(layout)), library, rememberLazyListState(), {}, {}) }
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent { MaterialTheme { content() } }

    private fun assertMosaic() {
        val mosaic = compose.onNodeWithTag("entity-artwork-mosaic", useUnmergedTree = true)
        val cells = compose.onAllNodesWithTag("entity-artwork-cell", useUnmergedTree = true)
        compose.waitUntil(5_000) { cells.fetchSemanticsNodes().size == 4 }
        cells.assertCountEquals(4)
        assertFalse(mosaic.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription))
        val square = mosaic.getUnclippedBoundsInRoot()
        val (topLeft, topRight, bottomLeft, bottomRight) = (0..3).map { cells[it].getUnclippedBoundsInRoot() }
        assertEquals((square.right - square.left).value, (square.bottom - square.top).value, .01f)
        assertEquals(square.left, topLeft.left)
        assertEquals(square.top, topLeft.top)
        assertEquals(topLeft.right, topRight.left)
        assertEquals(topLeft.bottom, bottomLeft.top)
        assertEquals(topRight.bottom, bottomRight.top)
        assertEquals(bottomLeft.right, bottomRight.left)
        assertEquals(square.right, bottomRight.right)
        assertEquals(square.bottom, bottomRight.bottom)
    }

    private fun options() = nodeOptions(200u, """{"capabilities":["artist_newest"]}""".toByteArray())

    private fun image(id: String) = "http://127.0.0.1:1/$id.png"

    private fun library(): LibraryContent {
        val files = LibraryFiles(temporary.newFolder())
        val stored = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes()
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(stored, null))
            val release = seed.view("en").releases.first()
            val track = release.tracks.first()
            val entries = listOf("a", "b").map { id ->
                PersonalPlaylistEntry(id, track.copy(feedGuid = id, trackGuid = id, artworkUrl = image(id)))
            }
            LibraryModel().use { model ->
                LibraryBinding(model, files).update(entries.map { entry ->
                    LibraryEvent.AddRelease(release.copy(feedGuid = entry.id, artist = "Ada",
                        artistInputs = LibraryArtistInputs("Ada", null, emptyList()), artworkUrl = image(entry.id),
                        tracks = listOf(entry.track)))
                })
            }
            PlaylistsModel().use { model ->
                val effects = model.update(PlaylistsEvent.Create("list", "Saved tracks", entries, 0uL))
                files.savePlaylists(effects.filterIsInstance<PlaylistsEffect.SavePlaylists>().single().json)
            }
        }
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        return LibraryContent(files, { _, _, _ -> failed }, { 0L }, { 1_800_000_000L }, main, main,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null), language = MutableStateFlow("en")).also { store.put("library", it) }
    }
}
