package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.RowPart
import uniffi.musicindex_ffi.rowLines

class TrackRowTextTest {
    @Test fun numberColumnHasTwoDigitsAndGrowsOnlyForThreeDigits() {
        assertEquals("00", numberColumnText(1..9))
        assertEquals("00", numberColumnText(1..12))
        assertEquals("000", numberColumnText(1..120))
        assertNull(numberColumnText(emptyList()))
    }

    @Test fun playlistLineHasTheCreditAndAnyDuration() {
        val item = RowItem(RowItemKind.TRACK, credit = "Artist", durationSecs = 185)
        fun parts(item: RowItem) = rowLines(RowList.PlaylistPage, item, "en").single().parts
        assertEquals(listOf(RowPart.Credit("Artist", false), RowPart.Duration(185)), parts(item))
        assertEquals(listOf(RowPart.Credit("Unknown artist", true), RowPart.Duration(185)), parts(item.copy(credit = null)))
        assertEquals(listOf(RowPart.Credit("Artist", false)), parts(item.copy(durationSecs = null)))
    }

    @Test fun releaseLineHasOnlyTheDuration() {
        val item = RowItem(RowItemKind.TRACK, credit = "Artist", durationSecs = 185)
        assertEquals(listOf(RowPart.Duration(185)), rowLines(RowList.ReleasePage, item, "en").single().parts)
        assertEquals(emptyList<RowPart>(), rowLines(RowList.ReleasePage, item.copy(durationSecs = null), "en").flatMap { it.parts })
    }
}
