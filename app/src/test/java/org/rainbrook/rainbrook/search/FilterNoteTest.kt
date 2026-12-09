package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.FilterState

class FilterNoteTest {
    @Test fun partialAndTooManyExclusionsShowTheBindingNote() {
        val partial = FilterState.Partial(listOf("host:"), "Not fully filtered: host:")
        val exclusions = FilterState.TooManyExclusions("Music Index takes up to 10 exclusions")
        assertEquals(partial.note, partial.shownNote())
        assertEquals(exclusions.note, exclusions.shownNote())
    }

    @Test fun offFullAndNoRowHaveNoNote() {
        assertNull(FilterState.Off.shownNote())
        assertNull(FilterState.Full.shownNote())
        assertNull(FilterState.NoRow.shownNote())
    }
}
