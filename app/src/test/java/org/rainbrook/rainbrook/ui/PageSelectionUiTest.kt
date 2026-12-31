package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.page.releaseState
import org.rainbrook.rainbrook.library.PlaylistSelection
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibraryRowModel
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.search.LibraryBinding
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.LibraryEvent
import uniffi.musicindex_ffi.LibraryModel

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.*
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.boost.*
import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.download.DownloadFiles
import org.rainbrook.rainbrook.download.DownloadTasks
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.push.LocalPushPermission
import org.rainbrook.rainbrook.push.PushPermission
import kotlinx.coroutines.runBlocking
import uniffi.musicindex_ffi.*

/** Page selection controls and one undo pill (Rainbrook ADR 0044 items 17 to 24). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageSelectionUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }
    @After fun cleanup() = store.clear()

    private fun await(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "The library did not reach the state in 15 s" }
            compose.waitForIdle()
            ShadowLooper.idleMainLooper()
        }
    }

    private fun item(title: String) = hasTestTag("library-select-item") and hasContentDescription(title, substring = true)
    private fun toggle(state: ToggleableState) = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state)


    @Test fun personalPlaylistSelectionRemovesEntriesWithOnePill() {
        val library = library()
        await { library.views.value.releases.size == 3 }
        val tracks = library.views.value.releases.first { it.title == "Example Album" }.tracks.take(2)
        library.playlistDraft = PlaylistSelection(tracks)
        CoroutineScope(Dispatchers.Main).launch { library.createPlaylist("Selected playlist") }
        await { library.playlists.value.playlists.isNotEmpty() }
        val playlist = library.playlists.value.playlists.single()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme {
                PersonalPlaylistScreen(Page.PersonalPlaylist(playlist.id, playlist.name), library, {}, {}, { _, _ -> })
            } }
            compose.onAllNodesWithContentDescription("More").onLast().performClick()
            compose.onNodeWithText("Select").performClick()
            compose.onNodeWithText("Select all").assertExists()
            compose.onAllNodesWithTag("library-select-item").assertCountEquals(2)
            val label = "${tracks.first().title}, ${tracks.first().artist}"
            compose.onNode(item(label)).assert(toggle(ToggleableState.Off)).performClick().assert(toggle(ToggleableState.On))
            compose.onNodeWithText("1 track").assertExists()
            compose.onNodeWithContentDescription("Add to Library").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Download").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Remove Download").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Remove from Playlist").assertIsEnabled().performClick()
            await { library.pill.value?.text == "Removed \"${tracks.first().title}\"" }
            assertEquals(1, library.playlists.value.playlists.single().entries.size)
            assertEquals("Removed \"${tracks.first().title}\"", library.pill.value?.text)
            compose.onNodeWithTag("library-selection-bar").assertDoesNotExist()
            compose.onAllNodesWithTag("library-select-item").assertCountEquals(0)
        } finally { controller.closeComposeActivity() }
    }

    @Test fun theShowBellAppearsBeforeInformationOutsideSelection() = withLiveRowPush { push ->
        val library = library(asPodcast = true)
        val boosts = boosts()
        await { library.views.value.releases.size == 3 }
        val page = feedState(PageKind.RELEASE, library.views.value.releases.first { it.title == "Example Album" }.tracks)
        val header = requireNotNull(page.header).copy(information = InformationSheet("Information", "Feed page", null, null, null))
        val source = FeedPageView(hasLiveItem = true, isWithheld = false, explicitNote = null, hiddenCount = 0u,
            explicitUnknown = false, group = MediumGroup.PODCAST, kind = FeedPageKind.RELEASE, state = ListState.Idle,
            header = header, footer = null, release = null, rows = page.rows, canPlay = true)
        var view by mutableStateOf(source)
        var podcast by mutableStateOf(true)
        var episode by mutableStateOf(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val permission = PushPermission(controller.get())
        controller.setup()
        try {
            controller.get().setContent { MaterialTheme {
                CompositionLocalProvider(LocalPushPermission provides permission) {
                    FeedPageScreen(view.screenState(CoverSource.Index), {}, {}, {}, {}, library, "feed",
                        { _, _ -> }, { _, _ -> }, onSearch = {}, boosts = boosts, podcast = podcast, episode = episode, push = push)
                }
            } }
            val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
            val name = pushBellLabel(header.title, "en")
            compose.onAllNodes(switch).assertCountEquals(1)
            val bell = compose.onNode(switch and hasContentDescription(name))
            val information = compose.onNodeWithContentDescription("Information")
            val bellBounds = bell.fetchSemanticsNode().boundsInRoot
            val infoBounds = information.fetchSemanticsNode().boundsInRoot
            assertTrue(bellBounds.right <= infoBounds.left)
            assertEquals(infoBounds.center.y, bellBounds.center.y, 1f)

            compose.runOnIdle { view = source.copy(hasLiveItem = false) }
            compose.onAllNodes(switch).assertCountEquals(0)
            compose.runOnIdle { view = source; episode = true }
            compose.onAllNodes(switch).assertCountEquals(0)
            compose.runOnIdle { episode = false; podcast = false; view = source.copy(group = MediumGroup.MUSIC) }
            compose.onAllNodes(switch).assertCountEquals(1)
            compose.onNode(switch and hasContentDescription(name)).performClick()
            compose.waitForIdle()
            assertEquals(MediumGroup.MUSIC, runBlocking { push.group("feed") })

            compose.runOnIdle { view = source.copy(header = header.copy(kind = PageKind.PUBLIC_PLAYLIST)) }
            compose.onAllNodes(switch).assertCountEquals(0)
            compose.runOnIdle { view = source; episode = true }
            compose.onAllNodes(switch).assertCountEquals(0)

            compose.runOnIdle { episode = false; podcast = true; view = source }
            compose.onAllNodes(switch).assertCountEquals(1)
            openMenu()
            compose.onNodeWithText("Select").performClick()
            compose.onAllNodes(switch).assertCountEquals(0)
            information.assertDoesNotExist()
        } finally { controller.closeComposeActivity() }
    }

    @Test fun theReleaseBellStaysInTheTopBarWithLargeText() = withLiveRowPush { push ->
        val library = library()
        await { library.views.value.releases.size == 3 }
        val state = feedState(PageKind.RELEASE, library.views.value.releases.first { it.title == "Example Album" }.tracks)
        val header = requireNotNull(state.header).copy(
            information = InformationSheet("Information", "Feed page", null, null, null))
        val source = FeedPageView(hasLiveItem = true, isWithheld = false, explicitNote = null, hiddenCount = 0u,
            explicitUnknown = false, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle,
            header = header, footer = null, release = null,
            rows = List(24) { state.rows[it % state.rows.size].copy(id = it.toULong()) }, canPlay = true)
        val boosts = boosts()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            for (fontScale in listOf(1f, 2f)) {
                controller.get().setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                        MaterialTheme {
                            Box(Modifier.width(360.dp).height(720.dp).testTag("release-page")) {
                                FeedPageScreen(source.screenState(CoverSource.Index), {}, {}, {}, {}, library, "feed",
                                    { _, _ -> }, { _, _ -> }, onSearch = {}, boosts = boosts, push = push)
                            }
                        }
                    }
                }
                repeat(8) { compose.onNodeWithTag("release-page").performTouchInput { swipeUp() } }
                val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
                compose.onAllNodes(switch).assertCountEquals(1)
                val bell = compose.onNode(switch and hasContentDescription(pushBellLabel(header.title, "en")))
                    .fetchSemanticsNode().boundsInRoot
                val info = compose.onNodeWithContentDescription("Information").fetchSemanticsNode().boundsInRoot
                val title = compose.onNodeWithText(header.title).fetchSemanticsNode().boundsInRoot
                assertTrue(bell.right <= info.left)
                assertTrue(bell.right <= title.left || title.right <= bell.left)
                assertTrue(title.top < 120f)
            }
        } finally { controller.closeComposeActivity() }
    }

    @Test fun unplayableRowHasInformationAndStaysDisabledForSelection() {
        val library = library()
        val context = RuntimeEnvironment.getApplication()
        val boosts = BoostSettingsModel(BoostSettingsStore(context), SpendingLimitStore(context), BoostOverrideStore(context))
        val track = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = "one", title = "Playable",
            artist = "Artist", imageUrl = null, audioUrl = "https://audio.example/one", candidates = emptyList(),
            durationSecs = 30, isExplicit = false, versions = emptyList())
        val information = InformationSheet("Information", "Release", null, null, null)
        val header = FeedPageHeader(information = information, kind = PageKind.RELEASE, title = "Release", typeWord = null, metadataLine = null,
            description = null, subtitle = null, imageUrl = null, fundingLinks = emptyList(),
            actions = pageActions(kind = PageKind.RELEASE, canPlay = true, hasFunding = false, hasInformation = true, trackCount = 10u,
                downloads = null, library = null, language = "en", privateFeed = false), isExplicit = false)
        val state = PageScreenState(CoverSource.Index, MediumGroup.MUSIC, header, listOf(
            FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = 0u, title = "Playable", titleIsFallback = false, artist = "Artist", artistIsFallback = false,
                durationSecs = 30, imageUrl = null, pending = false, item = track, queueIndex = 0u,
                isExplicit = track.isExplicit),
            FeedPageRow(playBlock = null, feedGuid = "feed", trackGuid = "two", id = 1u, title = "Unavailable", titleIsFallback = false, artist = null, artistIsFallback = false,
                durationSecs = null, imageUrl = null, pending = false, item = null, queueIndex = null,
                isExplicit = false)), ListState.Idle, true, false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val opened = mutableListOf<Triple<String, String, MediumGroup>>()
        try {
            controller.get().setContent { MaterialTheme {
                CompositionLocalProvider(LocalTrackInformation provides { feed, trackGuid, group ->
                    opened.add(Triple(feed, trackGuid, group))
                }) {
                    FeedPageScreen(state, {}, {}, {}, {}, library, "feed", { _, _ -> }, { _, _ -> }, onSearch = {}, boosts = boosts)
                }
            } }
            compose.onNodeWithContentDescription("Information").assertExists()
            compose.onNodeWithContentDescription("More, Unavailable").performClick()
            compose.onNodeWithText("Information").performClick()
            assertEquals(listOf(Triple("feed", "two", MediumGroup.MUSIC)), opened)
            compose.onAllNodesWithContentDescription("More").onLast().performClick()
            compose.onNodeWithText("Select").performClick()
            compose.onNodeWithContentDescription("Information").assertDoesNotExist()
            compose.onNode(item("Unavailable")).assertIsNotEnabled().assert(toggle(ToggleableState.Off))
            compose.onNode(item("Playable")).assertIsEnabled()
            compose.onNodeWithText("Select all").performClick()
            compose.onNode(item("Unavailable")).assert(toggle(ToggleableState.Off))
            compose.onNodeWithText("1 track").assertExists()
            compose.onNodeWithText("Clear").assertExists()
        } finally { controller.closeComposeActivity() }
    }

    /** musicindex ADR 0054 R-LIST-14 and Rainbrook ADR 0048 item 35: Reverse order in ⋯ from 8 tracks. */
    @Test fun reverseOrderReversesTheRowsAndShowsItsState() {
        val library = library()
        val context = RuntimeEnvironment.getApplication()
        val boosts = BoostSettingsModel(BoostSettingsStore(context), SpendingLimitStore(context), BoostOverrideStore(context))
        fun header(count: Int) = FeedPageHeader(information = null, kind = PageKind.PUBLIC_PLAYLIST, title = "Mix", typeWord = null,
            metadataLine = null, description = null, subtitle = null, imageUrl = null, fundingLinks = emptyList(),
            actions = pageActions(kind = PageKind.PUBLIC_PLAYLIST, canPlay = true, hasFunding = false, hasInformation = false,
                trackCount = count.toUInt(), downloads = null, library = null, language = "en", privateFeed = false), isExplicit = false)
        fun state(count: Int) = PageScreenState(CoverSource.Index, MediumGroup.MUSIC, header(count), (1..count).map { number ->
            val track = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = "t$number",
                title = "Song $number", artist = "Artist", imageUrl = null, audioUrl = "https://audio.example/$number",
                candidates = emptyList(), durationSecs = 30, isExplicit = false, versions = emptyList())
            FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = number.toULong(), title = "Song $number", titleIsFallback = false, artist = "Artist",
                artistIsFallback = false, durationSecs = 30, imageUrl = null, pending = false, item = track,
                queueIndex = number.toULong(), isExplicit = track.isExplicit)
        }, ListState.Idle, true, false)
        var count by mutableStateOf(7)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        fun top(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().boundsInRoot.top
        try {
            controller.get().setContent { MaterialTheme {
                FeedPageScreen(state(count), {}, {}, {}, {}, library, "feed", { _, _ -> }, { _, _ -> }, onSearch = {}, boosts = boosts)
            } }
            compose.onAllNodesWithContentDescription("More").onLast().performClick()
            compose.onNodeWithText("Select").assertExists()
            compose.onNodeWithContentDescription("Reverse, now Playlist Order").assertDoesNotExist()
            count = 8
            compose.waitForIdle()
            assertTrue(top("Song 1") < top("Song 2"))
            compose.onNodeWithContentDescription("Reverse, now Playlist Order").assert(toggle(ToggleableState.Off)).performClick()
            assertTrue(top("Song 2") < top("Song 1"))
            compose.onAllNodesWithContentDescription("More").onLast().performClick()
            compose.onNodeWithContentDescription("Reverse, now Playlist Order, Reversed").assert(toggle(ToggleableState.On))
        } finally { controller.closeComposeActivity() }
    }

    @Test fun privateReleaseSelectionHasNoAddIcon() {
        val library = library(privateRelease = true)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.feedGuid != "second-release" && it.feedGuid != "empty-release" }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme {
                PrivateReleaseScreen(Page.PrivateRelease(release.feedGuid, release.title), library, {}, {}, { _, _ -> })
            } }
            compose.onAllNodesWithContentDescription("More").onLast().performClick()
            compose.onNodeWithText("Select").performClick()
            compose.onNodeWithTag("library-selection-bar").assertExists()
            compose.onNodeWithContentDescription("Add to Library").assertDoesNotExist()
            compose.onAllNodesWithTag("library-select-item").assertCountEquals(release.tracks.size)
        } finally { controller.closeComposeActivity() }
    }

    @Test fun aLibraryReleaseWithNoIndexAnswerHasItsMenuAndTryAgain() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        val view = FeedPageView(group = release.group, kind = FeedPageKind.RELEASE, state = ListState.Failed("No answer", uniffi.musicindex_ffi.ReadFailure.ANSWER),
            header = null, footer = null, release = null, rows = emptyList(), canPlay = false, isWithheld = false,
            explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        val state = view.releaseState(release, showExplicit = true, language = "en")
        val added = mutableListOf<FeedPageItem>()
        val boosts = boosts()
        showMenu(library) {
            FeedPageScreen(state, {}, {}, {}, {}, library, release.feedGuid, { items, _ -> added += items }, { _, _ -> },
                onSearch = {}, boosts = boosts)
        }.use {
            compose.onNodeWithText("Play Next").assertExists()
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertDoesNotExist()
            compose.onNodeWithText("Remove from Library").assertExists()
            compose.onNodeWithText("Add to Queue").performClick()
            compose.waitForIdle()
            assertEquals(release.tracks.map { it.trackGuid }, added.map { it.trackGuid })
            compose.onNodeWithText("Try Again").assertExists()
        }
    }

    // Rainbrook ADR 0045 item 18. A private show uses the same page.
    @Test fun thePrivateReleasePageClosesOneTimeAfterItsRemoval() {
        val library = library(privateRelease = true)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example show" }
        var closed = 0
        showMenu(library) {
            PrivateReleaseScreen(Page.PrivateRelease(release.feedGuid, release.title), library, { closed++ }, {}, { _, _ -> })
        }.use {
            compose.waitForIdle()
            assertEquals(0, closed)
            library.removeRelease(release.feedGuid)
            await { compose.waitForIdle(); closed == 1 }
            library.undo(requireNotNull(library.pill.value?.undo))
            await { library.views.value.releases.any { it.feedGuid == release.feedGuid } }
            compose.waitForIdle()
            assertEquals(1, closed)
        }
    }

    @Test fun publicReleaseDownloadMenuUpdatesAndRemovesWithOneUndo() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        val (first, second) = release.tracks
        val unrelated = library.views.value.releases.first { it.feedGuid == "second-release" }.tracks.first()
        downloads.finish(first)
        downloads.finish(unrelated)
        val boosts = boosts()
        val state = feedState(PageKind.RELEASE, release.tracks)
        showMenu(library) {
            FeedPageScreen(state, {}, {}, {}, {}, library, release.feedGuid, { _, _ -> }, { _, _ -> },
                onSearch = {}, boosts = boosts)
        }.use {
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertExists()
            compose.onNodeWithText("Download All").performClick()
            await { downloads.jobs.any { it.trackGuid == second.trackGuid } }
            await { library.pill.value?.text == "Added 1 track to downloads" }
            downloads.finish(second)
            openMenu()
            compose.onNodeWithText("Download All").assertDoesNotExist()
            compose.onNodeWithText("Remove All Downloads").performClick()
            await { library.pill.value?.undoWord == "Undo remove all" }
            val pill = requireNotNull(library.pill.value)
            assertEquals("", pill.text)
            assertEquals("Undo remove all", pill.undoWord)
            assertTrue(release.tracks.none { downloads.center.hasDownload(it.trackGuid) })
            assertTrue(release.tracks.all { downloads.center.files.file(it.trackGuid) != null })
            assertTrue(downloads.center.hasDownload(unrelated.trackGuid))
            library.undo(requireNotNull(pill.undo))
            await { library.pill.value == null && release.tracks.all { downloads.center.hasDownload(it.trackGuid) } }
        }
    }

    @Test fun privateReleaseWithOneDownloadedTrackShowsRemoveDownload() {
        val downloads = downloads()
        val library = library(privateRelease = true, downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example show" }
        downloads.finish(release.tracks.single())

        showMenu(library) {
            PrivateReleaseScreen(Page.PrivateRelease(release.feedGuid, release.title), library, {}, {}, { _, _ -> })
        }.use {
            compose.onNodeWithText("Download").assertDoesNotExist()
            compose.onNodeWithText("Remove Download").assertExists()
            compose.onNodeWithText("Remove Download").performClick()
            await { library.pill.value != null }
            val pill = requireNotNull(library.pill.value)
            assertEquals("Removed the download of \"${release.title}\"", pill.text)
            assertEquals("Undo", pill.undoWord)
        }
    }

    @Test fun artistDownloadMenuUpdatesAfterBothListedReleasesDownload() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val releases = library.views.value.releases.filter { it.tracks.isNotEmpty() }
        releases.first().tracks.forEach(downloads::finish)
        val second = releases.last()
        val playItems = feedState(PageKind.RELEASE, releases.flatMap { it.tracks }).queue()
        showArtistMenu(library, releases.map { it.feedGuid }) { rows ->
            assertEquals(releases.map { it.feedGuid }, rows.map { it.feedGuid })
            playItems
        }.use {
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertExists()
            compose.onNodeWithText("Download All").performClick()
            second.tracks.forEach { track ->
                await { downloads.jobs.any { it.trackGuid == track.trackGuid } }
                downloads.finish(track)
            }
            openMenu()
            compose.onNodeWithText("Download All").assertDoesNotExist()
            compose.onNodeWithText("Remove All Downloads").assertExists()
            compose.onNodeWithText("Remove All Downloads").performClick()
            await { library.pill.value?.undoWord == "Undo remove all" }
            assertEquals("Undo remove all", library.pill.value?.undoWord)
            assertTrue(releases.flatMap { it.tracks }.none { downloads.center.hasDownload(it.trackGuid) })
        }
    }

    @Test fun artistDownloadMenuShowsBothEntriesWithAReleaseOutsideTheLibrary() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        release.tracks.forEach(downloads::finish)
        showArtistMenu(library, listOf(release.feedGuid, "unsaved-release")) { emptyList() }.use {
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertExists()
        }
    }

    private fun showArtistMenu(
        library: LibraryContent,
        feedGuids: List<String>,
        playItems: suspend (List<RecentFeedRow>) -> List<FeedPageItem>,
    ): AutoCloseable {
        val rows = JSONArray(feedGuids.map { guid -> JSONObject()
            .put("feed_guid", guid)
            .put("title", guid)
            .put("feed_url", "https://feed.example/$guid")
            .put("copy_count", 0)
            .put("created_at", 0)
            .put("updated_at", 0)
            .put("explicit", false)
        })
        val body = """{"meta":{"api_version":"v1","node_pubkey":"node"},"data":$rows,
            "pagination":{"has_more":false}}""".toByteArray()
        val options = nodeOptions(200u, """{"capabilities":["artist_newest"]}""".toByteArray())
        val scope = CoroutineScope(Dispatchers.Main)
        val page = Page.ArtistName("name:ada", "Ada")
        val model = ArtistNamePageModel(page.key, { _, _, _ -> HttpResult(200, body) }, MutableStateFlow(options),
            MutableStateFlow(""), { true }, { 0L }, scope, Dispatchers.Main, Dispatchers.Main, language = MutableStateFlow("en"))
        try {
            await { model.views.value.rows.size == feedGuids.size }
            val menu = showMenu(library) {
                ArtistNameScreen(page, model, {}, {}, library, {}, { _, _ -> }, playItems, emptyFlow(), {})
            }
            return AutoCloseable { try { menu.close() } finally { model.close(); scope.cancel() } }
        } catch (error: Throwable) {
            model.close()
            scope.cancel()
            throw error
        }
    }

    @Test fun libraryShowWithOneMissingDownloadShowsBothActions() {
        val downloads = downloads()
        val library = library(downloads = downloads.center, asPodcast = true)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        downloads.finish(release.tracks.first())
        val boosts = boosts()
        showMenu(library) {
            LibraryShowScreen(Page.LibraryShow(release.feedGuid, release.title), library, boosts, {}, {}, { _, _ -> })
        }.use {
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertExists()
        }
    }

    @Test fun personalPlaylistWithOneMissingDownloadShowsBothActions() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val tracks = library.views.value.releases.first { it.title == "Example Album" }.tracks
        downloads.finish(tracks.first())
        library.playlistDraft = PlaylistSelection(tracks)
        CoroutineScope(Dispatchers.Main).launch { library.createPlaylist("Personal mix") }
        await { library.playlists.value.playlists.isNotEmpty() }
        val playlist = library.playlists.value.playlists.single()
        showMenu(library) {
            PersonalPlaylistScreen(Page.PersonalPlaylist(playlist.id, playlist.name), library, {}, {}, { _, _ -> })
        }.use {
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertExists()
        }
    }

    @Test fun publicPlaylistDownloadsEachTrackAndUpdatesMenuActions() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val tracks = library.views.value.releases.first { it.title == "Example Album" }.tracks
        val complete = feedState(PageKind.PUBLIC_PLAYLIST, tracks)
        var state by mutableStateOf(complete)
        val boosts = boosts()
        showMenu(library) {
            FeedPageScreen(state, {}, {}, {}, {}, library, "mix", { _, _ -> }, { _, _ -> },
                onSearch = {}, boosts = boosts)
        }.use {
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertDoesNotExist()
            compose.onNodeWithText("Download All").performClick()
            tracks.forEach { track ->
                await { downloads.jobs.any { it.trackGuid == track.trackGuid } }
                downloads.finish(track)
            }
            await { tracks.all { downloads.center.hasDownload(it.trackGuid) } }
            openMenu()
            compose.onNodeWithText("Download All").assertDoesNotExist()
            compose.onNodeWithText("Remove All Downloads").assertExists()
            state = complete.copy(rows = listOf(complete.rows.first(),
                complete.rows.last().copy(item = null, queueIndex = null)))
            compose.waitForIdle()
            compose.onNodeWithText("Download All").assertExists()
            compose.onNodeWithText("Remove All Downloads").assertExists()
        }
    }

    @Test fun blockedReleaseTrackShowsTheReasonAndStaysOutOfPlayAndDownloads() {
        val downloads = downloads()
        val library = library(downloads = downloads.center, explicitTrack = true)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        val blocked = release.tracks.single { it.isExplicit }
        val allowed = release.tracks.filterNot { it.isExplicit }
        val initial = feedState(PageKind.RELEASE, release.tracks)
        val state = initial.copy(rows = initial.rows.map { row ->
            row.copy(playBlock = playBlock(row.isExplicit, false))
        })
        val played = mutableListOf<PageQueue>()
        lateinit var composeView: android.view.View
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
            val pages = PageModels({ _, _, _ -> error("Unexpected request") }, MutableStateFlow(null),
                MutableStateFlow(""), { false }, { 0L }, Dispatchers.Main, Dispatchers.Main, lifecycle,
                language = MutableStateFlow("en"))
            val rows = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }
            store.put("explicit pages", pages)
            store.put("explicit rows", rows)
            val boosts = boosts()
            controller.get().setContent {
                MaterialTheme {
                    var notice by rememberPushNotice("")
                    composeView = LocalView.current
                    CompositionLocalProvider(LocalLibraryRows provides rows,
                        LocalPlayBlockNotice provides { notice = PushNotice.Blocked(it) }) {
                        Box {
                            FeedPageScreen(state, {}, {}, {}, { played += it }, library, release.feedGuid,
                                { _, _ -> }, { _, _ -> }, onSearch = {}, boosts = boosts)
                            FrameNoticePill(notice, "", null, null, Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                                {}, {})
                        }
                    }
                }
            }
            val row = compose.onNode(hasClickAction() and hasText("${blocked.title}, Explicit")).assertIsEnabled()
            val id = row.fetchSemanticsNode().id
            compose.runOnIdle {
                val provider = requireNotNull(composeView.accessibilityNodeProvider)
                val node = requireNotNull(provider.createAccessibilityNodeInfo(id))
                assertEquals("Unavailable", node.stateDescription.toString())
                assertTrue(provider.performAction(id, android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null))
            }
            compose.onNodeWithText("Explicit content is off in Settings.").assertExists()
            assertTrue(played.isEmpty())
            compose.onNodeWithText("Play").performClick()
            assertEquals(allowed.map { it.trackGuid }, played.single().items.map { it.trackGuid })
            openMenu()
            compose.onNodeWithText("Download All").performClick()
            for (track in allowed) {
                await { downloads.jobs.any { it.trackGuid == track.trackGuid } }
                downloads.finish(track)
            }
            assertTrue(downloads.jobs.none { it.trackGuid == blocked.trackGuid })
        } finally {
            controller.closeComposeActivity()
        }
    }

    /**
     * musicindex ADR 0126 R-LIBRARY-7: a tap on the state icon of a public release page gives only the text of the
     * state, in each state.
     */
    @Test fun theStateIconOfAReleasePageChangesNothingInEachState() {
        val menu = listOf(PageMenuItem.ADD_TO_LIBRARY, PageMenuItem.DOWNLOAD, PageMenuItem.STOP_DOWNLOADS,
            PageMenuItem.REMOVE_DOWNLOADS, PageMenuItem.REMOVE_FROM_LIBRARY)
        val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
            LibraryItemState.Downloading(0.5), LibraryItemState.Partly(2u, 3u), LibraryItemState.Downloaded,
            LibraryItemState.Failed)
        val shown = mutableListOf<ReleaseStateText>()
        var state by mutableStateOf(states.first())
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme {
                CompositionLocalProvider(LocalReleaseStateNotice provides { shown += it }) {
                    Box(Modifier.testTag("state-icon")) { ReleaseStatusIcon(state, 3u, menu) }
                }
            } }
            states.forEach {
                state = it
                compose.waitForIdle()
                compose.onNode(hasClickAction()).performClick()
                compose.waitForIdle()
            }
            assertEquals(states.map { releaseStateText(it, 3u, menu, MoreSign.VERTICAL, "en") }, shown)
            assertEquals(states.size, shown.map { it.text }.distinct().size)
        } finally { controller.closeComposeActivity() }
    }

    @Test fun theReleasePageHasItsLibraryActionsOnlyInTheMenu() {
        val downloads = downloads()
        val library = library(downloads = downloads.center)
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        val (first, second) = release.tracks
        val state = feedState(PageKind.RELEASE, release.tracks)
        val boosts = boosts()
        var pending by mutableStateOf<Pill?>(null)
        fun saved() = library.views.value.releases.map { it.feedGuid to it.tracks.map { track -> track.trackGuid } }
        fun stored() = release.tracks.map { library.itemState(LibraryItem.Track(it.feedGuid, it.trackGuid, it.group)) }

        /** Taps the icon with [label], and proves the pill and that nothing changed. */
        fun tapIcon(label: String, text: String, spoken: String) {
            val before = Triple(saved(), stored(), downloads.jobs.toList())
            compose.onNode(hasContentDescription(label) and hasClickAction() and hasTestTag("release-state-icon")).performClick()
            compose.waitForIdle()
            compose.onNodeWithText(text).assertExists()
            compose.onNodeWithContentDescription(spoken).assertExists()
            compose.onNodeWithText("Undo").assertDoesNotExist()
            assertEquals(before, Triple(saved(), stored(), downloads.jobs.toList()))
            compose.mainClock.advanceTimeBy(3_100)
            compose.waitForIdle()
            compose.onNodeWithText(text).assertDoesNotExist()
        }
        showMenu(library) {
            var notice by rememberPushNotice("")
            CompositionLocalProvider(LocalReleaseStateNotice provides { notice = PushNotice.ReleaseState(it) }) {
                Box {
                    FeedPageScreen(state, {}, {}, {}, {}, library, release.feedGuid, { _, _ -> }, { _, _ -> },
                        onSearch = {}, boosts = boosts)
                    FrameNoticePill(notice, "", pending, null, Modifier.align(androidx.compose.ui.Alignment.BottomCenter), {}, {})
                }
            }
        }.use {
            compose.onNodeWithText("Add to Library").assertDoesNotExist()
            compose.onNodeWithText("Stop Downloads").assertDoesNotExist()
            compose.onNodeWithText("Remove from Library").assertExists()
            compose.onNodeWithText("Download All").performClick()
            await { downloads.jobs.any { it.trackGuid == first.trackGuid } && stored().none { it == LibraryItemState.InLibrary } }

            openMenu()
            compose.onNodeWithText("Stop Downloads").performClick()
            await { stored().all { it == LibraryItemState.InLibrary } }
            pending = Pill(1uL, "Removed", 1uL, "Undo", null)
            tapIcon("In Library", "In your Library. Use ⋮ to download or remove it.",
                "In your Library. Use More to download or remove it.")
            compose.onNodeWithText("Undo").assertExists()

            downloads.finish(first)
            compose.waitForIdle()
            tapIcon("1 of 2 downloaded", "1 of 2 tracks downloaded. Use ⋮ to download the rest.",
                "1 of 2 tracks downloaded. Use More to download the rest.")
            downloads.finish(second)
            compose.waitForIdle()
            tapIcon("Downloaded", "Downloaded. Use ⋮ to remove the downloads.",
                "Downloaded. Use More to remove the downloads.")

            pending = null
            openMenu()
            compose.onNodeWithText("Remove from Library").performClick()
            await { library.views.value.releases.none { it.feedGuid == release.feedGuid } }
            val pill = requireNotNull(library.pill.value)
            assertEquals("Undo", pill.undoWord)
            library.undo(requireNotNull(pill.undo))
            await { library.views.value.releases.any { it.feedGuid == release.feedGuid } }
        }
    }

    @Test fun aReleaseOutsideTheLibraryHasAddToLibraryInTheMenu() {
        val library = library()
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        library.removeRelease(release.feedGuid)
        await { library.views.value.releases.none { it.feedGuid == release.feedGuid } }
        val state = feedState(PageKind.RELEASE, release.tracks).copy(canAddRelease = true)
        val shown = mutableListOf<ReleaseStateText>()
        val boosts = boosts()
        showMenu(library) {
            CompositionLocalProvider(LocalReleaseStateNotice provides { shown += it }) {
                FeedPageScreen(state, {}, {}, {}, {}, library, release.feedGuid, { _, _ -> }, { _, _ -> },
                    onSearch = {}, boosts = boosts)
            }
        }.use {
            compose.onNodeWithText("Add to Library").assertExists()
            compose.onNodeWithText("Remove from Library").assertDoesNotExist()
            compose.onNodeWithTag("release-state-icon").performClick()
            compose.waitForIdle()
            assertEquals("Not in your Library. Use ⋮ to add it.", shown.single().text)
            assertTrue(library.views.value.releases.none { it.feedGuid == release.feedGuid })
        }
    }

    @Test fun theArtistNameOfAReleaseHeaderOpensTheNamePageAndNotSearch() {
        val library = library()
        await { library.views.value.releases.size == 3 }
        val release = library.views.value.releases.first { it.title == "Example Album" }
        val page = feedState(PageKind.RELEASE, release.tracks)
        fun credit(link: SearchListRowTarget?) = page.copy(
            header = page.header?.copy(subtitle = PageSubtitle("Header Band", false, LinkState.NAME, link)))
        var state by mutableStateOf(credit(SearchListRowTarget.ArtistName("name:header band", "Header Band")))
        val opened = mutableListOf<Page>()
        val searched = mutableListOf<String>()
        val boosts = boosts()
        showMenu(library) {
            FeedPageScreen(state, {}, {}, { opened += it }, {}, library, release.feedGuid, { _, _ -> }, { _, _ -> },
                onSearch = { searched += it }, boosts = boosts)
        }.use {
            compose.onNodeWithText("Header Band").performClick()
            compose.waitForIdle()
            assertEquals(listOf<Page>(Page.ArtistName("name:header band", "Header Band")), opened)
            assertEquals(emptyList<String>(), searched)

            // The binding gives a search when the name page does not list the release.
            state = credit(SearchListRowTarget.Search("artist:\"Header Band\""))
            compose.waitForIdle()
            compose.onNodeWithText("Header Band").performClick()
            compose.waitForIdle()
            assertEquals(1, opened.size)
            assertEquals(listOf("artist:\"Header Band\""), searched)
        }
    }

    private fun boosts() = RuntimeEnvironment.getApplication().let {
        BoostSettingsModel(BoostSettingsStore(it), SpendingLimitStore(it), BoostOverrideStore(it))
    }

    private fun feedState(kind: PageKind, tracks: List<LibraryTrack>): PageScreenState {
        val header = FeedPageHeader(information = null, kind = kind, title = "Feed page", typeWord = null, metadataLine = null, description = null,
            subtitle = null, imageUrl = null, fundingLinks = emptyList(),
            actions = pageActions(kind = kind, canPlay = true, hasFunding = false, hasInformation = false, trackCount = tracks.size.toUInt(),
                downloads = null, library = null, language = "en", privateFeed = false), isExplicit = false)
        val rows = tracks.mapIndexed { index, track ->
            val item = FeedPageItem(group = track.group, feedGuid = track.feedGuid, trackGuid = track.trackGuid, title = track.title, artist = track.artist,
                imageUrl = null, audioUrl = track.audioUrl, candidates = track.candidates, durationSecs = track.durationSeconds,
                    isExplicit = track.isExplicit, versions = track.versions)
            FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = index.toULong(), title = track.title, titleIsFallback = false, artist = track.artist,
                artistIsFallback = false, durationSecs = track.durationSeconds,
                imageUrl = null, pending = false, item = item, queueIndex = index.toULong(), isExplicit = item.isExplicit)
        }
        return PageScreenState(CoverSource.Index, MediumGroup.MUSIC, header, rows, ListState.Idle, true, false)
    }

    private fun openMenu() = compose.onAllNodesWithContentDescription("More").onLast().performClick()

    private fun showMenu(library: LibraryContent, content: @Composable () -> Unit): AutoCloseable {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val pages = PageModels({ _, _, _ -> error("Unexpected request") }, MutableStateFlow(null), MutableStateFlow(""),
            { false }, { 0L }, Dispatchers.Main, Dispatchers.Main, lifecycle, language = MutableStateFlow("en"))
        val rows = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }
        store.put("pages", pages)
        store.put("rows", rows)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        return try {
            controller.get().setContent {
                MaterialTheme { CompositionLocalProvider(LocalLibraryRows provides rows, content = content) }
            }
            openMenu()
            AutoCloseable { controller.closeComposeActivity() }
        } catch (error: Throwable) {
            controller.closeComposeActivity()
            throw error
        }
    }

    private fun downloads() = PageDownloadsFixture(DownloadFiles(temporary.newFolder())).also {
        it.center.start()
        await { it.center.ready.isCompleted }
    }

    private class PageDownloadsFixture(private val files: DownloadFiles) : DownloadTasks {
        val jobs = mutableListOf<DownloadJob>()
        val center = DownloadCenter(files, this, CoroutineScope(Dispatchers.Main)) { 0L }
        override fun create(job: DownloadJob): String = jobs.size.toString().also { jobs.add(job) }
        override fun resume(id: String) = Unit
        override fun cancel(id: String) = Unit
        override fun recovered() = emptyList<ExistingTask>()

        fun finish(track: LibraryTrack) {
            val job = downloadJob(track)
            center.send(DownloadEvent.Enqueue(listOf(job), center.now()))
            val id = jobs.lastIndexOf(job).toString()
            check(center.store(files.temporary().apply { writeText("audio") }, job, id))
            center.send(DownloadEvent.Completed(track.trackGuid, id, DownloadOutcome.Stored, center.now()))
        }
    }

    /** Three releases: the fixture release, a copy with other keys, and a release with no tracks. */
    private fun library(privateRelease: Boolean = false, downloads: DownloadCenter? = null,
        asPodcast: Boolean = false, explicitTrack: Boolean = false): LibraryContent {
        val files = LibraryFiles(temporary.newFolder())
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty(if (privateRelease) "musicindex.iphonePrivateLibrary" else "musicindex.iphoneLibrary"))).readBytes(), null))
            // No cover address, so the test sends no cover request.
            val release = seed.view("en").releases.first().let { release ->
                val group = if (asPodcast) MediumGroup.PODCAST else release.group
                release.copy(artworkUrl = null, group = group,
                    tracks = release.tracks.mapIndexed { index, track ->
                        track.copy(artworkUrl = null, group = group, isExplicit = (explicitTrack && index == 0) || track.isExplicit)
                    })
            }
            LibraryModel().use { model ->
                LibraryBinding(model, files).update(listOf(
                    LibraryEvent.AddRelease(release),
                    LibraryEvent.AddRelease(release.copy(feedGuid = "second-release", title = "Second Album",
                        tracks = release.tracks.map { it.copy(feedGuid = "second-release", trackGuid = "second-" + it.trackGuid) })),
                    LibraryEvent.AddRelease(release.copy(feedGuid = "empty-release", title = "Empty Album", tracks = emptyList())),
                ))
            }
        }
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        return LibraryContent(files, { _, _, _ -> throw IOException("No network in the test") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), privateHttp = { throw IOException("No network in the test") },
            downloads = downloads, language = MutableStateFlow("en")
        ).also { store.put("library", it) }
    }
}
