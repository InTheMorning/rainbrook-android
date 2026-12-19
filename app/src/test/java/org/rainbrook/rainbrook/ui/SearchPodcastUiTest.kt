package org.rainbrook.rainbrook.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.BrowseTab
import org.rainbrook.rainbrook.search.PodcastSearchCase
import org.rainbrook.rainbrook.search.SearchModel
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The scope Podcasts and the section Podcasts of All with fixed data (musicindex ADR 0149 §How This Decision Is Checked). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchPodcastUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private val empty = """{"data":[],"pagination":{"has_more":false,"cursor":null,"limit":200},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @After fun cleanup() = store.clear()

    private fun await(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "The search did not reach the state in 15 s: $what" }
            compose.waitForIdle()
            ShadowLooper.idleMainLooper()
        }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Shows the search for "homegrown". The podcast request gets [podcast]. Each other request gets no rows. */
    private fun search(podcast: HttpResult, check: (opened: MutableList<Page>) -> Unit) {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val model = SearchModel({ url, _, _ -> if (PodcastSearchCase.isPodcast(url)) podcast else HttpResult(200, empty) },
            { System.currentTimeMillis() }, Dispatchers.Main, Dispatchers.Main, lifecycle, podcasts = true)
        store.put("search", model)
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> throw IOException("No network in the test") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), privateHttp = { throw IOException("No network in the test") })
        store.put("library", library)
        val opened = mutableListOf<Page>()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme {
                SearchRoot(model, library, rememberLazyListState(), BrowseTab.entries.associateWith { rememberLazyListState() },
                    { opened.add(it) }, {})
            } }
            model.submit(PodcastSearchCase.TEXT)
            await("the search opened") { model.openedText.value == PodcastSearchCase.TEXT && !model.typingDelay.value }
            check(opened)
        } finally { controller.closeComposeActivity() }
    }

    @Test fun allHasThePodcastSectionAndTheTabShowsAShowAndAnEpisode() = search(HttpResult(200, PodcastSearchCase.body)) { opened ->
        await("the podcast rows") { shows(PodcastSearchCase.SHOW) }
        // R-PODSEARCH-1 item 3: the section heading "Podcasts" in All, after the music sections, which have no rows.
        compose.onNode(hasText("Podcasts")).assertExists()
        compose.onNodeWithText("Ho-Ho-Homegrown Hits", substring = true).assertExists()
        // R-PODSEARCH-1 items 1 and 4: the tab Podcasts with its count. The crate gives two rows and more.
        compose.onNodeWithText("Podcasts 2+").performClick()
        await("the tab Podcasts") { shows("Show") && shows("Episode") }
        compose.onNodeWithText(PodcastSearchCase.SHOW).performClick()
        // The app has no page in the group podcast yet (podcast-search-task-001 §Open Points item 1).
        compose.waitForIdle()
        check(opened.isEmpty()) { "A podcast row opened $opened" }
    }

    @Test fun a404ShowsNoPodcastTabAndNoSection() = search(HttpResult(404, ByteArray(0))) { _ ->
        await("the music tabs") { shows("Labels") }
        compose.waitForIdle()
        compose.onAllNodesWithText("Podcasts", substring = true).assertCountEquals(0)
    }
}
