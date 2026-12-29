package org.rainbrook.rainbrook.ui

import org.junit.Assert.*
import org.junit.Test

/** musicindex ADR 0141 "How This Decision Is Checked", the two mechanical checks. */
class TrackRowTextTest {
    @Test fun numberColumnHasTwoDigitsAndGrowsOnlyForThreeDigits() {
        assertEquals("00", numberColumnText(1..9))
        assertEquals("00", numberColumnText(1..12))
        assertEquals("000", numberColumnText(1..120))
        assertNull(numberColumnText(emptyList()))
    }

    @Test fun playlistRowHasArtistAndDurationAndNoNumber() {
        val row = TrackRowText.playlist("Song", "Artist", 185)
        assertEquals("Artist · 3:05", row.secondLine)
        assertNull(row.number)
        assertEquals("3:05", TrackRowText.playlist("Song", null, 185).secondLine)
        assertEquals("Artist", TrackRowText.playlist("Song", "Artist", null).secondLine)
    }

    @Test fun releaseRowHasNumberAndDurationOnly() {
        val row = TrackRowText.release(4, "Song", 185)
        assertEquals(4, row.number)
        assertEquals("3:05", row.secondLine)
    }

    @Test fun dateComesFirstAndOnlyPresentPartsHaveSeparators() {
        val date = "Dec 5, 2025"
        assertEquals("$date · Artist · 3:05", TrackRowText.playlist("Episode", "Artist", 185, date = date).secondLine)
        assertEquals("Artist · 3:05", TrackRowText.playlist("Episode", "Artist", 185, date = null).secondLine)
        assertEquals("$date · 3:05", TrackRowText.release(4, "Episode", 185, date = date).secondLine)
        assertEquals("$date · Artist", TrackRowText.playlist("Episode", "Artist", null, date = date).secondLine)
        assertEquals(date, TrackRowText.release(4, "Episode", null, date = date).secondLine)
        assertNull(TrackRowText.release(4, "Episode", null).secondLine)
    }
}
