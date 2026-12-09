package org.rainbrook.rainbrook.search

import androidx.annotation.StringRes
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.SearchLibraryItem
import uniffi.musicindex_ffi.SearchListAllView
import uniffi.musicindex_ffi.SearchListRow

/** One section of the scope All, in screen sequence (ADR 0004 R-NAV-14 item 2). */
sealed interface AllSection {
    /** The matching Library rows, in the sequence of the Library source. */
    data class Library(val rows: List<SearchLibraryItem>) : AllSection
    /** One index section. `title` is a string resource. */
    data class Index(@StringRes val title: Int, val rows: List<SearchListRow>) : AllSection
}

/** Gives the sections of the scope All. A section with no rows is not in the list. */
fun allSections(library: List<SearchLibraryItem>, all: SearchListAllView): List<AllSection> = buildList {
    if (library.isNotEmpty()) add(AllSection.Library(library))
    if (all.releases.isNotEmpty()) add(AllSection.Index(R.string.scope_releases, all.releases))
    if (all.tracks.isNotEmpty()) add(AllSection.Index(R.string.scope_tracks, all.tracks))
    if (all.publishers.isNotEmpty()) add(AllSection.Index(R.string.group_publishers, all.publishers))
}
