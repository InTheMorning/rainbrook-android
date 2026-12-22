package org.rainbrook.rainbrook.search

import androidx.annotation.StringRes
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.LibrarySearchRow
import uniffi.musicindex_ffi.SearchListAllView
import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListScope
import uniffi.musicindex_ffi.SearchListScopeView

/** One section of the scope All, in screen sequence (ADR 0013 R-NAV-14 item 2). */
sealed interface AllSection {
    /** The matching Library rows, in the sequence of the Library source. */
    data class Library(val rows: List<LibrarySearchRow>) : AllSection
    /** One index section. A section with a heading has a string resource for its title. */
    data class Index(@StringRes val title: Int?, val rows: List<SearchListRow>) : AllSection
}

/** Gives the sections of the scope All. A section with no rows is not in the list. */
fun allSections(library: List<LibrarySearchRow>, all: SearchListAllView): List<AllSection> = buildList {
    if (library.isNotEmpty()) add(AllSection.Library(library))
    if (all.releases.isNotEmpty()) add(AllSection.Index(R.string.scope_releases, all.releases))
    if (all.tracks.isNotEmpty()) add(AllSection.Index(R.string.scope_tracks, all.tracks))
    if (all.publishers.isNotEmpty()) add(AllSection.Index(R.string.group_publishers, all.publishers))
    // musicindex ADR 0149 R-PODSEARCH-1 item 3: Podcasts after the music sections. The crate gives no section after a 404.
    all.podcasts?.takeIf { it.isNotEmpty() }?.let { add(AllSection.Index(R.string.scope_podcasts, it)) }
}

/** Only the Podcasts scope shows its error (musicindex ADR 0149 R-PODSEARCH-2). */
internal fun SearchListScopeView.isShownIn(selected: SearchListScope?): Boolean =
    if (selected == null) scope != SearchListScope.PODCASTS else scope == selected
