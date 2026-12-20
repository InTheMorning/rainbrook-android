package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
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
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.navigation.Page
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.LibraryEvent
import uniffi.musicindex_ffi.LibraryModel
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PersonalPlaylistEntry
import uniffi.musicindex_ffi.PlaylistsEffect
import uniffi.musicindex_ffi.PlaylistsEvent
import uniffi.musicindex_ffi.PlaylistsModel
import uniffi.musicindex_ffi.PodcastView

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

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @After fun cleanup() = store.clear()

    @Test fun podcastsIsTheFifthSegment() {
        openLibrary()
        val labels = listOf("Artists", "Releases", "Tracks", "Playlists", "Podcasts")
        labels.forEachIndexed { index, label ->
            assertEquals(index, tab(label).fetchSemanticsNode().config[SemanticsProperties.CollectionItemInfo].columnIndex)
        }
        tab("Releases").assertIsSelected()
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
        assertRowOrder("2 Minutes", "10 Minutes", "Ada's Show", "beta Talk")
        tab("Episodes").performClick()
        await { library.views.value.lists.podcasts.view == PodcastView.EPISODES }
        tab("Episodes").assertIsSelected()
        assertRowOrder("P one", "A one", "B two", "B one", "A two", "C one", "A undated", "B undated")
        tab("Releases").performClick()
        tab("Podcasts").performClick()
        tab("Episodes").assertIsSelected()
    }

    @Test fun showOpensInTheLibraryStackWithItsSavedEpisodes() {
        openLibrary()
        tab("Podcasts").performClick()
        compose.onNodeWithText("beta Talk").performClick()
        val page = Page.LibraryShow("show-b", "beta Talk")
        assertEquals(listOf(Page.Root(Destination.Library), page), nav.stacks.getValue(Destination.Library))
        assertEquals(nav, NavState.decode(nav.encode()))
        compose.onNodeWithText("beta Talk").assertExists()
        assertRowOrder("B two", "B one", "B undated")
        compose.onNodeWithText("A one").assertDoesNotExist()
    }

    @Test fun playlistKeepsItsEpisode() {
        val library = openLibrary()
        tab("Playlists").performClick()
        await { library.playlists.value.playlists.isNotEmpty() }
        compose.onNodeWithText("Saved for later").performClick()
        compose.onNodeWithText("P one").assertExists()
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

    private fun openLibrary(): LibraryContent {
        val files = LibraryFiles(temporary.newFolder())
        val cases = File(requireNotNull(System.getProperty("musicindex.libraryPodcastCases"))).readText()
        val event = JSONObject(cases).getJSONArray("cases").getJSONObject(0)
            .getJSONArray("steps").getJSONObject(0).getJSONObject("event")
        val stored = event.getJSONObject("library").toString().toByteArray()
        files.saveLibrary(stored)
        LibraryModel().use { model ->
            model.update(LibraryEvent.Load(stored, null))
            val episode = model.view().lists.podcasts.episodes.first()
            PlaylistsModel().use { playlists ->
                val effects = playlists.update(PlaylistsEvent.Create("playlist", "Saved for later",
                    listOf(PersonalPlaylistEntry("entry", episode)), 0uL))
                files.savePlaylists(effects.filterIsInstance<PlaylistsEffect.SavePlaylists>().single().json)
            }
        }
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val library = LibraryContent(files, { _, _, _ -> throw IOException("The test has no network.") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null))
        store.put("library", library)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val boosts = BoostSettingsModel(BoostSettingsStore(context), SpendingLimitStore(context), BoostOverrideStore(context))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MaterialTheme {
                    val back = { nav = nav.back().state }
                    when (val page = nav.stacks.getValue(Destination.Library).last()) {
                        is Page.LibraryShow -> LibraryShowScreen(page, library, boosts, back, {}, { _, _ -> })
                        is Page.PersonalPlaylist -> PersonalPlaylistScreen(page, library, back, {}, { _, _ -> })
                        else -> LibraryRoot(state, library, rememberLazyListState(), { state = it }, { nav = nav.push(it) })
                    }
                }
            }
        }
        await { library.views.value.lists.podcasts.episodes.isNotEmpty() }
        return library
    }
}
