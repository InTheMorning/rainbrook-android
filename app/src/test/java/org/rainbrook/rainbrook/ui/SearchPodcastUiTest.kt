package org.rainbrook.rainbrook.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.PodcastSearchCase
import org.rainbrook.rainbrook.search.SearchModel
import org.rainbrook.rainbrook.search.testSearchModel
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.BrowseTab
import uniffi.musicindex_ffi.ListSort
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListRowTarget
import uniffi.musicindex_ffi.SearchListScope
import uniffi.musicindex_ffi.SearchRowEntity
import uniffi.musicindex_ffi.exampleQueries
import uniffi.musicindex_ffi.nodeOptions
import uniffi.musicindex_ffi.rowLines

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

    /** A tray segment reads only its spoken label, so a segment has a content description and no text. */
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true))
        .fetchSemanticsNodes().isNotEmpty()

    private val podcastsScope = "Podcasts, 2 or more results"

    @Test fun listFailureAlignsTextAndCallsRetry() {
        var retries = 0
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme { ListFailure("Network error") { retries++ } } }
            val message = compose.onNodeWithText("Network error").fetchSemanticsNode().boundsInRoot
            val label = compose.onNodeWithText("Try Again", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(message.left, label.left, 0.5f)
            compose.onNode(hasText("Try Again") and hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
            assertEquals(1, retries)
        } finally { controller.closeComposeActivity() }
    }

    /** Shows the search for "homegrown". The podcast request gets [podcast]. Each other request gets no rows. */
    private fun search(podcast: HttpResult, check: (opened: MutableList<Page>, model: SearchModel) -> Unit) {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val model = testSearchModel(store, lifecycle) { url, _, _ -> if (PodcastSearchCase.isPodcast(url)) podcast else HttpResult(200, empty) }
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> throw IOException("No network in the test") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), privateHttp = { throw IOException("No network in the test") }, language = MutableStateFlow("en"))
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
            check(opened, model)
        } finally { controller.closeComposeActivity() }
    }

    // musicindex ADR 0118 R-QUERY-21 item 2: the results with no rows show the example queries below their heading.
    @Test fun noResultsShowTheHeadingOfTheExamples() = search(HttpResult(200, empty)) { _, _ ->
        await("the empty result") { shows("No results for") }
        val heading = compose.onNode(hasText("Examples") and isHeading()).fetchSemanticsNode().boundsInRoot
        val firstExample = exampleQueries(nodeOptions(0u, ByteArray(0)).list.plan).first()
        val example = compose.onNodeWithText(firstExample, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(heading.bottom <= example.top)
        assertEquals(heading.left, example.left, 0.5f)
        compose.onNode(hasText(firstExample) and hasClickAction()).assertHeightIsAtLeast(48.dp)
    }

    @Test fun theSearchMenusUseTheBindingSort() = search(HttpResult(200, PodcastSearchCase.body)) { _, model ->
        await("the podcast rows") { shows(PodcastSearchCase.SHOW) }
        val allMenu = requireNotNull(model.views.value.all.menu)
        compose.onNodeWithContentDescription(allMenu.accessibleName).performClick()
        compose.onNodeWithText("Oldest").performClick()
        await("the sort changed") { model.views.value.sort == ListSort.OLDEST }
        compose.onNodeWithContentDescription(podcastsScope).performClick()
        val scopeMenu = requireNotNull(model.views.value.scopes.first { it.scope == SearchListScope.PODCASTS }.menu)
        compose.onNodeWithContentDescription(scopeMenu.accessibleName).performClick()
        compose.onNodeWithText("Relevance").performClick()
        await("the sort changed") { model.views.value.sort == ListSort.RELEVANCE }
    }

    @Config(qualifiers = "en-rUS-w480dp-h1000dp")
    @Test fun allHasThePodcastSectionAndTheTabShowsAShowAndAnEpisode() = search(HttpResult(200, PodcastSearchCase.body)) { opened, _ ->
        await("the podcast rows") { shows(PodcastSearchCase.SHOW) }
        // R-PODSEARCH-1 item 3: the section heading "Podcasts" in All, after the music sections, which have no rows.
        compose.onNode(hasText("Podcasts")).assertExists()
        compose.onNodeWithText("Ho-Ho-Homegrown Hits", substring = true).assertExists()
        // R-PODSEARCH-1 items 1 and 4: the tab Podcasts with its count. The crate gives two rows and more.
        compose.onNodeWithContentDescription(podcastsScope).performClick()
        await("the tab Podcasts") { shows("Show") && shows("Episode") }
        val date = PageDates.date(1_694_656_819L, Locale.US)
        compose.onNode(hasTestTag("episode-row") and hasText("Ho-Ho-Homegrown Hits") and hasText("Episode, Homegrown Hits") and hasText(date))
            .assertExists()
        // R-PODSEARCH-1 item 5: a tap opens the show page and the episode page in the group podcast.
        compose.onNodeWithText(PodcastSearchCase.SHOW).performClick()
        compose.onNodeWithText("Ho-Ho-Homegrown Hits").performClick()
        compose.waitForIdle()
        assertEquals(listOf(Page.Podcast("s1", null, PodcastSearchCase.SHOW), Page.Podcast("s1", "e1", "Ho-Ho-Homegrown Hits")),
            opened)
    }

    @Config(qualifiers = "en-rUS-w360dp-h780dp-mdpi")
    @Test fun theFullEpisodeDateFitsAt360Dp() {
        val title = "Ho-Ho-Homegrown Hits"
        val show = "Homegrown Hits"
        val pubDate = 1_694_656_819L
        val date = PageDates.date(pubDate, Locale.US)
        val row = SearchListRow(isExplicit = false, id = "episode", entity = SearchRowEntity.TRACK, entityId = "e1",
            feedGuid = "s1", title = title, dot = RowDotColor.TRACK,
            imageUrl = null, target = SearchListRowTarget.Episode("s1", "e1", title),
            lines = rowLines(RowList.SearchPodcasts, RowItem(RowItemKind.EPISODE, feedTitle = show,
                date = pubDate, durationSecs = 6_130), "en"))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent {
                MaterialTheme {
                    SearchRow(row) {}
                }
            }
            compose.onNode(hasTestTag("episode-row") and hasText(title)).assertExists()
            compose.onNodeWithText("$date · 1:42:10", useUnmergedTree = true).assertExists()
            compose.onNodeWithTag("library-state-frame", useUnmergedTree = true).assertExists()
            compose.onNodeWithContentDescription("More, $title").assertExists()

            val detail = "$date · 1:42:10"
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(detail, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            assertEquals(detail.length, layout.getLineEnd(0, visibleEnd = true))
        } finally { controller.closeComposeActivity() }
    }

    /**
     * R-PODSEARCH-1 item 7: on a narrow phone, the six scopes are one row that scrolls sideways. A selection moves
     * Podcasts into view with its complete label.
     */
    @Config(qualifiers = "w320dp-h800dp")
    @Test fun theScopeRowMovesPodcastsIntoView() = search(HttpResult(200, PodcastSearchCase.body)) { _, _ ->
        await("the tab Podcasts") { shows(podcastsScope) }
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        // The bounds before the clip of the row.
        fun podcasts() = compose.onNodeWithContentDescription(podcastsScope).fetchSemanticsNode().let { Rect(it.positionInRoot, it.size.toSize()) }
        check(podcasts().right > width) { "Podcasts is in view before the selection: ${podcasts()} in $width" }
        // R-PODSEARCH-1 item 8: at the row start, only the end edge has a fade.
        compose.onNodeWithTag("tray-fade-end").assertExists()
        compose.onNodeWithTag("tray-fade-start").assertDoesNotExist()
        compose.onNodeWithContentDescription("All").assertExists()
        check(compose.onNodeWithContentDescription("All").fetchSemanticsNode().boundsInRoot.left >= 0f) { "The row does not start at All" }
        compose.onNodeWithContentDescription(podcastsScope).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val bounds = podcasts()
        check(bounds.left >= 0f && bounds.right <= width) { "Podcasts is not in view: $bounds in $width" }
        val text = compose.onNodeWithTag("tray-label:Podcasts 2+", useUnmergedTree = true).fetchSemanticsNode()
        val textBounds = Rect(text.positionInRoot, text.size.toSize())
        check(textBounds.left >= bounds.left && textBounds.right <= bounds.right) { "The label is outside its segment" }
        val layouts = mutableListOf<TextLayoutResult>()
        text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        check(layouts.single().let { !it.hasVisualOverflow && it.lineCount == 1 }) { "The label of Podcasts is cut" }
        compose.onNodeWithContentDescription(podcastsScope).assertIsSelected()
        // Podcasts is the last segment, so the end edge has no fade after the scroll.
        compose.onNodeWithTag("tray-fade-end").assertDoesNotExist()
        compose.onNodeWithTag("tray-fade-start").assertExists()
    }

    @Config(qualifiers = "w900dp-h800dp")
    @Test fun aRowThatFitsShowsNoFade() = search(HttpResult(200, PodcastSearchCase.body)) { _, _ ->
        await("the tab Podcasts") { shows(podcastsScope) }
        compose.waitForIdle()
        compose.onNodeWithTag("tray-fade-start").assertDoesNotExist()
        compose.onNodeWithTag("tray-fade-end").assertDoesNotExist()
    }

    /** R-PODSEARCH-2: after a 404 the scope Podcasts stays and shows the note, with no section in All. */
    @Test fun a404KeepsThePodcastScopeWithTheNote() = search(HttpResult(404, ByteArray(0))) { _, _ ->
        await("the music tabs") { shows("Backstage") }
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Podcasts", substring = true).assertCountEquals(1)
        compose.onAllNodesWithText("Podcasts", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("This index has no podcasts.").assertCountEquals(0)
        compose.onNodeWithContentDescription("Podcasts", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        await("the note") { shows("This index has no podcasts.") }
        compose.onAllNodesWithText("Try Again").assertCountEquals(0)
    }
}
