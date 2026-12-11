package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.*

class BrowseItemsTest {
    private fun row(id: String, heading: String?) = ArtistBrowseRow(id, id, null, RowDotColor.ARTIST,
        true, "Artist name", heading, SearchListRowTarget.ArtistName(id, id))

    @Test fun headingsUseTheFirstRowIdAndKeepRepeatedLettersUnique() {
        val rows = listOf(row("a1", "A"), row("a2", "A"), row("b", "B"), row("a3", "A"), row("none", null))
        val items = browseItems(rows)
        assertEquals(listOf("heading:a1", "a1", "a2", "heading:b", "b", "heading:a3", "a3", "none"), items.map { it.key })
        assertEquals(items.size, items.map { it.key }.toSet().size)
        assertEquals(0, jumpIndex(items, "a1"))
        assertEquals(2, jumpIndex(items, "a2"))
        assertEquals(3, jumpIndex(items, "b"))
        assertEquals(7, jumpIndex(items, "none"))
        assertNull(jumpIndex(items, "missing"))
        assertTrue(browseItems(emptyList()).isEmpty())
    }

    @Test fun thePositionFollowsTheRowWhenItsHeadingMoves() {
        val items = browseItems(listOf(row("a0", "A"), row("a1", "A"), row("b", "B")))
        assertEquals(0, anchorIndex(items, "heading:a0"))
        assertEquals(2, anchorIndex(items, "heading:a1"))
        assertEquals(4, anchorIndex(items, "b"))
        assertNull(anchorIndex(items, "end"))
        assertNull(anchorIndex(items, null))
    }

    @Test fun newestRowsHaveNoHeadingAndArtistNamesOpenTheirPage() {
        val rows = listOf(row("one", null), row("two", null))
        assertTrue(browseItems(rows).all { it is BrowseItem.Row })
        assertEquals(Page.ArtistName("one", "one"), rows.first().target.page())
    }

    @Test fun pagingPrefersTheEndAndStopsAfterFailuresOrNewRows() {
        ArtistBrowseList("https://node.example", false).use { list ->
            val view = list.view().copy(canLoadMore = true, canLoadEarlier = true)
            assertEquals(ArtistBrowseEvent.LoadMore, nextBrowsePage(view, true, true, 0))
            assertEquals(ArtistBrowseEvent.LoadEarlier, nextBrowsePage(view, true, false, 0))
            assertNull(nextBrowsePage(view, false, false, 0))
            assertNull(nextBrowsePage(view.copy(rows = listOf(row("a", "A"))), true, true, 0))
            assertNull(nextBrowsePage(view.copy(state = ListState.Failed("offline")), false, true, 0))
            assertNull(nextBrowsePage(view.copy(earlierState = ListState.Failed("offline")), true, false, 0))
            assertEquals(ArtistBrowseEvent.LoadEarlier,
                nextBrowsePage(view.copy(state = ListState.Loading), true, true, 0))
            assertNull(nextBrowsePage(view.copy(canLoadMore = false, canLoadEarlier = false), true, true, 0))
        }
    }
}
