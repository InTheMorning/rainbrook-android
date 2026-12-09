package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.FilterState

/** Gives the note to show for a filter state, or null (musicindex ADR 0128 R-QUERY-26). */
fun FilterState.shownNote(): String? = when (this) {
    is FilterState.Partial -> note
    is FilterState.TooManyExclusions -> note
    else -> null
}
