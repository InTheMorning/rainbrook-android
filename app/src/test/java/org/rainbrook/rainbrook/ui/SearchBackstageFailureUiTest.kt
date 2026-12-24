package org.rainbrook.rainbrook.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.PodcastSearchCase
import org.rainbrook.rainbrook.search.SearchModel
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.BrowseTab
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.SearchListScope

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchBackstageFailureUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()
    private val failureText = "musicindex is not available"
    private val failure = HttpResult(500, byteArrayOf())

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @After fun cleanup() = store.clear()

    @Test fun allShowsTheBackstageFailureAndKeepsTheOtherRows() = search(SearchListScope.BACKSTAGE) {
        // This test records the present result. The orchestrator decides if it changes.
        compose.onNodeWithText(failureText).assertExists()
        assertSharedRows()
        compose.onNodeWithText(PodcastSearchCase.SHOW).assertExists()
        compose.onNodeWithText("Ho-Ho-Homegrown Hits").assertExists()
    }

    @Test fun allHidesThePodcastsFailureAndKeepsTheOtherRows() = search(SearchListScope.PODCASTS) {
        // This test records the present result. The orchestrator decides if it changes.
        compose.onNodeWithText(failureText).assertDoesNotExist()
        assertSharedRows()
        compose.onNodeWithText(PodcastSearchCase.SHOW).assertDoesNotExist()
        compose.onNodeWithText("Ho-Ho-Homegrown Hits").assertDoesNotExist()
        compose.onNodeWithText("Backstage Scope Label").assertDoesNotExist()
    }

    @Test fun retryButtonRequestsOnlyTheFailedScope() {
        val retried = mutableListOf<String>()
        search(SearchListScope.BACKSTAGE, onRetry = { retried.add(it) }) {
            val retry = RuntimeEnvironment.getApplication().getString(R.string.try_again)
            compose.onNodeWithText(retry).performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
            compose.waitUntil(10_000) {
                ShadowLooper.idleMainLooper()
                retried.isNotEmpty()
            }
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            assertEquals(1, retried.size)
            assertTrue(retried.single().contains("agreed_role_other_than=artist"))
            compose.onNodeWithText(failureText).assertDoesNotExist()
        }
    }

    @Test fun emptyResultEllipsizesTheLongQueryOnTheThirdLine() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val query = "rain ".repeat(60)
            controller.get().setContent { MaterialTheme { SearchEmptyResult(query) } }
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("No results for", substring = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            val layout = layouts.single()
            assertEquals(3, layout.lineCount)
            assertTrue(layout.isLineEllipsized(2))
        } finally { controller.closeComposeActivity() }
    }

    private fun assertSharedRows() {
        for (title in listOf("Rain Songs", "Drizzle", "Shared Artist", "Shared Label")) {
            compose.onNodeWithText(title).assertExists()
        }
    }

    private fun search(failedScope: SearchListScope, onRetry: ((String) -> Unit)? = null, assertions: () -> Unit) {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        var retrying = false
        val model = SearchModel({ url, _, _ ->
            if (retrying) onRetry?.invoke(url)
            response(url, failedScope.takeUnless { retrying })
        },
            System::currentTimeMillis, Dispatchers.Main, Dispatchers.Main, lifecycle, language = MutableStateFlow("en"))
        store.put("search", model)
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> throw IOException("No network in the test") },
            System::currentTimeMillis, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), privateHttp = { throw IOException("No network in the test") }, language = MutableStateFlow("en"))
        store.put("library", library)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent { MaterialTheme {
                SearchRoot(model, library, rememberLazyListState(), BrowseTab.entries.associateWith { rememberLazyListState() },
                    {}, {})
            } }
            model.submit(PodcastSearchCase.TEXT)
            awaitResults(model, failedScope)
            compose.onNodeWithContentDescription("All").assertIsSelected()
            retrying = onRetry != null
            assertions()
        } finally { controller.closeComposeActivity() }
    }

    private fun awaitResults(model: SearchModel, failedScope: SearchListScope) {
        val deadline = System.currentTimeMillis() + 15_000
        while (true) {
            compose.waitForIdle()
            ShadowLooper.idleMainLooper()
            val scopes = model.views.value.scopes
            if (model.openedText.value == PodcastSearchCase.TEXT && scopes.size == SearchListScope.entries.size &&
                scopes.all { it.state != ListState.Loading } && scopes.any { it.state is ListState.Failed }) {
                assertEquals(listOf(failedScope), scopes.filter { it.state is ListState.Failed }.map { it.scope })
                for (scope in scopes.filter { it.scope != failedScope }) {
                    check(scope.rows.isNotEmpty()) { "The scope ${scope.scope} has no rows." }
                }
                if (failedScope != SearchListScope.BACKSTAGE) {
                    val backstage = scopes.single { it.scope == SearchListScope.BACKSTAGE }
                    assertEquals(listOf("Backstage Scope Label"), backstage.rows.map { it.title })
                }
                return
            }
            check(System.currentTimeMillis() < deadline) { "The search did not finish in 15 s." }
        }
    }

    private fun response(url: String, failedScope: SearchListScope?): HttpResult {
        val parameters = url.substringAfter('?').split('&')
        return when {
            url.endsWith("/v1/node/capabilities") -> HttpResult(200,
                """{"search_filters":{"publisher":["agreed_role_other_than"]}}""".toByteArray())
            PodcastSearchCase.isPodcast(url) ->
                if (failedScope == SearchListScope.PODCASTS) failure else HttpResult(200, PodcastSearchCase.body)
            "agreed_role_other_than=artist" in parameters ->
                if (failedScope == SearchListScope.BACKSTAGE) failure else page(
                    """{"entity_type":"publisher","entity_id":"b1","title":"Backstage Scope Label","rank":1,"quality_score":0,"agreed_roles":["label"],"two_way_link_count":1}""")
            "type=publisher" in parameters -> page(
                """{"entity_type":"publisher","entity_id":"p1","title":"Shared Artist","rank":1,"quality_score":0,"agreed_roles":["artist"],"two_way_link_count":1}""",
                """{"entity_type":"publisher","entity_id":"p2","title":"Shared Label","rank":2,"quality_score":0,"agreed_roles":["label"],"two_way_link_count":1}""")
            "type=feed" in parameters -> page(
                """{"entity_type":"feed","entity_id":"f1","title":"Rain Songs","rank":1,"quality_score":0,"release_kind":"album"}""")
            "type=track" in parameters -> page(
                """{"entity_type":"track","entity_id":"t1","feed_guid":"f1","title":"Drizzle","feed_title":"Rain Songs","rank":1,"quality_score":0}""")
            else -> page()
        }
    }

    private fun page(vararg rows: String) = HttpResult(200,
        """{"data":[${rows.joinToString()}],"pagination":{"has_more":false},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray())
}
