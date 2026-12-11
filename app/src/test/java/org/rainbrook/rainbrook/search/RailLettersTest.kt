package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test

class RailLettersTest {
    @Test fun railShowsForAlphabeticRowsAndStaysWhileAJumpLoads() {
        assertTrue(showLetterRail(uniffi.musicindex_ffi.ArtistBrowseSort.A_TO_Z, true, false))
        assertTrue(showLetterRail(uniffi.musicindex_ffi.ArtistBrowseSort.A_TO_Z, false, true))
        assertFalse(showLetterRail(uniffi.musicindex_ffi.ArtistBrowseSort.A_TO_Z, false, false))
        assertFalse(showLetterRail(uniffi.musicindex_ffi.ArtistBrowseSort.NEWEST, true, false))
        assertFalse(showLetterRail(uniffi.musicindex_ffi.ArtistBrowseSort.NEWEST, false, true))
    }

    @Test fun lettersAndStepsStopAtBothEnds() {
        assertEquals(27, RailLetters.all.size)
        assertEquals("A", RailLetters.letterFor(1f))
        assertEquals("Y", RailLetters.letterFor(25f))
        assertEquals("Z", RailLetters.letterFor(27f))
        assertEquals("#", RailLetters.letterFor(-1f))
    }

    @Test fun everyLetterHasAPositionEvenWhenTheRailShowsFewerLetters() {
        RailLetters.all.forEachIndexed { index, letter ->
            assertEquals(letter, RailLetters.letterAt(index * 10f + 5f, 270f))
        }
        assertEquals("#", RailLetters.letterAt(-10f, 270f))
        assertEquals("Z", RailLetters.letterAt(500f, 270f))
        assertEquals("#", RailLetters.letterAt(0f, 0f))
        assertEquals(RailLetters.all, RailLetters.shownLetters(270f, 10f))
        val short = RailLetters.shownLetters(50f, 10f)
        assertEquals(listOf("#", "G", "M", "T", "Z"), short)
        assertEquals(listOf("#", "Z"), RailLetters.shownLetters(0f, 10f))
        assertEquals(short.size, short.toSet().size)
    }

    @Test fun anEmptyLetterKeepsItsSelectionUntilThePersonScrolls() {
        assertEquals("J", railLetter("J", "heading:k", "heading:k", "K"))
        assertEquals("L", railLetter("J", "heading:k", "row:l", "L"))
        assertEquals("A", railLetter(null, null, "row:a", "A"))
        assertEquals("#", railLetter(null, null, null, null))
    }
}
