package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.boost.BoostOverrideStore
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.boost.BoostSettingsStore
import org.rainbrook.rainbrook.boost.SpendingLimitStore
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.download.DownloadFiles
import org.rainbrook.rainbrook.download.DownloadTasks
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryRowModel
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.player.DownloadSettingsStore
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageScreenState
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.LibraryBinding
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.DownloadJob
import uniffi.musicindex_ffi.DownloadNetwork
import uniffi.musicindex_ffi.ExistingTask
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.downloadSettingsView
import uniffi.musicindex_ffi.libraryItemWordWithReason
import uniffi.musicindex_ffi.FeedPageHeader
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageRow
import uniffi.musicindex_ffi.FollowKind
import uniffi.musicindex_ffi.LibraryEvent
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.PageKind
import uniffi.musicindex_ffi.UndoPillTime
import uniffi.musicindex_ffi.pageActions
import uniffi.musicindex_ffi.LibraryModel
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PersonalPlaylistEntry
import uniffi.musicindex_ffi.PlaylistsEffect
import uniffi.musicindex_ffi.PlaylistsEvent
import uniffi.musicindex_ffi.PlaylistsModel
import uniffi.musicindex_ffi.PodcastView
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.rowLines
import uniffi.musicindex_ffi.rowListeningLook

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w600dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryPodcastsUiTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private var state by mutableStateOf(LibraryState())
    private var fontScale by mutableStateOf(1f)
    private var nav by mutableStateOf(NavState(selected = Destination.Library))
    private val musicPubDate = 1_694_656_819L

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @After fun cleanup() = store.clear()

    @Test fun newIsTheFirstSegmentAndPodcastsIsTheSixth() {
        openLibrary()
        val labels = listOf("New", "Artists", "Releases", "Tracks", "Playlists", "Podcasts")
        labels.forEachIndexed { index, label ->
            assertEquals(index, tab(label).fetchSemanticsNode().config[SemanticsProperties.CollectionItemInfo].columnIndex)
        }
        assertSelectedSegment("Artists")
        tab("New").performClick()
        compose.onNodeWithText("No New Items").assertExists()
        compose.onNodeWithText("New releases and tracks from what you follow show here.").assertExists()
        compose.onNodeWithContentDescription("Sort and View").assertDoesNotExist()
        compose.onNodeWithText("Select").assertDoesNotExist()
    }

    @Test fun newTrackOpensItsReleaseAndBothRowsShowTheDot() {
        openLibrary(seedNew = true)
        assertEquals(0, tab("New 1").fetchSemanticsNode().config[SemanticsProperties.CollectionItemInfo].columnIndex)
        assertSelectedSegment("New 1")
        compose.onNodeWithText("Today").assertExists()
        libraryTab().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 new item"))
        val row = compose.onNodeWithContentDescription("A Song, Ada · New track in Night Songs, New")
        assertBlueDot(row.captureToImage().toPixelMap())
        row.performClick()
        assertEquals(Page.Release("mr", "Night Songs", "mt1"), nav.stacks.getValue(Destination.Library).last())
        assertEquals(nav, NavState.decode(nav.encode()))
        val pageRow = compose.onNodeWithContentDescription(", New", substring = true)
        assertBlueDot(pageRow.captureToImage().toPixelMap())
    }

    @Test fun leftSlideMarksTheNewRowAsHeardAndUndoRestoresIt() {
        val library = openLibrary(seedNew = true)
        tab("New 1").performClick()
        val row = compose.onNodeWithContentDescription("A Song, Ada · New track in Night Songs, New")
        assertTrue(row.fetchSemanticsNode().config[SemanticsActions.CustomActions].any { it.label == "Mark as Heard" })
        row.performTouchInput { swipeLeft(endX = width * .6f) }
        compose.onNodeWithContentDescription("Mark as Heard").performClick()
        await { library.views.value.lists.new.count == 0u && library.pill.value != null }
        row.assertDoesNotExist()
        libraryTab().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        compose.onNodeWithText("Marked as heard").assertExists()
        compose.onNodeWithText("Undo").performClick()
        await { library.views.value.lists.new.count == 1u }
        row.assertExists()
        libraryTab().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 new item"))
    }

    @Test fun releaseMenuCanFollowAndUnfollow() {
        val library = openLibrary()
        tab("Releases").performClick()
        compose.onNodeWithText("Night Songs").performClick()
        val more = compose.onAllNodesWithContentDescription("More")[0]
        more.performClick()
        val playlist = compose.onNodeWithText("Add to Playlist…").getUnclippedBoundsInRoot()
        val follow = compose.onNodeWithText("Follow")
        assertTrue(playlist.top < follow.getUnclippedBoundsInRoot().top)
        follow.performClick()
        await { library.views.value.follows.any { it.kind == FollowKind.RELEASE && it.key == "mr" } }
        more.performClick()
        compose.onNodeWithText("Following").performClick()
        await { library.views.value.follows.none { it.kind == FollowKind.RELEASE } }
    }

    @Config(qualifiers = "en-rUS-w600dp-h900dp")
    @Test fun musicFeedRowShowsTheDurationWithoutThePublishDate() {
        openLibrary()
        tab("Releases").performClick()
        compose.onNodeWithText("Night Songs").performClick()
        compose.onNode(hasText("A Song") and hasText("30 seconds") and hasClickAction()).assertExists()
        compose.onNodeWithText(PageDates.date(musicPubDate, Locale.US), substring = true).assertDoesNotExist()
    }

    @Test fun theLibraryShowsOnlyItsTitleAndProgressUntilTheFirstSegmentArrives() {
        val library = openLibrary(prepareSegment = false)
        compose.onNodeWithText("Library").assertExists()
        compose.onNodeWithContentDescription("Loading").assertExists()
        val tabOrRow = SemanticsMatcher("musicindex ADR 0155 R-NEW-1: Library segment or row") {
            it.config.contains(SemanticsProperties.CollectionItemInfo)
        } or hasText("Ada") or hasText("Night Songs") or hasText("A Song")
        assertEquals(firstSegmentRule, 0, compose.onAllNodes(tabOrRow, useUnmergedTree = false).fetchSemanticsNodes().size)
        prepareFirstSegment(library)
        assertSelectedSegment("Artists")
    }

    @Test fun restoredTracksStaySelectedWhenTheFirstSegmentArrivesLater() {
        state = LibraryState.decode(LibraryState().select(LibrarySegment.Tracks).encode())
        val library = openLibrary(prepareSegment = false)
        assertSelectedSegment("Tracks")
        prepareFirstSegment(library)
        assertSelectedSegment("Tracks")
    }

    @Test fun tracksStaySelectedWhenTheFirstSegmentArrivedEarlier() {
        openLibrary(seedNew = true)
        assertSelectedSegment("New 1")
        tab("Tracks").performClick()
        assertSelectedSegment("Tracks")
        compose.runOnIdle { state = LibraryState.decode(state.encode()) }
        assertSelectedSegment("Tracks")
    }

    private val firstSegmentRule = "musicindex ADR 0155 R-NEW-1"

    private fun assertSelectedSegment(label: String) {
        tab(label).assert(SemanticsMatcher(firstSegmentRule) { it.config[SemanticsProperties.Selected] })
    }

    private fun assertBlueDot(pixels: androidx.compose.ui.graphics.PixelMap) {
        assertTrue((pixels.width * 9 / 10 until pixels.width).any { x ->
            (0 until pixels.height).any { y -> pixels[x, y] == Color(0xFF0A84FF) }
        })
    }

    @Test fun musicSegmentsShowOnlyMusic() {
        openLibrary()
        val podcastTitles = listOf("2 Minutes", "10 Minutes", "Ada's Show", "beta Talk",
            "Host A", "Host B", "Host C", "P one", "A one", "B two", "B one", "A two", "C one", "A undated", "B undated")
        for ((segment, music) in listOf("Artists" to listOf("Ada", "Bea"),
            "Releases" to listOf("Night Songs"), "Tracks" to listOf("A Song", "B Song"))) {
            tab(segment).performClick()
            music.forEach { compose.onNodeWithText(it).assertExists() }
            podcastTitles.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        }
    }

    @Test fun showsAndEpisodesKeepTheBindingOrder() {
        val library = openLibrary()
        tab("Podcasts").performClick()
        tab("Shows").assertIsSelected()
        assertRowOrder("2 Minutes", "10 Minutes", "Ada's Show", "beta Talk, Explicit")
        tab("Episodes").performClick()
        await { library.views.value.lists.podcasts.view == PodcastView.EPISODES }
        tab("Episodes").assertIsSelected()
        assertRowOrder("P one", "B two", "B one", "A one, Explicit", "A two", "C one", "A undated", "B undated")
        tab("Releases").performClick()
        tab("Podcasts").performClick()
        tab("Episodes").assertIsSelected()
    }

    @Test fun showOpensInTheLibraryStackWithItsSavedEpisodes() {
        openLibrary()
        tab("Podcasts").performClick()
        compose.onNodeWithText("beta Talk, Explicit").performClick()
        val page = Page.LibraryShow("show-b", "beta Talk")
        assertEquals(listOf(Page.Root(Destination.Library), page), nav.stacks.getValue(Destination.Library))
        assertEquals(nav, NavState.decode(nav.encode()))
        compose.onNodeWithText("beta Talk, Explicit").assertExists()
        assertRowOrder("B two", "B one", "B undated")
        compose.onNodeWithText("A one").assertDoesNotExist()
    }

    @Config(qualifiers = "en-rUS-w600dp-h900dp")
    @Test fun showRowsGiveThePublishDateOnlyWhenTheEpisodeHasOne() {
        val library = openLibrary()
        tab("Podcasts").performClick()
        compose.onNodeWithText("beta Talk, Explicit").performClick()
        val episode = library.views.value.lists.podcasts.episodes.single { it.title == "B two" }
        val date = PageDates.date(requireNotNull(episode.pubDate), Locale.US)
        val dateTop = compose.onAllNodes(hasText(date), useUnmergedTree = true)[0].getUnclippedBoundsInRoot().top
        val titleTop = compose.onNodeWithText(episode.title, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertTrue(dateTop > titleTop)
        compose.onNode(hasTestTag("episode-row") and hasText(episode.title) and hasText(date) and hasClickAction()).assertExists()

        val undated = compose.onNode(hasTestTag("episode-row") and hasText("B undated") and hasClickAction()).fetchSemanticsNode()
        assertEquals(listOf("B undated"), undated.config[SemanticsProperties.Text].map { it.text })
    }

    @Config(qualifiers = "en-rUS-w600dp-h900dp")
    @Test fun episodeRowsPutTheShowNameBeforeThePublishDate() {
        val library = openLibrary()
        tab("Podcasts").performClick()
        tab("Episodes").performClick()
        await { library.views.value.lists.podcasts.view == PodcastView.EPISODES }
        val episode = library.views.value.lists.podcasts.episodes.single { it.title == "B two" }
        val date = PageDates.date(requireNotNull(episode.pubDate), Locale.US)
        val dated = compose.onNode(hasTestTag("episode-row") and hasText("B two") and hasClickAction()).fetchSemanticsNode()
        assertEquals(listOf("B two", "beta Talk", date), dated.config[SemanticsProperties.Text].map { it.text })
        // "B one" and "B two" have the same date.
        compose.onNode(hasText("B one") and hasText(date) and hasClickAction()).assertExists()
        val undated = compose.onNode(hasText("B undated") and hasClickAction()).fetchSemanticsNode()
        assertEquals(listOf("B undated", "beta Talk"), undated.config[SemanticsProperties.Text].map { it.text })
    }

    @Test fun thePodcastShowPageUsesTheEpisodeRowWithTheDateAndDuration() {
        openLibrary(initialPage = Page.Podcast("show-b", null, "Evening Show"))
        val date = PageDates.date(1_800_000_000, Locale.US)
        compose.onNode(hasTestTag("episode-row") and hasText("The interview") and
            hasText("$date, 2 minutes")).assertExists()
        compose.onNodeWithText("$date · 2:00", useUnmergedTree = true).assertExists()
    }

    @Test fun playlistKeepsItsEpisode() {
        val library = openLibrary()
        tab("Playlists").performClick()
        await { library.playlists.value.playlists.isNotEmpty() }
        compose.onNodeWithText("Saved for later").performClick()
        compose.onNodeWithText("P one").assertExists()
        compose.onNodeWithTag("episode-row").assertDoesNotExist()
        val episode = library.playlists.value.playlists.single().entries.single().track
        assertEquals(MediumGroup.PODCAST, episode.group)
        assertEquals(300L, episode.pubDate)
    }

    @Config(qualifiers = "w320dp-h900dp")
    @Test fun eachSegmentLabelFitsAndPodcastsScrollsIntoView() {
        openLibrary()
        val right = compose.onRoot().getUnclippedBoundsInRoot().right
        assertEquals(320.dp, right)
        val segments = listOf(LibrarySegment.Artists to "Artists", LibrarySegment.Releases to "Releases",
            LibrarySegment.Tracks to "Tracks", LibrarySegment.Playlists to "Playlists", LibrarySegment.Podcasts to "Podcasts")
        for ((segment, label) in segments) {
            compose.runOnIdle { state = state.select(segment) }
            assertLabelFits(label)
        }

        compose.runOnIdle {
            state = state.select(LibrarySegment.Artists)
            fontScale = 1.4f
        }
        compose.onNodeWithTag("tray-fade-end").assertExists()
        val podcasts = tab("Podcasts")
        podcasts.performSemanticsAction(SemanticsActions.OnClick)
        assertLabelFits("Podcasts")
        compose.onNodeWithTag("tray-fade-start").assertExists()
        compose.onNodeWithTag("tray-fade-end").assertDoesNotExist()
    }

    @Config(qualifiers = "w320dp-h900dp")
    @Test fun downloadSettingsTextsFitAt320Dp() {
        val settings = DownloadSettingsStore(ApplicationProvider.getApplicationContext())
        val view = downloadSettingsView(settings.settings.value, "en")
        compose.setContent { MaterialTheme { LibrarySettingsScreen(settings) {} } }
        assertEquals(320.dp, compose.onRoot().getUnclippedBoundsInRoot().right)
        for (group in listOf(view.music, view.podcasts)) {
            for (text in listOf(group.heading, group.autoDownloadLabel, group.autoDownloadHelp, group.wifiOnlyLabel)) {
                val nodes = compose.onAllNodes(hasText(text), useUnmergedTree = true)
                for (index in nodes.fetchSemanticsNodes().indices) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    nodes[index].assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
                    val layout = layouts.single()
                    for (line in 0 until layout.lineCount) {
                        assertTrue(text, !layout.isLineEllipsized(line))
                        assertTrue(text, layout.getLineRight(line) <= layout.size.width + 1f)
                        assertTrue(text, layout.getLineBottom(line) <= layout.size.height + 1f)
                    }
                }
                assertTrue(text, nodes.fetchSemanticsNodes().isNotEmpty())
            }
        }
    }

    @Test fun aWaitingEpisodeHasOneSpokenReasonAndLosesTheLineWhenTheNetworkChanges() {
        val network = MutableStateFlow(DownloadNetwork.METERED)
        val library = openLibrary(network = network)
        tab("Podcasts").performClick()
        compose.onNodeWithText("beta Talk, Explicit").performClick()
        val episode = library.views.value.allTracks.single { it.title == "B two" }
        val title = compose.onNodeWithText(episode.title, useUnmergedTree = true)
        compose.runOnIdle { library.downloadTracks(listOf(episode)) }
        val center = requireNotNull(library.downloads)
        await { center.waitReason(episode.trackGuid, "en") != null }
        val spoken = libraryItemWordWithReason(LibraryItemState.Queued, "Waits for Wi-Fi", "en")
        compose.onNodeWithContentDescription(spoken).assertExists()
        val waitingHeight = compose.onNode(hasText(episode.title) and hasClickAction()).getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val waitingTitle = title.getUnclippedBoundsInRoot().top

        compose.runOnIdle { network.value = DownloadNetwork.NOT_METERED }
        await { center.waitReason(episode.trackGuid, "en") == null }
        compose.onNodeWithContentDescription(spoken).assertDoesNotExist()
        val height = compose.onNode(hasText(episode.title) and hasClickAction()).getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertTrue(height < waitingHeight || title.getUnclippedBoundsInRoot().top > waitingTitle)
    }

    @Test fun theLastEpisodeLeavesTheSavedShowPageOpenAndUndoRestoresIt() {
        val library = openLibrary()
        tab("Podcasts").performClick()
        compose.onNodeWithText("beta Talk, Explicit").performClick()
        val episodes = library.views.value.allTracks.filter { it.feedGuid == "show-b" }
        for (episode in episodes) {
            compose.runOnIdle { library.removeTrack(episode.trackGuid) }
            await { library.views.value.allTracks.none { it.trackGuid == episode.trackGuid } }
        }
        assertEquals(Page.LibraryShow("show-b", "beta Talk"), nav.stacks.getValue(Destination.Library).last())
        compose.onNodeWithText("No episodes.").assertExists()
        compose.onNodeWithText("Play").assertIsNotEnabled()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("No episodes.").assertDoesNotExist()
        compose.onNodeWithText(episodes.last().title).assertExists()
    }

    @Test fun theLastEpisodeOfAShowThatIsNotSavedLeavesTheEmptyText() {
        val library = openLibrary()
        tab("Podcasts").performClick()
        compose.onNodeWithText("2 Minutes").performClick()
        compose.onNodeWithText("No episodes.").assertDoesNotExist()
        compose.runOnIdle { library.removeTrack("ep-c") }
        await { library.views.value.allTracks.none { it.trackGuid == "ep-c" } }
        assertEquals("show-2", (nav.stacks.getValue(Destination.Library).last() as Page.LibraryShow).feedGuid)
        compose.onNodeWithText("No episodes.").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("No episodes.").assertDoesNotExist()
        compose.onNodeWithText("C one").assertExists()
    }

    @Test fun aPrivateShowStaysInReleasesAfterItsLastEpisodeLeaves() {
        val library = openLibrary(seedPrivateShow = true)
        tab("Releases").performClick()
        compose.onNodeWithText("Private show").performClick()
        val page = Page.PrivateRelease("private:show", "Private show")
        assertEquals(page, nav.stacks.getValue(Destination.Library).last())
        compose.runOnIdle { library.removeTrack("private:episode") }
        await { library.views.value.allTracks.none { it.trackGuid == "private:episode" } }
        compose.onNodeWithText("No episodes.").assertExists()
        assertEquals(page, nav.stacks.getValue(Destination.Library).last())
        compose.onNodeWithText("Play").assertIsNotEnabled()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Private episode").assertExists()

        compose.runOnIdle { library.removeRelease(page.feedGuid) }
        await { nav.stacks.getValue(Destination.Library).last() == Page.Root(Destination.Library) }
        compose.onNodeWithText("Private show").assertDoesNotExist()
    }

    private fun libraryTab() = compose.onNode(hasText("Library") and hasClickAction())

    private fun tab(label: String) = compose.onNodeWithContentDescription(label)

    private fun assertRowOrder(vararg titles: String) {
        val tops = titles.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertTrue(tops.zipWithNext().all { (first, second) -> first < second })
    }

    private fun assertLabelFits(label: String) {
        tab(label).assertIsSelected()
        val text = compose.onNodeWithTag("tray-label:$label", useUnmergedTree = true)
        val bounds = text.getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 16.dp && bounds.right <= 304.dp)
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertTrue(layouts.single().let { it.lineCount == 1 && !it.hasVisualOverflow })
    }

    private fun await(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "The Library did not load the test data in 15 seconds." }
            compose.waitForIdle()
            ShadowLooper.idleMainLooper()
        }
    }

    private fun prepareFirstSegment(library: LibraryContent) {
        library.viewModelScope.launch { library.prepareFirstSegment() }
        await { library.firstSegment.value != null }
    }

    private fun openLibrary(seedNew: Boolean = false, prepareSegment: Boolean = true,
        network: MutableStateFlow<DownloadNetwork>? = null, seedPrivateShow: Boolean = false,
        initialPage: Page? = null): LibraryContent {
        if (initialPage != null) nav = nav.push(initialPage)
        val files = LibraryFiles(temporary.newFolder())
        val cases = File(requireNotNull(System.getProperty("musicindex.libraryPodcastCases"))).readText()
        val event = JSONObject(cases).getJSONArray("cases").getJSONObject(0)
            .getJSONArray("steps").getJSONObject(0).getJSONObject("event")
        val stored = event.getJSONObject("library").toString().toByteArray()
        files.saveLibrary(stored)
        if (seedNew) files.saveFollows("""
            {"follows":[{"kind":"artistName","key":"ada","name":"Ada"}],
             "newItems":{"tracks":[{"trackGuid":"mt1","feedGuid":"mr","foundAt":1800000000,
               "title":"A Song","sources":[{"kind":"artistName","key":"ada"}],"added":true}],
               "releases":[{"feedGuid":"mr","title":"Night Songs","artist":"Ada","trackCount":1}]}}
        """.trimIndent().toByteArray())
        LibraryModel().use { model ->
            model.update(LibraryEvent.Load(stored, null))
            val view = model.view("en")
            val episode = view.lists.podcasts.episodes.first()
            if (seedPrivateShow) {
                val source = """{"privateFeed":{}}"""
                val track = episode.copy(feedGuid = "private:show", trackGuid = "private:episode",
                    title = "Private episode", group = MediumGroup.MUSIC, medium = "podcast", source = source, isExplicit = false)
                val show = view.releases.first().copy(feedGuid = track.feedGuid, title = "Private show",
                    group = MediumGroup.MUSIC, medium = "podcast", source = source, tracks = listOf(track), isExplicit = false)
                LibraryBinding(model, files).update(LibraryEvent.AddRelease(show))
            }
            PlaylistsModel().use { playlists ->
                val effects = playlists.update(PlaylistsEvent.Create("playlist", "Saved for later",
                    listOf(PersonalPlaylistEntry("entry", episode)), 0uL))
                files.savePlaylists(effects.filterIsInstance<PlaylistsEffect.SavePlaylists>().single().json)
            }
        }
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val scope = object : androidx.lifecycle.ViewModel() {}.also { store.put("downloads", it) }.viewModelScope
        val center = network?.let {
            val tasks = object : DownloadTasks {
                override fun create(job: DownloadJob, needsUnmetered: Boolean) = java.util.UUID.randomUUID().toString()
                override fun resume(id: String) = Unit
                override fun cancel(id: String) = Unit
                override fun recovered() = emptyList<ExistingTask>()
            }
            DownloadCenter(DownloadFiles(temporary.newFolder()), tasks, scope, network = network) { 0 }.also { it.start() }
        }
        val library = LibraryContent(files, { _, _, _ -> throw IOException("The test has no network.") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), undoTime = { UndoPillTime.UntilNextAction }, language = MutableStateFlow("en"), downloads = center,
            privateHttp = { throw IOException("The test has no network.") })
        store.put("library", library)
        val pages = PageModels({ _, _, _ -> HttpResult(404, byteArrayOf()) }, MutableStateFlow(null),
            MutableStateFlow(""), { false }, { System.currentTimeMillis() }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            language = MutableStateFlow("en"))
        val rowModel = LibraryRowModel(library, pages) { _, _ -> }
        store.put("pages", pages)
        store.put("rows", rowModel)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val boosts = BoostSettingsModel(BoostSettingsStore(context), SpendingLimitStore(context), BoostOverrideStore(context))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalLibraryRows provides rowModel.takeIf { center != null }) {
                MaterialTheme {
                    val back = { nav = nav.back().state }
                    Box(Modifier.fillMaxSize()) {
                        when (val page = nav.stacks.getValue(Destination.Library).last()) {
                            is Page.LibraryShow -> LibraryShowScreen(page, library, boosts, back, {}, { _, _ -> })
                            is Page.PrivateRelease -> PrivateReleaseScreen(page, library, back, {}, { _, _ -> })
                            is Page.PersonalPlaylist -> PersonalPlaylistScreen(page, library, back, {}, { _, _ -> })
                            is Page.Release -> {
                                val track = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = page.feedGuid, trackGuid = "mt1", title = "A Song", artist = "Ada",
                                    imageUrl = null, audioUrl = "https://audio.example/one", candidates = emptyList(),
                                        durationSecs = 30, isExplicit = false, versions = emptyList(), pubDate = musicPubDate)
                                val header = FeedPageHeader(information = null, kind = PageKind.RELEASE, title = page.title, typeWord = null,
                                    metadataLine = null, description = null, subtitle = null, imageUrl = null,
                                    fundingLinks = emptyList(), actions = pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = true,
                                        hasFunding = false, hasInformation = false, trackCount = 1u, completeTracks = true, downloads = null, library = null, language = "en",
                                        privateFeed = false), isExplicit = false)
                                val pageState = PageScreenState(CoverSource.Index, MediumGroup.MUSIC, header, listOf(
                                    FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = 0u, title = track.title, titleIsFallback = false, artist = "Ada",
                                        artistIsFallback = false, durationSecs = 30, imageUrl = null, pending = false,
                                        item = track, queueIndex = 0u, isExplicit = track.isExplicit,
                                        lines = rowLines(RowList.ReleasePage, RowItem(RowItemKind.TRACK, durationSecs = 30), "en"))),
                                    ListState.Idle, true, false)
                                FeedPageScreen(pageState, back, {}, {}, {}, library, page.feedGuid, { _, _ -> },
                                    { _, _ -> }, onSearch = {}, boosts = boosts)
                            }
                            is Page.Podcast -> {
                                val facts = RowItem(RowItemKind.EPISODE, feedTitle = page.title, date = 1_800_000_000, durationSecs = 120)
                                val track = FeedPageItem(group = MediumGroup.PODCAST, feedGuid = page.feedGuid,
                                    trackGuid = "episode", title = "The interview", artist = null, imageUrl = null,
                                    audioUrl = "https://audio.example/episode", candidates = emptyList(), durationSecs = 120,
                                    isExplicit = false, versions = emptyList(), pubDate = facts.date)
                                val header = FeedPageHeader(information = null, kind = PageKind.RELEASE,
                                    title = page.title, typeWord = null, metadataLine = null, description = null,
                                    subtitle = null, imageUrl = null, fundingLinks = emptyList(), isExplicit = false,
                                    actions = pageActions(PageKind.RELEASE, MediumGroup.PODCAST, true, false, false,
                                        1u, true, null, null, privateFeed = false, language = "en"))
                                val row = FeedPageRow(playBlock = null, feedGuid = track.feedGuid, trackGuid = track.trackGuid,
                                    id = 0u, title = track.title, titleIsFallback = false, artist = null, artistIsFallback = false,
                                    durationSecs = 120, imageUrl = null, pending = false, item = track, queueIndex = 0u,
                                    isExplicit = false, lines = rowLines(RowList.ShowPage, facts, "en"),
                                    listening = rowListeningLook(facts))
                                val pageState = PageScreenState(CoverSource.Index, MediumGroup.PODCAST, header, listOf(row),
                                    ListState.Idle, true, false)
                                FeedPageScreen(pageState, back, {}, {}, {}, library, page.feedGuid, { _, _ -> },
                                    { _, _ -> }, onSearch = {}, boosts = boosts, podcast = true)
                            }
                            else -> LibraryRoot(state, library, rememberLazyListState(), { state = it }, { nav = nav.push(it) })
                        }
                        if (seedNew) {
                            val newItems = library.views.collectAsState().value.lists.new
                            NavigationBar(Modifier.align(Alignment.BottomCenter)) {
                                NavigationBarItem(true, {}, icon = {
                                    androidx.compose.material3.BadgedBox(badge = {
                                        if (newItems.count > 0u) LibraryTabBadge(newItems)
                                    }) { Text("L") }
                                }, modifier = Modifier.libraryBadgeDescription(newItems), label = { Text("Library") })
                            }
                        }
                        library.pill.collectAsState().value?.let {
                            Box(Modifier.align(Alignment.BottomCenter)) { UndoPill(it, onUndo = library::undo) }
                        }
                    }
                }
            }
        }
        await { library.views.value.lists.podcasts.episodes.isNotEmpty() }
        if (prepareSegment) prepareFirstSegment(library)
        return library
    }
}
