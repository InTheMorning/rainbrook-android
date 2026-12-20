package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WordWrapTextTest {
    // Each character has a width of 1, so the width of a line is its length.
    private fun lines(text: String, width: Int, maxLines: Int = Int.MAX_VALUE) =
        wordLines(text, width, maxLines) { it.length }

    @Test
    fun aLineBreaksOnlyAtASpace() {
        assertEquals(listOf("Roadmaster,", "Roll On"), lines("Roadmaster, Roll On", 10))
        assertEquals(listOf("Reverend", "Doctor", "Phifer ·", "3:29"), lines("Reverend Doctor Phifer · 3:29", 8))
    }

    @Test
    fun aWordWiderThanTheLineStaysOnOneLine() {
        // The row draws this line with an ellipsis, and it does not cut the word.
        assertEquals(listOf("Roadmaster,", "Roll"), lines("Roadmaster, Roll", 6))
    }

    @Test
    fun theLastPermittedLineHoldsTheRemainingWords() {
        assertEquals(listOf("Funk In", "Your Trunk Again"), lines("Funk In Your Trunk Again", 8, maxLines = 2))
        assertEquals(listOf("Song"), lines("  Song ", 8))
        assertEquals(emptyList<String>(), lines("", 8))
    }
}
