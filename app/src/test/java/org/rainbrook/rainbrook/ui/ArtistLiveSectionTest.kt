package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.live.MyStationsSegment
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import org.rainbrook.rainbrook.page.FeedPageModel
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.LiveTabBinding
import org.rainbrook.rainbrook.search.NodeOptionsModel
import org.rainbrook.rainbrook.search.SearchModel
import org.rainbrook.rainbrook.station.StationStore
import org.rainbrook.rainbrook.station.StationValues
import org.rainbrook.rainbrook.station.StationsModel
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

/** The **Live** section of the two artist pages (Rainbrook ADR 0058 item 34). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w400dp-h1400dp")
class ArtistLiveSectionTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private val main = Dispatchers.Main
    private val scope = CoroutineScope(main)
    private val played = mutableListOf<LiveTabRow>()
    private val opened = mutableListOf<Page>()

    @After fun cleanup() {
        store.clear()
        scope.cancel()
    }

    private val works: JSONObject = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
        .getJSONArray("cases").let { cases -> (0 until cases.length()).map(cases::getJSONObject) }
        .single { it.getString("name") == "artist-publisher-works" }.getJSONArray("steps")
        .getJSONObject(1).getJSONObject("event").getJSONObject("body")
        .put("pagination", JSONObject().put("has_more", false))

    /** The node answers the read of the publisher feed and the read of the releases of a name. */
    private val http = { url: String, _: String?, _: org.rainbrook.rainbrook.relay.Abort ->
        val body = if ("by-name" in url || "artist_key" in url) release else works.toString()
        HttpResult(200, body.toByteArray())
    }
    private val release = """{"meta":{"api_version":"v1","node_pubkey":"node"},"data":[{"feed_guid":"r1","title":"Name Release",
        "feed_url":"https://feed.example/r1","copy_count":0,"created_at":0,"updated_at":0,"explicit":false}],
        "pagination":{"has_more":false}}"""

    private fun row(id: String, feed: String, section: LiveTabSection) = LiveTabRow(
        isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false, id = id, section = section,
        feedGuid = feed, title = "Item $id", feedTitle = "Show $id", imageUrl = null, scheduledStart = 1_800_000_600,
        scheduledEnd = null, streamUrl = null, candidates = emptyList(), liveValues = emptyList(),
        showsLiveDot = section == LiveTabSection.LIVE_NOW, canPlay = section == LiveTabSection.LIVE_NOW, versions = emptyList())

    private val tab = MutableStateFlow(LiveTabList("https://node.example").use { it.view("en") }.copy(
        liveNow = listOf(row("now", "r1", LiveTabSection.LIVE_NOW), row("other", "not-followed", LiveTabSection.LIVE_NOW)),
        startingSoon = listOf(row("soon", "r1", LiveTabSection.STARTING_SOON))))

    private fun library(): LibraryContent {
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        return LibraryContent(LibraryFiles(temporary.newFolder()), http, { 0L }, { 1_800_000_000L }, main, main,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(options()), language = MutableStateFlow("en"))
            .also { store.put("library", it) }
    }

    /** Follows the artist of the page, and proves the section, its position and its rows. */
    private fun checkSection(library: LibraryContent, follow: Follow, title: String, firstSection: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(firstSection).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Live").assertDoesNotExist()
        library.follow(follow)
        library.readFollowedFeeds()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Item now").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(isHeading() and hasText("Live")).assertExists()
        compose.onNodeWithText("Item other").assertDoesNotExist()
        val tops = listOf(title, "Live", "Item now", "Item soon", firstSection)
            .map { compose.onAllNodesWithText(it)[0].getUnclippedBoundsInRoot().top.value }
        assertEquals(tops.sorted(), tops)

        compose.onNodeWithText("Item now").assertHasNoClickAction()
        compose.onNodeWithContentDescription("Play, Item now").assertHasClickAction().performClick()
        assertEquals(listOf("now"), played.map { it.id })
        compose.onNodeWithText("Item soon").performClick()
        assertEquals(listOf<Page>(Page.Release("r1", "Show soon")), opened)
        assertEquals(1, played.size)

        // A new view of the Live tab changes the section.
        tab.value = tab.value.copy(liveNow = emptyList(), startingSoon = emptyList())
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Item now").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Live").assertDoesNotExist()
    }

    @Test fun theArtistPageShowsTheLiveItemsOfTheFollowBeforeTheReleases() {
        val library = library()
        val model = FeedPageModel(FeedPageKind.ARTIST_PUBLISHER, "pub", http, MutableStateFlow(options()), { 0L }, scope, main, main,
            language = MutableStateFlow("en"))
        try {
            compose.setContent { MaterialTheme {
                PublisherPageScreen(Page.ArtistPublisher("pub", "Kiza G"), model, {}, { opened += it }, {}, library, {},
                    { _, _ -> }, { emptyList() }, tab) { played += it }
            } }
            val title = requireNotNull(works.getJSONObject("data").getString("title"))
            compose.waitUntil(5_000) { model.views.value.works?.sections?.isNotEmpty() == true }
            checkSection(library, Follow(FollowKind.ARTIST_PUBLISHER, "pub", "Kiza G"), title,
                model.views.value.works!!.sections.first().title)
        } finally { model.close() }
    }

    @Test fun theNamePageShowsTheLiveItemsOfTheFollowBeforeTheReleases() {
        val library = library()
        val model = ArtistNamePageModel("name:ada", http, MutableStateFlow(options()), MutableStateFlow(""), { true },
            { 0L }, scope, main, main, language = MutableStateFlow("en"))
        try {
            compose.setContent { MaterialTheme {
                ArtistNameScreen(Page.ArtistName("name:ada", "Ada"), model, {}, { opened += it }, library, {},
                    { _, _ -> }, { emptyList() }, tab) { played += it }
            } }
            compose.waitUntil(5_000) { model.views.value.sections.isNotEmpty() }
            checkSection(library, Follow(FollowKind.ARTIST_NAME, "name:ada", "Ada"), "Ada",
                model.views.value.sections.first().title)
        } finally { model.close() }
    }

    /** The listener did not open the Live tab in this run, so only the page can start the read of the live items. */
    @Test fun anArtistPageReadsTheLiveItemsWithNoEarlierOpenOfMyStations() {
        // `waitForIdle` runs the main looper, because this test shows no Compose content.
        val library = library()
        val follow = Follow(FollowKind.ARTIST_PUBLISHER, "pub", "Kiza G")
        library.follow(follow)
        library.readFollowedFeeds()
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val urls = java.util.concurrent.CopyOnWriteArrayList<String>()
        val items = requireNotNull(javaClass.getResource("/live/now.json")).readText().replace("\"f\"", "\"r1\"")
        val live = LiveModel(LiveTabBinding(LiveTabList("https://node.example")) { 1_000_000L }, MyStationsSegment,
            { url, _, _ -> urls += url; HttpResult(200, items.toByteArray()) },
            { 0L }, { 1_000_000L }, scope, main, main, owner.lifecycle, MutableStateFlow("en"))
        var rows = emptyList<LiveTabRow>()
        var page: Job? = null
        StationList("https://node.example").use { stations ->
            try {
                live.observe(library.views, MutableStateFlow(stations.view("en")), MutableStateFlow(null), MutableStateFlow(""))
                compose.waitUntil(5_000) { compose.waitForIdle(); "r1" in library.views.value.followedFeeds }
                compose.waitForIdle()
                assertEquals("Without a page, the model sends no request.", emptyList<String>(), urls)

                page = scope.launch { library.liveRows(follow, live.viewsWhileShown).collect { rows = it } }
                compose.waitUntil(5_000) { compose.waitForIdle(); rows.isNotEmpty() }
                assertEquals("a", rows.first().id)
                assertEquals("r1", rows.first().feedGuid)
            } finally { page?.cancel(); live.close() }
        }
    }

    @Test fun catalogScreensShowTheOptionsErrorAndTryAgain() {
        val base = "https://node.example"
        val rule = "musicindex ADR 0125 R-API-4"
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val language = MutableStateFlow("en")
        var requests = 0
        val catalog: ListHttp = { url, _, _ ->
            if (url == nodeOptionsUrl(base)) {
                if (++requests == 1) HttpResult(500, byteArrayOf())
                else HttpResult(200, """{"capabilities":["artist_newest","artist_role_filter","artist_row_release_artist"]}""".toByteArray())
            } else HttpResult(200, release.toByteArray())
        }
        val options = NodeOptionsModel(base, catalog, { 0L }, scope, main, main, language)
        val search = SearchModel(catalog, { 0L }, main, main, owner.lifecycle, base = base, language = language, optionsModel = options)
        store.put("search", search)
        val library = library()
        val stationStore = StationStore(object : StationValues {
            override fun read(key: String): String? = null
            override fun write(json: String, selected: String?) = Unit
        })
        val stations = StationsModel(stationStore.load(base, "en"), stationStore, catalog, { 0L }, scope, main, main, language)
        val live = LiveModel(LiveTabBinding(LiveTabList(base)) { 1_000_000L }, MyStationsSegment, catalog,
            { 0L }, { 1_000_000L }, scope, main, main, owner.lifecycle, language, base)
        live.observe(library.views, stations.views, options.options, MutableStateFlow(""), base = base, nodeOptions = options)
        val artist = ArtistNamePageModel("name:ada", catalog, options.options, MutableStateFlow(""), NodeOptions::artistNewest,
            { 0L }, scope, main, main, index = base, language = language, nodeOptions = options)
        var screen by mutableIntStateOf(0)
        try {
            options.open()
            compose.setContent {
                MaterialTheme {
                    val browseStates = BrowseTab.entries.map { it to rememberLazyListState() }.toMap()
                    when (screen) {
                        0 -> BrowseTabs(search, browseStates, {}, {})
                        1 -> SearchRoot(search, library, rememberLazyListState(), browseStates, {}, {})
                        2 -> LiveRoot(stations, rememberLazyListState(), {}, {}, {}, live, library, {}, {})
                        else -> ArtistNameScreen(Page.ArtistName("name:ada", "Ada"), artist, {}, {}, library,
                            {}, { _, _ -> }, { emptyList() }, tab, {})
                    }
                }
            }
            compose.waitUntil(5_000) { options.views.value.state is NodeOptionsState.Failed }
            val failure = (options.views.value.state as NodeOptionsState.Failed).text
            repeat(4) { next ->
                compose.runOnIdle {
                    if (next == 1) search.submit("rain")
                    screen = next
                }
                compose.onNodeWithText(failure).assertIsDisplayed()
                compose.onNodeWithText("Try Again").assertIsDisplayed()
            }
            compose.onNodeWithText("Try Again").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Name Release").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Name Release").assertIsDisplayed()
            compose.onNodeWithText("Try Again").assertDoesNotExist()
            assertEquals(rule, 2, requests)
        } finally {
            artist.close()
            live.close()
            stations.close()
            options.close()
        }
    }

    private fun options() = nodeOptions(200u, """{"capabilities":["artist_newest"]}""".toByteArray())
}
