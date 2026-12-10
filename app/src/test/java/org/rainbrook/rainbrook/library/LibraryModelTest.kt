package org.rainbrook.rainbrook.library

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.ListSort
import uniffi.musicindex_ffi.libraryListSorts

class LibraryModelTest {
    @Test fun segmentsStartOnReleasesInDesignOrder() {
        assertEquals(listOf(LibrarySegment.Releases, LibrarySegment.Artists, LibrarySegment.Tracks,
            LibrarySegment.Playlists), LibrarySegment.entries)
        assertEquals(LibrarySegment.Releases, LibraryState().segment)
    }

    @Test fun eachMenuUsesBindingSortsAndCurrentSelection() {
        LibrarySegment.entries.forEach { segment ->
            val state = LibraryState(segment)
            libraryListSorts(segment.list).forEach { sort ->
                val menu = state.menu(sort)
                assertEquals(listOf(MenuGroup.Sort, MenuGroup.Show, MenuGroup.View), menu.map { it.group })
                assertEquals(libraryListSorts(segment.list).map { MenuEntry.Sort(it) }, menu.first().entries)
                assertEquals(MenuEntry.Sort(sort), menu.first().selected)
            }
        }
    }

    @Test fun choicesKeepScreenSelectionsAndLeaveSortToBinding() {
        val state = LibraryState(LibrarySegment.Playlists, LibraryShow.PrivateFeedsOnly, LibraryLayout.Tiles)
        state.menu(ListSort.Z_TO_A).flatMap { it.entries }.forEach { entry ->
            assertEquals(when (entry) {
                is MenuEntry.Sort -> state
                is MenuEntry.Show -> state.copy(show = entry.value)
                is MenuEntry.View -> state.copy(view = entry.value)
            }, state.choose(entry))
        }
        LibrarySegment.entries.forEach { assertEquals(state.copy(segment = it), state.select(it)) }
    }

    @Test fun savedStateRestoresScreenSelectionsWithoutSort() {
        LibrarySegment.entries.forEach { segment -> LibraryShow.entries.forEach { show ->
            LibraryLayout.entries.forEach { layout ->
                val state = LibraryState(segment, show, layout)
                assertEquals(listOf("library2", segment.name, show.name, layout.name), state.encode())
                assertEquals(state, LibraryState.decode(state.encode()))
            }
        } }
    }

    @Test fun oldAndInvalidSavedStatesReturnDefaults() {
        assertEquals(LibraryState(), LibraryState.decode(listOf("library1", "Tracks", "Oldest", "DownloadedOnly", "Tiles")))
        val values = LibraryState(LibrarySegment.Tracks, LibraryShow.DownloadedOnly, LibraryLayout.Tiles).encode()
        values.indices.forEach { index ->
            assertEquals(LibraryState(), LibraryState.decode(values.toMutableList().also { it[index] = "unknown" }))
            assertEquals(LibraryState(), LibraryState.decode(values.take(index)))
        }
        assertEquals(LibraryState(), LibraryState.decode(values + "extra"))
    }
}
