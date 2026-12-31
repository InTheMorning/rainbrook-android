package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.testSearchModel
import uniffi.musicindex_ffi.*

/**
 * The browse list loads a page only near its end. The Rainbrook iPhone grid in one list row loaded each page with no
 * scroll (Rainbrook 03cb4c4). This list must stop when it has [NEAR_ITEMS] rows below the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BrowsePagingTest {
    @get:Rule val compose = createComposeRule()

    private val pageRows = 10
    private val pages = 10

    private fun page(index: Int) = (0 until pageRows).map { row ->
        val id = "feed-${index * pageRows + row}"
        RecentFeedRow(isExplicit = false, id = id, feedGuid = id, title = "Release $id", imageUrl = null, releaseDate = null,
            subtitle = "Artist", subtitleIsFallback = false, confirmedPublisher = null, unconfirmedPublisher = null,
            typeWord = "Album")
    }

    @Test fun pagesStopWithNoScrollAndContinueAtTheEnd() {
        val rows = mutableStateListOf<RecentFeedRow>().apply { addAll(page(0)) }
        lateinit var state: LazyListState
        compose.setContent {
            MaterialTheme {
                state = rememberLazyListState()
                NeedAtEnd(state, rows.lastOrNull()?.id, { last ->
                    if (last == rows.lastOrNull()?.id && rows.size < pageRows * pages) rows.addAll(page(rows.size / pageRows))
                }, {})
                LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                    recentFeedRows(rows, {})
                    item(key = endKey(rows.isEmpty())) {}
                }
            }
        }
        compose.waitForIdle()
        val loaded = rows.size
        assertTrue("A list with no scroll loaded $loaded of ${pageRows * pages} rows", loaded < pageRows * pages)
        val lastVisible = state.layoutInfo.visibleItemsInfo.last().index
        assertTrue("The list stops with $NEAR_ITEMS rows below the screen", lastVisible < state.layoutInfo.totalItemsCount - 1 - NEAR_ITEMS)
        compose.waitForIdle()
        assertEquals(loaded, rows.size)
        compose.runOnIdle { runBlocking { state.scrollToItem(loaded) } }
        compose.waitForIdle()
        assertTrue("A scroll to the end loads the next page", rows.size > loaded)
    }
    @Config(qualifiers = "en-w320dp-h1000dp")
    @Test fun theReversedArtistRailLeavesRoomForBothTileColumns() {
        val store = ViewModelStore()
        val opened = mutableListOf<Page>()
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        val selections = MutableStateFlow(readListSelections(null, ListLayout.ROWS)
            .selectSort(PhoneList.BROWSE_ARTISTS, ListSort.Z_TO_A)
            .selectLayout(PhoneList.BROWSE_ARTISTS, ListLayout.TILES))
        val model = compose.runOnUiThread {
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            testSearchModel(store, owner.lifecycle, selections) { url, _, _ ->
                val body = when {
                    url == nodeOptionsUrl(defaultNode()) -> """{"capabilities":["sort"]}"""
                    url.contains("/artist-names") -> """
                        {"data":[{"kind":"name","key":"zora","name":"Zora","sort_name":"zora","release_count":1},
                         {"kind":"name","key":"zed","name":"Zed","sort_name":"zed","release_count":1},
                         {"kind":"name","key":"one","name":"1","sort_name":"1","release_count":1}],
                         "pagination":{"has_more":false,"cursor":null},"meta":{"api_version":"1","node_pubkey":"node"}}
                    """.trimIndent()
                    else -> """{"data":[],"pagination":{"has_more":false,"cursor":null}}"""
                }
                HttpResult(200, body.toByteArray())
            }.also { it.selectBrowse(BrowseTab.ARTISTS) }
        }
        try {
            compose.setContent {
                MaterialTheme {
                    BrowseTabs(model, BrowseTab.entries.associateWith { rememberLazyListState() }, { opened += it }, {})
                }
            }
            compose.waitUntil(5_000) { model.artistBrowser(BrowseTab.ARTISTS)?.views?.value?.rows?.size == 3 }
            val tiles = compose.onAllNodesWithTag("library-tile", useUnmergedTree = true)
            val left = tiles[0].assertIsDisplayed().getUnclippedBoundsInRoot()
            val right = tiles[1].assertIsDisplayed().getUnclippedBoundsInRoot()
            val rail = compose.onNodeWithContentDescription("Letter").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertEquals(left.top, right.top)
            assertTrue(left.right < right.left)
            assertTrue(right.right <= rail.left)
            compose.onNodeWithText("Zed").performClick()
            assertEquals(listOf<Page>(Page.ArtistName("zed", "Zed")), opened)
        } finally {
            compose.runOnUiThread { store.clear() }
        }
    }

}
