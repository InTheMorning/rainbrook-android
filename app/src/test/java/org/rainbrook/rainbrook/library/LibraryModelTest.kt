package org.rainbrook.rainbrook.library

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.ListShow

class LibraryModelTest {
    @Test fun aRestoredStateUsesTheFirstSegmentUntilThePersonSelects() {
        val automatic = LibraryState(segment = LibrarySegment.New)
        val restored = LibraryState.decode(automatic.encode())
        assertFalse(rule, restored.selected)
        assertNull(rule, restored.shownSegment(null))
        assertEquals(rule, LibrarySegment.Artists, restored.shownSegment(LibrarySegment.Artists))
        val tracks = automatic.select(LibrarySegment.Tracks)
        val restoredTracks = LibraryState.decode(tracks.encode())
        assertTrue(rule, restoredTracks.selected)
        assertEquals(rule, LibrarySegment.Tracks, restoredTracks.shownSegment(null))
        assertEquals(rule, LibrarySegment.Tracks, restoredTracks.shownSegment(LibrarySegment.New))
    }

    @Test fun showFiltersKeepMatchingRowsInOrder() {
        val rows = linkedMapOf(
            "partly downloaded" to LibraryItemState.Partly(1u, 2u),
            "private with no download" to LibraryItemState.InLibrary,
            "downloaded" to LibraryItemState.Downloaded,
            "no download" to LibraryItemState.InLibrary,
            "private and downloaded" to LibraryItemState.Downloaded,
        )
        val privateRows = setOf("private with no download", "private and downloaded")
        fun filtered(show: ListShow) = show.filterRows(rows.keys.toList(), rows::getValue, privateRows::contains)

        assertEquals(rows.keys.toList(), filtered(ListShow.ALL_RELEASES))
        assertEquals(listOf("partly downloaded", "downloaded", "private and downloaded"), filtered(ListShow.DOWNLOADED_ONLY))
        assertEquals(listOf("private with no download", "private and downloaded"), filtered(ListShow.PRIVATE_FEEDS_ONLY))
    }

    @Test fun aSegmentChangeKeepsTheFilterAndLayouts() {
        val state = LibraryState(LibrarySegment.Playlists, ListShow.PRIVATE_FEEDS_ONLY)
            .withLayout(LibrarySegment.Playlists, LibraryLayout.Tiles)
        LibrarySegment.entries.forEach { assertEquals(rule, state.copy(segment = it, selected = true), state.select(it)) }
    }

    @Test fun aViewChoiceChangesOnlyTheCurrentSegment() {
        val lists = LibrarySegment.entries.filter { it.list != null }
        lists.forEach { chosen ->
            val state = LibraryState(chosen).withLayout(chosen, LibraryLayout.Tiles)
            lists.forEach { segment ->
                val expected = if (segment == chosen) LibraryLayout.Tiles else LibraryLayout.Rows
                assertEquals("$chosen, $segment", expected, state.select(segment).view)
            }
            assertEquals(LibraryState(chosen), state.withLayout(chosen, LibraryLayout.Rows))
        }
    }

    @Test fun savedStateRestoresScreenSelectionsWithoutSort() {
        LibrarySegment.entries.forEach { segment -> ListShow.entries.forEach { show ->
            LibraryLayout.entries.forEach { layout ->
                LibrarySegment.entries.filter { it.list != null }.forEach { list ->
                    // Each list has a layout that is different from the layout of the other lists.
                    val state = LibraryState(list, show).withLayout(list, layout).select(segment)
                    assertEquals(rule, state, LibraryState.decode(state.encode()))
                    assertEquals(rule, layout, LibraryState.decode(state.encode()).select(list).view)
                }
            }
        } }
    }

    @Test fun oldAndInvalidSavedStatesReturnDefaults() {
        assertEquals(LibraryState(), LibraryState.decode(listOf("library1", "Tracks", "Oldest", "DownloadedOnly", "Tiles")))
        assertEquals(LibraryState(), LibraryState.decode(listOf("library2", "Tracks", "DownloadedOnly", "Tiles")))
        assertEquals(rule, LibraryState(), LibraryState.decode(
            listOf("library3", "Tracks", "DownloadedOnly", "Rows", "Rows", "Tiles", "Rows"),
        ))
        val values = LibraryState(LibrarySegment.Tracks, ListShow.DOWNLOADED_ONLY)
            .withLayout(LibrarySegment.Tracks, LibraryLayout.Tiles).encode()
        values.indices.forEach { index ->
            assertEquals(LibraryState(), LibraryState.decode(values.toMutableList().also { it[index] = "unknown" }))
            assertEquals(LibraryState(), LibraryState.decode(values.take(index)))
        }
        assertEquals(LibraryState(), LibraryState.decode(values + "extra"))
    }

    private companion object {
        const val rule = "musicindex ADR 0155 R-NEW-1"
    }
}
