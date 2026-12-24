package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.*

class BrowseItemsTest {
    private fun row(id: String, heading: String?) = ArtistBrowseRow(false, id, id, null, RowDotColor.ARTIST,
        false, LinkState.NAME, "Artist name", heading, SearchListRowTarget.ArtistName(id, id))

    @Test fun headingsUseGroupsAndKeepRepeatedLettersUnique() {
        val rows = listOf(row("a1", "A"), row("a2", "A"), row("b", "B"), row("a3", "A"), row("none", null))
        val items = browseItems(rows, listOf(ArtistBrowseGroup("A", "A", 0u, 2u),
            ArtistBrowseGroup("B", "B", 2u, 1u), ArtistBrowseGroup("A-2", "A", 3u, 1u)))
        assertEquals(listOf("heading:A", "a1", "a2", "heading:B", "b", "heading:A-2", "a3", "none"), items.map { it.key })
        assertEquals(items.size, items.map { it.key }.toSet().size)
        assertTrue(browseItems(rows, emptyList()).all { it is BrowseItem.Row })
        assertEquals(0, jumpIndex(items, "a1"))
        assertEquals(2, jumpIndex(items, "a2"))
        assertEquals(3, jumpIndex(items, "b"))
        assertEquals(7, jumpIndex(items, "none"))
        assertNull(jumpIndex(items, "missing"))
        assertTrue(browseItems(emptyList(), emptyList()).isEmpty())
    }

    @Test fun newestRowsHaveNoHeadingAndArtistNamesOpenTheirPage() {
        val rows = listOf(row("one", null), row("two", null))
        assertTrue(browseItems(rows, emptyList()).all { it is BrowseItem.Row })
        assertEquals(Page.ArtistName("one", "one"), rows.first().target.page())
    }

}
