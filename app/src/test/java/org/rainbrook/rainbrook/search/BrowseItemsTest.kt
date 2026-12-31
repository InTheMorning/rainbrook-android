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

    @Test fun reversedTileLinesStartAtEachLetterAndKeepBothTargets() {
        val rows = listOf(row("z1", "Z"), row("z2", "Z"), row("z3", "Z"), row("b", "B"), row("none", "#"))
        val groups = listOf(ArtistBrowseGroup("z", "Z", 0u, 3u),
            ArtistBrowseGroup("b", "B", 3u, 1u), ArtistBrowseGroup("other", "#", 4u, 1u))
        val lines = browseItems(rows, groups, tiles = true)
        assertEquals(listOf("Z", "B", "#"), lines.filterIsInstance<BrowseItem.Heading>().map { it.letter })
        assertEquals(listOf(listOf("z1", "z2"), listOf("z3"), listOf("b"), listOf("none")),
            lines.filterIsInstance<BrowseItem.Row>().map { line -> line.entries.map { it.id } })
        assertEquals(0, jumpIndex(lines, "z2"))
        assertEquals(5, jumpIndex(lines, "none"))
    }

    @Test fun newestRowsHaveNoHeadingAndArtistNamesOpenTheirPage() {
        val rows = listOf(row("one", null), row("two", null))
        assertTrue(browseItems(rows, emptyList()).all { it is BrowseItem.Row })
        assertEquals(Page.ArtistName("one", "one"), rows.first().target.page())
    }

}
