package org.rainbrook.rainbrook.library

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.ListSort
import uniffi.musicindex_ffi.libraryListSorts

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
        fun filtered(show: LibraryShow) = show.filterRows(rows.keys.toList(), rows::getValue, privateRows::contains)

        assertEquals(rows.keys.toList(), filtered(LibraryShow.AllReleases))
        assertEquals(listOf("partly downloaded", "downloaded", "private and downloaded"), filtered(LibraryShow.DownloadedOnly))
        assertEquals(listOf("private with no download", "private and downloaded"), filtered(LibraryShow.PrivateFeedsOnly))
    }

    @Test fun eachMenuUsesBindingSortsAndCurrentSelection() {
        LibrarySegment.entries.forEach { segment ->
            val state = LibraryState(segment)
            val list = segment.list
            if (list == null) {
                assertTrue(state.menu(ListSort.NEWEST).isEmpty())
                return@forEach
            }
            libraryListSorts(list).forEach { sort ->
                val menu = state.menu(sort)
                val expectedGroups = if (segment == LibrarySegment.Releases)
                    listOf(MenuGroup.Sort, MenuGroup.Show, MenuGroup.View)
                else listOf(MenuGroup.Sort, MenuGroup.View)
                assertEquals(expectedGroups, menu.map { it.group })
                assertEquals(libraryListSorts(list).map { MenuEntry.Sort(it) }, menu.first().entries)
                assertEquals(MenuEntry.Sort(sort), menu.first().selected)
            }
        }
    }

    @Test fun choicesKeepScreenSelectionsAndLeaveSortToBinding() {
        val state = LibraryState(LibrarySegment.Playlists, LibraryShow.PrivateFeedsOnly)
            .choose(MenuEntry.View(LibraryLayout.Tiles))
        for (current in listOf(state, state.select(state.segment))) {
            val entries = current.menu(ListSort.Z_TO_A).flatMap { it.entries } + MenuEntry.Show(LibraryShow.AllReleases)
            entries.forEach { entry ->
                assertEquals(rule, when (entry) {
                    is MenuEntry.Sort -> current
                    is MenuEntry.Show -> current.copy(show = entry.value)
                    is MenuEntry.View -> current.copy(layouts = current.layouts + (current.segment to entry.value))
                }, current.choose(entry))
            }
        }
        LibrarySegment.entries.forEach { assertEquals(rule, state.copy(segment = it, selected = true), state.select(it)) }
    }

    @Test fun aViewChoiceChangesOnlyTheCurrentSegment() {
        val lists = LibrarySegment.entries.filter { it.list != null }
        lists.forEach { chosen ->
            val state = LibraryState(chosen).choose(MenuEntry.View(LibraryLayout.Tiles))
            lists.forEach { segment ->
                val expected = if (segment == chosen) LibraryLayout.Tiles else LibraryLayout.Rows
                assertEquals("$chosen, $segment", expected, state.select(segment).view)
            }
            assertEquals(LibraryState(chosen), state.choose(MenuEntry.View(LibraryLayout.Rows)))
        }
    }

    @Test fun savedStateRestoresScreenSelectionsWithoutSort() {
        LibrarySegment.entries.forEach { segment -> LibraryShow.entries.forEach { show ->
            LibraryLayout.entries.forEach { layout ->
                LibrarySegment.entries.filter { it.list != null }.forEach { list ->
                    // Each list has a layout that is different from the layout of the other lists.
                    val state = LibraryState(list, show).choose(MenuEntry.View(layout)).select(segment)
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
        val values = LibraryState(LibrarySegment.Tracks, LibraryShow.DownloadedOnly)
            .choose(MenuEntry.View(LibraryLayout.Tiles)).encode()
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
