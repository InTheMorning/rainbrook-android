package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.RecentFeedRow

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
}
