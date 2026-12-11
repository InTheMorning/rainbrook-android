package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test

class RailLettersTest {
    @Test fun anEmptyLetterKeepsItsSelectionUntilThePersonScrolls() {
        assertEquals("J", railLetter("J", "heading:k", "heading:k", "K"))
        assertEquals("L", railLetter("J", "heading:k", "row:l", "L"))
        assertEquals("A", railLetter(null, null, "row:a", "A"))
        assertEquals("#", railLetter(null, null, null, null))
    }
}
