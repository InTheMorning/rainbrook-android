package org.rainbrook.rainbrook.library

import org.junit.Assert.*
import org.junit.Test

class LibraryModelTest {
    @Test fun segmentsStartOnReleasesInDesignOrder() {
        assertEquals(listOf(LibrarySegment.Releases, LibrarySegment.Artists, LibrarySegment.Tracks,
            LibrarySegment.Playlists), LibrarySegment.entries)
        assertEquals(LibrarySegment.Releases, LibrarySegment.first)
        assertEquals(LibrarySegment.Releases, LibraryState().segment)
    }

    @Test fun menuHasOrderedGroupsEntriesAndDefaults() {
        assertEquals(listOf(
            MenuGroupView(MenuGroup.Sort, listOf(MenuEntry.Sort(LibrarySort.Newest), MenuEntry.Sort(LibrarySort.Oldest),
                MenuEntry.Sort(LibrarySort.AToZ), MenuEntry.Sort(LibrarySort.ZToA)), MenuEntry.Sort(LibrarySort.Newest)),
            MenuGroupView(MenuGroup.Show, listOf(MenuEntry.Show(LibraryShow.AllReleases),
                MenuEntry.Show(LibraryShow.DownloadedOnly), MenuEntry.Show(LibraryShow.PrivateFeedsOnly)),
                MenuEntry.Show(LibraryShow.AllReleases)),
            MenuGroupView(MenuGroup.View, listOf(MenuEntry.View(LibraryView.Rows), MenuEntry.View(LibraryView.Tiles)),
                MenuEntry.View(LibraryView.Rows)),
        ), LibraryState().menu)
    }

    @Test fun choicesChangeOnlyTheirGroup() {
        val state = LibraryState(LibrarySegment.Playlists, LibrarySort.ZToA,
            LibraryShow.PrivateFeedsOnly, LibraryView.Tiles)
        state.menu.flatMap { it.entries }.forEach { entry ->
            val expected = when (entry) {
                is MenuEntry.Sort -> state.copy(sort = entry.value)
                is MenuEntry.Show -> state.copy(show = entry.value)
                is MenuEntry.View -> state.copy(view = entry.value)
            }
            val chosen = state.choose(entry)
            assertEquals(expected, chosen)
            assertEquals(entry, chosen.menu.single { entry in it.entries }.selected)
        }
        LibrarySegment.entries.forEach { assertEquals(state.copy(segment = it), state.select(it)) }
    }

    @Test fun emptySegmentsHaveOnlyTheirActionsHeadingsAndNotes() {
        assertEquals(listOf(LibraryItem.AddPrivateFeed, LibraryItem.Note(LibrarySegment.Releases)), LibraryState().items)
        assertEquals(listOf(LibraryItem.Note(LibrarySegment.Artists)), LibraryState(segment = LibrarySegment.Artists).items)
        assertEquals(listOf(LibraryItem.Note(LibrarySegment.Tracks)), LibraryState(segment = LibrarySegment.Tracks).items)
        assertEquals(listOf(
            LibraryItem.SectionHeading(PlaylistSection.YourPlaylists, true),
            LibraryItem.SectionHeading(PlaylistSection.CuratorsYouFollow, false),
            LibraryItem.SectionHeading(PlaylistSection.PublicPlaylists, false),
        ), LibraryState(segment = LibrarySegment.Playlists).items)
        LibrarySegment.entries.forEach { assertFalse(LibraryState(segment = it).hasRows) }
    }

    @Test fun savedStateRestoresAllSelections() {
        LibrarySegment.entries.forEach { segment ->
            LibrarySort.entries.forEach { sort ->
                LibraryShow.entries.forEach { show ->
                    LibraryView.entries.forEach { view ->
                        val state = LibraryState(segment, sort, show, view)
                        assertEquals(listOf("library1", segment.name, sort.name, show.name, view.name), state.encode())
                        assertEquals(state, LibraryState.decode(state.encode()))
                    }
                }
            }
        }
    }

    @Test fun invalidSavedStateReturnsDefaults() {
        val values = LibraryState(LibrarySegment.Tracks, LibrarySort.Oldest,
            LibraryShow.DownloadedOnly, LibraryView.Tiles).encode()
        values.indices.forEach { index ->
            assertEquals(LibraryState(), LibraryState.decode(values.toMutableList().also { it[index] = "unknown" }))
            assertEquals(LibraryState(), LibraryState.decode(values.take(index)))
        }
        assertEquals(LibraryState(), LibraryState.decode(values + "extra"))
    }
}
