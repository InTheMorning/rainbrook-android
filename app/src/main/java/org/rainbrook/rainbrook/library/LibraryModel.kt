package org.rainbrook.rainbrook.library

enum class LibrarySegment {
    Releases, Artists, Tracks, Playlists;

    companion object { val first = Releases }
}

enum class LibrarySort { Newest, Oldest, AToZ, ZToA }
enum class LibraryShow { AllReleases, DownloadedOnly, PrivateFeedsOnly }
enum class LibraryView { Rows, Tiles }
enum class MenuGroup { Sort, Show, View }

sealed interface MenuEntry {
    data class Sort(val value: LibrarySort) : MenuEntry
    data class Show(val value: LibraryShow) : MenuEntry
    data class View(val value: LibraryView) : MenuEntry
}

data class MenuGroupView(val group: MenuGroup, val entries: List<MenuEntry>, val selected: MenuEntry)

enum class PlaylistSection { YourPlaylists, CuratorsYouFollow, PublicPlaylists }

sealed interface LibraryItem {
    data object AddPrivateFeed : LibraryItem
    data class SectionHeading(val section: PlaylistSection, val hasNew: Boolean) : LibraryItem
    data class Note(val segment: LibrarySegment) : LibraryItem
}

data class LibraryState(
    val segment: LibrarySegment = LibrarySegment.first,
    val sort: LibrarySort = LibrarySort.Newest,
    val show: LibraryShow = LibraryShow.AllReleases,
    val view: LibraryView = LibraryView.Rows,
) {
    fun select(segment: LibrarySegment): LibraryState = copy(segment = segment)

    val menu: List<MenuGroupView> get() = listOf(
        MenuGroupView(MenuGroup.Sort, LibrarySort.entries.map { MenuEntry.Sort(it) }, MenuEntry.Sort(sort)),
        MenuGroupView(MenuGroup.Show, LibraryShow.entries.map { MenuEntry.Show(it) }, MenuEntry.Show(show)),
        MenuGroupView(MenuGroup.View, LibraryView.entries.map { MenuEntry.View(it) }, MenuEntry.View(view)),
    )

    fun choose(entry: MenuEntry): LibraryState = when (entry) {
        is MenuEntry.Sort -> copy(sort = entry.value)
        is MenuEntry.Show -> copy(show = entry.value)
        is MenuEntry.View -> copy(view = entry.value)
    }

    // Future Library content goes before AddPrivateFeed and below each heading (ADR 0004 R-NAV-13).
    val items: List<LibraryItem> get() = when (segment) {
        LibrarySegment.Releases -> listOf(LibraryItem.AddPrivateFeed, LibraryItem.Note(segment))
        LibrarySegment.Artists, LibrarySegment.Tracks -> listOf(LibraryItem.Note(segment))
        LibrarySegment.Playlists -> PlaylistSection.entries.map {
            LibraryItem.SectionHeading(it, hasNew = it == PlaylistSection.YourPlaylists)
        }
    }

    val hasRows: Boolean get() = false

    fun encode(): List<String> = listOf("library1", segment.name, sort.name, show.name, view.name)

    companion object {
        fun decode(values: List<String>): LibraryState = runCatching {
            require(values.size == 5 && values[0] == "library1")
            LibraryState(
                LibrarySegment.valueOf(values[1]), LibrarySort.valueOf(values[2]),
                LibraryShow.valueOf(values[3]), LibraryView.valueOf(values[4]),
            )
        }.getOrElse { LibraryState() }
    }
}
