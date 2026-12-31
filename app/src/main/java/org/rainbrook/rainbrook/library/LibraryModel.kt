package org.rainbrook.rainbrook.library

import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.LibraryList
import uniffi.musicindex_ffi.LibrarySegment as BindingSegment
import uniffi.musicindex_ffi.ListSort
import uniffi.musicindex_ffi.libraryListSorts

enum class LibrarySegment(val binding: BindingSegment, val list: LibraryList?) {
    New(BindingSegment.NEW, null),
    Artists(BindingSegment.ARTISTS, LibraryList.ARTISTS),
    Releases(BindingSegment.RELEASES, LibraryList.RELEASES),
    Tracks(BindingSegment.TRACKS, LibraryList.TRACKS),
    Playlists(BindingSegment.PLAYLISTS, LibraryList.PLAYLISTS),
    Podcasts(BindingSegment.PODCASTS, null);

    companion object {
        fun fromBinding(segment: BindingSegment): LibrarySegment = entries.first { it.binding == segment }
    }
}

enum class LibraryShow { AllReleases, DownloadedOnly, PrivateFeedsOnly }

internal fun <T> LibraryShow.filterRows(
    rows: List<T>,
    itemState: (T) -> LibraryItemState,
    isPrivate: (T) -> Boolean,
): List<T> = when (this) {
    LibraryShow.AllReleases -> rows
    LibraryShow.DownloadedOnly -> rows.filter {
        when (itemState(it)) {
            LibraryItemState.Downloaded, is LibraryItemState.Partly -> true
            else -> false
        }
    }
    LibraryShow.PrivateFeedsOnly -> rows.filter(isPrivate)
}

enum class LibraryLayout { Rows, Tiles }
enum class MenuGroup { Sort, Show, View }

sealed interface MenuEntry {
    data class Sort(val value: ListSort) : MenuEntry
    data class Show(val value: LibraryShow) : MenuEntry
    data class View(val value: LibraryLayout) : MenuEntry
}

data class MenuGroupView(val group: MenuGroup, val entries: List<MenuEntry>, val selected: MenuEntry)


private val listSegments = LibrarySegment.entries.filter { it.list != null }

data class LibraryState(
    val segment: LibrarySegment = LibrarySegment.Artists,
    val show: LibraryShow = LibraryShow.AllReleases,
    /** The layout of each segment that has a list. */
    val layouts: Map<LibrarySegment, LibraryLayout> = listSegments.associateWith { LibraryLayout.Rows },
    val selected: Boolean = false,
) {
    /** The layout of the current segment. */
    val view: LibraryLayout get() = layout(segment)

    fun shownSegment(firstSegment: LibrarySegment?): LibrarySegment? = if (selected) segment else firstSegment

    fun select(segment: LibrarySegment): LibraryState = copy(segment = segment, selected = true)

    fun menu(sort: ListSort): List<MenuGroupView> {
        val list = segment.list ?: return emptyList()
        // Rainbrook ADR 0046 item 11.2: the Show group is only on Releases.
        return listOfNotNull(
            MenuGroupView(MenuGroup.Sort, libraryListSorts(list).map { MenuEntry.Sort(it) }, MenuEntry.Sort(sort)),
            if (segment == LibrarySegment.Releases)
                MenuGroupView(MenuGroup.Show, LibraryShow.entries.map { MenuEntry.Show(it) }, MenuEntry.Show(show))
            else null,
            MenuGroupView(MenuGroup.View, LibraryLayout.entries.map { MenuEntry.View(it) }, MenuEntry.View(view)),
        )
    }

    fun choose(entry: MenuEntry): LibraryState = when (entry) {
        is MenuEntry.Sort -> this
        is MenuEntry.Show -> copy(show = entry.value)
        is MenuEntry.View -> if (segment.list == null) this else withLayout(segment, entry.value)
    }

    fun layout(segment: LibrarySegment): LibraryLayout = layouts[segment] ?: LibraryLayout.Rows
    fun withLayout(segment: LibrarySegment, layout: LibraryLayout) = copy(layouts = layouts + (segment to layout))

    fun encode(): List<String> = listOf("library4", segment.name, show.name, selected.toString()) +
        listSegments.map { layout(it).name }

    companion object {
        fun decode(values: List<String>): LibraryState = runCatching {
            require(values.size == 4 + listSegments.size && values[0] == "library4")
            LibraryState(
                segment = LibrarySegment.valueOf(values[1]),
                show = LibraryShow.valueOf(values[2]),
                selected = values[3].toBooleanStrict(),
                layouts = listSegments.zip(values.drop(4).map(LibraryLayout::valueOf)).toMap(),
            )
        }.getOrElse { LibraryState() }
    }
}

val LibrarySegment.listIndex: Int get() = when (this) {
    LibrarySegment.Artists -> 0
    LibrarySegment.Releases -> 1
    LibrarySegment.Tracks -> 2
    LibrarySegment.Playlists -> 3
    LibrarySegment.New, LibrarySegment.Podcasts -> -1
}
