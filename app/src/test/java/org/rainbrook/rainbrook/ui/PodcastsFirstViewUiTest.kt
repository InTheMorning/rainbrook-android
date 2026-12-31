package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverLoader
import org.rainbrook.rainbrook.cover.CoverTestServer
import org.rainbrook.rainbrook.cover.createCoverLoader
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.live.LiveSegmentStore
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.BrowseTab
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.LiveTabBinding
import org.rainbrook.rainbrook.search.testSearchModel
import org.rainbrook.rainbrook.station.MemoryStationValues
import org.rainbrook.rainbrook.station.StationStore
import org.rainbrook.rainbrook.station.StationsModel
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.LiveSegment
import uniffi.musicindex_ffi.LiveTabList
import uniffi.musicindex_ffi.StationEvent
import uniffi.musicindex_ffi.StationList

/**
 * Podcasts from the first view with fixed data: the three Live segments before an answer, the note after a 404, and
 * the browse tab Podcasts (musicindex ADR 0140 R-LIVETAB-1 items 3 and 4, ADR 0149 R-PODSEARCH-4).
 * The tests write the shots to app/build/shots/podcasts-first-view.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PodcastsFirstViewUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var covers: CoverTestServer
    private val store = ViewModelStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val empty = """{"data":[],"pagination":{"has_more":false,"cursor":null,"limit":200},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
    private val show = """{"data":[{"feed_guid":"s1","title":"Show One","copy_count":0,"created_at":0,"explicit":false,
        "feed_url":"https://feed.example/s1","updated_at":0}],"pagination":{"has_more":false,"cursor":null,"limit":100},
        "meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
    private val note = "This index has no podcasts."

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private object NoSegment : LiveSegmentStore {
        override fun read(): LiveSegment? = null
        override fun set(segment: LiveSegment) = Unit
    }

    @Before fun useLocalCoverLoader() {
        covers = CoverTestServer { it.sendResponseHeaders(404, -1) }
        CoverLoader.testLoader = createCoverLoader(RuntimeEnvironment.getApplication(), temporary.newFolder())
    }

    @After fun cleanup() {
        CoverLoader.testLoader?.shutdown()
        CoverLoader.testLoader = null
        covers.close()
        store.clear()
        scope.cancel()
    }

    private fun await(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "The screen did not reach the state in 15 s: $what" }
            compose.waitForIdle()
            ShadowLooper.idleMainLooper()
        }
    }

    /** A tray segment reads only its spoken label, so a segment has a content description and no text. */
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true))
        .fetchSemanticsNodes().isNotEmpty()

    private fun shot(name: String) {
        val folder = File("build/shots/podcasts-first-view").apply { mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun library(lifecycle: Lifecycle) = LibraryContent(LibraryFiles(temporary.newFolder()),
        { _, _, _ -> throw IOException("No network in the test") }, { System.currentTimeMillis() }, { 1_800_000_000 },
        Dispatchers.Main, Dispatchers.Main, lifecycle, MutableStateFlow(""), MutableStateFlow(null),
        privateHttp = { throw IOException("No network in the test") }, language = MutableStateFlow("en")).also { store.put("library", it) }

    private fun liveBody(url: String) = javaClass.getResourceAsStream("/live/" + when {
        "view=upcoming" in url -> "upcoming"
        "status=ended" in url -> "ended"
        else -> "now"
    } + ".json")!!.bufferedReader().use {
        it.readText().replace("https://image.example/cover.jpg", covers.cover().url).toByteArray()
    }

    /** Shows the Live tab. Each request of the tab goes to [http]. */
    private fun live(http: ListHttp, playingStation: String? = null, prepare: (StationList) -> Unit = {},
        onPage: (Page) -> Unit = {},
        check: (opened: List<String?>) -> Unit) {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val stationStore = StationStore(MemoryStationValues())
        val stations = StationsModel(stationStore.load("https://node.example", "en").also(prepare), stationStore,
            { _, _, _ -> throw IOException("No network in the test") }, { System.currentTimeMillis() }, scope,
            Dispatchers.Main, Dispatchers.IO, language = MutableStateFlow("en"))
        val unixSeconds = { System.currentTimeMillis() / 1000 }
        val live = LiveModel(LiveTabBinding(LiveTabList("https://node.example"), unixSeconds), NoSegment, http,
            { System.currentTimeMillis() }, unixSeconds, scope, Dispatchers.Main, Dispatchers.IO, lifecycle, language = MutableStateFlow("en"))
        val library = library(lifecycle)
        live.observe(library.views, stations.views, MutableStateFlow(null), MutableStateFlow(""))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val opened = mutableListOf<String?>()
        try {
            controller.get().setContent { RainbrookTheme {
                LiveRoot(stations, rememberLazyListState(), {}, { opened.add(it) }, {}, live, library, {}, onPage, playingStation)
            } }
            check(opened)
        } finally {
            controller.closeComposeActivity()
            live.close()
        }
    }

    /** R-LIVETAB-1 item 3: the three segments show at the first frame, before an answer of the index. */
    @Test fun theLiveTabShowsTheThreeSegmentsBeforeAnAnswer() {
        val answer = CountDownLatch(1)
        try {
            live({ _, _, _ -> answer.await(); HttpResult(200, empty) }) {
                compose.waitForIdle()
                for (segment in listOf("My Stations", "Music", "Podcasts")) {
                    compose.onAllNodesWithContentDescription(segment).assertCountEquals(1)
                }
                shot("live-first-frame")
            }
        } finally { answer.countDown() }
    }

    @Test fun myStationsOmitsNewFromYourArtists() = live({ url, _, _ -> HttpResult(200, liveBody(url)) }) {
        compose.onNodeWithContentDescription("My Stations").performSemanticsAction(SemanticsActions.OnClick)
        await("the Stations section") { shows("Add Station") }
        compose.onAllNodesWithText("New from your artists").assertCountEquals(0)
    }

    /** ADR 0012 R-LOOK-2 item 9: a row is on a card, and the page color shows at the two sides of the card. */
    private fun checkCard(row: String, dark: Boolean) {
        val root = compose.onRoot().captureToImage().toPixelMap()
        val bounds = compose.onAllNodesWithText(row)[0].fetchSemanticsNode().boundsInRoot
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val y = bounds.center.y.toInt()
        fun at(dp: Int) = root[(dp * density).toInt(), y]
        val page = if (dark) Color.Black else Color(0xFFF2F2F7)
        val card = if (dark) Color(0xFF1C1C1E) else Color.White
        val message = "ADR 0012 R-LOOK-2 item 9: a row of Live is in a card. Use CardRow for $row."
        assertTrue(message, at(8).near(page) && at(20).near(card) && at(411 - 8).near(page) && at(411 - 20).near(card))
    }

    private fun checkMusicCards(dark: Boolean, name: String) = live({ url, _, _ -> HttpResult(200, liveBody(url)) }) {
        await("the live rows") { shows("Followed feed") }
        checkCard("Followed feed", dark)
        shot("live-music-$name")
    }

    @Test fun musicRowsAreInCards() = checkMusicCards(dark = false, "light")

    @Test @Config(qualifiers = "+night") fun musicRowsAreInCardsInDark() = checkMusicCards(dark = true, "dark")

    @Test fun firstLiveHeadingsHaveTheSameGapBelowTheTray() = live({ url, _, _ -> HttpResult(200, liveBody(url)) }) {
        fun trayGap(segment: String, heading: String): Float {
            val traySegment = compose.onNodeWithContentDescription(segment)
            traySegment.performClick()
            val matcher = hasText(heading) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
            await(heading) {
                compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() &&
                    (segment == "My Stations" || shows("Starting soon"))
            }
            val top = compose.onNode(matcher).fetchSemanticsNode().boundsInRoot.top
            return top - traySegment.fetchSemanticsNode().boundsInRoot.bottom
        }
        val musicGap = trayGap("Music", "Live now")
        val start = PageDates.startTime(1003600L, System.currentTimeMillis() / 1000, labelLocale("en", Locale.getDefault()))
        compose.onNodeWithText(uniffi.musicindex_ffi.startTimeText(start, "en")).assertExists()
        val stationsGap = trayGap("My Stations", "Stations")
        assertEquals(stationsGap, musicGap, 0f)
        assertEquals(stationsGap, trayGap("Podcasts", "Live now"), 0f)
    }

    private fun checkStationCards(dark: Boolean, name: String) = live({ url, _, _ -> HttpResult(200, liveBody(url)) },
        prepare = { list ->
            list.update(StationEvent.AddTyped("first", "Test Station", "https://test-station.example/live", "", ""))
            list.update(StationEvent.Select("first"))
        }) {
        val context = RuntimeEnvironment.getApplication()
        compose.onNodeWithContentDescription(context.getString(R.string.live_my_stations))
            .performSemanticsAction(SemanticsActions.OnClick)
        val noFollows = context.getString(R.string.live_no_follows)
        await("the station") { shows("Test Station") }
        compose.waitForIdle()
        checkCard("Test Station", dark)
        shot("live-stations-$name")
        // At a large text size, the text is below the visible part of the list.
        await("the text of the empty follows") {
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
            shows(noFollows)
        }
        checkCard(noFollows, dark)
        shot("live-stations-$name-end")
    }

    @Test fun stationsAreInCards() = checkStationCards(dark = false, "light")

    @Test @Config(qualifiers = "+night") fun stationsAreInCardsInDark() = checkStationCards(dark = true, "dark")

    @Test @Config(qualifiers = "fr-rFR-w411dp-h891dp", fontScale = 2f) fun stationsAreInCardsWithLargeFrenchText() =
        checkStationCards(dark = false, "french-large")

    @Test fun anEmptyStationListShowsItsText() = live({ url, _, _ -> HttpResult(200, liveBody(url)) }) {
        compose.onNodeWithContentDescription("My Stations").performSemanticsAction(SemanticsActions.OnClick)
        await("the text of the empty list") { shows("Add a station to play.") }
    }

    /** ADR 0012 R-LOOK-2 item 8. */
    @Test fun aScrollOfLiveMakesTheTitleSmall() = live({ url, _, _ -> HttpResult(200, liveBody(url)) }, prepare = { list ->
        repeat(30) { list.update(StationEvent.AddTyped("s$it", "Station $it", "https://s$it.example/live", "", "")) }
    }) {
        fun titleSize(): Float {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("Live").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
            return results.single().layoutInput.style.fontSize.value
        }
        compose.onNodeWithContentDescription("My Stations").performSemanticsAction(SemanticsActions.OnClick)
        await("the stations") { shows("Station 0") }
        assertEquals(34f, titleSize())
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(20)
        assertEquals(17f, titleSize())
        list.performScrollToIndex(0)
        assertEquals(34f, titleSize())
    }

    /** R-LIVETAB-1 item 4: after a 404 for the group podcast, Podcasts shows the note and no list error. */
    @Test fun aLivePodcast404ShowsTheNote() = live({ url, _, _ ->
        if ("/podcast/" in url) HttpResult(404, ByteArray(0)) else HttpResult(200, liveBody(url))
    }) {
        compose.onNodeWithContentDescription("Podcasts").performSemanticsAction(SemanticsActions.OnClick)
        await("the note") { shows(note) }
        compose.onAllNodesWithText("Try Again").assertCountEquals(0)
        compose.onAllNodesWithText("Nothing is live or starting soon.").assertCountEquals(0)
        compose.onAllNodes(hasText("Podcasts") or hasContentDescription("Podcasts")).assertCountEquals(1)
    }

    /** The emulator walk heard "Add, title. Add. Button". The Add button of a live row reads its name one time. */
    @Test fun aLiveAddButtonReadsItsNameOneTime() = live({ url, _, _ -> HttpResult(200, liveBody(url)) }) {
        compose.onNodeWithContentDescription("Music").performSemanticsAction(SemanticsActions.OnClick)
        val add = hasContentDescription("Add, ", substring = true)
        await("an Add button") { compose.onAllNodes(add).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(add).fetchSemanticsNodes().forEach { node ->
            assertTrue(node.config.toString(), node.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty())
        }
    }

    @Test fun anAddedMusicRowShowsTheCheckAndLinksToTheRelease() {
        val pages = mutableListOf<Page>()
        live({ url, _, _ ->
            HttpResult(200, liveBody(url).decodeToString().replace("Followed feed", "Feed title").encodeToByteArray())
        }, onPage = { pages.add(it) }) {
            compose.onNodeWithContentDescription("Music").performClick()
            await("the Add control") { shows("Add, Feed title") }
            compose.onNodeWithContentDescription("Add, Feed title").performClick()
            val added = compose.onAllNodesWithContentDescription("Added, Feed title")
            await("the check mark") { added.fetchSemanticsNodes().size == 1 }
            compose.onAllNodesWithText("Added", useUnmergedTree = true).assertCountEquals(0)
            compose.onNodeWithText("Feed title").performClick()
            compose.runOnIdle { assertEquals(listOf(Page.Release("f", "Feed title")), pages) }
        }
    }

    @Test fun thePlayingStationUsesThePlaybackId() = live({ url, _, _ -> HttpResult(200, liveBody(url)) },
        playingStation = "second", prepare = { list ->
            list.update(StationEvent.AddTyped("first", "First", "https://first.example/live", "", ""))
            list.update(StationEvent.AddTyped("second", "Second", "https://second.example/live", "", ""))
            list.update(StationEvent.Select("first"))
        }) {
        compose.onNodeWithContentDescription("My Stations").performClick()
        compose.onNode(hasClickAction() and hasText("Second") and hasText("Playing")).assertExists()
        compose.onNode(hasClickAction() and hasText("First") and hasText("Playing")).assertDoesNotExist()
    }

    @Test fun theHeaderPlusOpensTheEmptyEditor() = live({ url, _, _ -> HttpResult(200, liveBody(url)) }) { opened ->
        compose.onNodeWithContentDescription("My Stations").performClick()
        val plus = compose.onNodeWithContentDescription("Add Station")
        val heading = compose.onNodeWithText("Stations")
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val target = plus.fetchSemanticsNode().boundsInRoot
        assertTrue(target.width >= 48 * density && target.height >= 48 * density)
        assertTrue(target.left > heading.fetchSemanticsNode().boundsInRoot.right)
        plus.performClick()
        assertEquals(listOf<String?>(null), opened)
        compose.onAllNodesWithText("Add Station").assertCountEquals(0)
        compose.onAllNodesWithText("A tap on a station plays it. The more button edits it.").assertCountEquals(0)
    }

    /** Shows Search with no query on the browse tab Podcasts. The recent shows request gets [podcasts]. */
    private fun browse(podcasts: HttpResult, check: (opened: MutableList<Page>) -> Unit) {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val model = testSearchModel(store, lifecycle) { url, _, _ -> if ("/podcast/v1/feeds/recent" in url) podcasts else HttpResult(200, empty) }
        val library = library(lifecycle)
        val opened = mutableListOf<Page>()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme {
                SearchRoot(model, library, rememberLazyListState(), BrowseTab.entries.associateWith { rememberLazyListState() },
                    { opened.add(it) }, {})
            } }
            await("the browse tabs") { shows("Podcasts") }
            compose.onNodeWithContentDescription("Podcasts").performSemanticsAction(SemanticsActions.OnClick)
            check(opened)
        } finally { controller.closeComposeActivity() }
    }

    /** R-PODSEARCH-4 items 1 and 2: the tab lists the shows, and a tap opens the show page in the group podcast. */
    @Test fun theBrowseTabListsTheShows() = browse(HttpResult(200, show)) { opened ->
        await("the show row") { shows("Show One") }
        shot("browse-podcasts")
        compose.onNodeWithText("Show One").performClick()
        compose.waitForIdle()
        assertEquals(listOf(Page.Podcast("s1", null, "Show One")), opened)
    }

    /** R-PODSEARCH-4 item 3: a 404 gives the note in the tab and no list error. */
    @Test fun aBrowse404ShowsTheNote() = browse(HttpResult(404, ByteArray(0))) { _ ->
        await("the note") { shows(note) }
        compose.onAllNodesWithText("Try Again").assertCountEquals(0)
    }
}
