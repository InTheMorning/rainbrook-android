package org.rainbrook.rainbrook.page

import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PageHeaderTextTest {
    // 2025-12-05 12:00 UTC.
    private val time = 1_764_936_000L
    private val utc = TimeZone.getTimeZone("UTC")

    /** musicindex ADR 0142 "How This Decision Is Checked" item 7 (R-PAGEHEADER-5 item 4). */
    @Test fun formatsTheDateInTheLanguageOfTheReader() {
        assertEquals("Dec 5, 2025", PageDates.date(time, Locale.US, utc))
        assertEquals("5 Dec 2025", PageDates.date(time, Locale.UK, utc))
    }

    @Test fun formatsTheDateInTheTimeZoneOfTheReader() {
        // 2026-01-01 02:00 UTC is still 2025 in New York.
        val newYear = 1_767_232_800L
        assertEquals("2026", PageDates.part(newYear, PageDatePart.YEAR, Locale.US, utc))
        assertEquals("2025", PageDates.part(newYear, PageDatePart.YEAR, Locale.US, TimeZone.getTimeZone("America/New_York")))
    }

    @Test fun joinsTheMetadataLineWithTheDateOfTheApp() {
        assertEquals("Album · 2025", PageDates.metadataText(releaseMetadataLine("Album", time)!!, Locale.US, utc))
        assertEquals("Playlist · updated Dec 2025", PageDates.metadataText(playlistMetadataLine(time), Locale.US, utc))
        assertEquals("Playlist", PageDates.metadataText(playlistMetadataLine(null), Locale.US, utc))
    }

    /** musicindex ADR 0142 "How This Decision Is Checked" item 6 (R-PAGEHEADER-1 item 2). */
    @Test fun theBarHasNoTitleBeforeTheHeaderTitleGoesUnderTheBar() {
        assertNull(pageBarTitle("Release", 0, 0, 400))
        assertNull(pageBarTitle("Release", 0, 399, 400))
        assertEquals("Release", pageBarTitle("Release", 0, 400, 400))
        assertEquals("Release", pageBarTitle("Release", 3, 0, 400))
    }

    @Test fun theMenuHasOnlyTheItemsOfTheApp() {
        assertEquals(listOf(PageMenuItem.SELECT), PageMenu.shown(listOf(PageMenuItem.SELECT, PageMenuItem.REVERSE_ORDER, PageMenuItem.SHARE)))
        assertEquals(listOf(PageMenuItem.PLAY_NEXT, PageMenuItem.ADD_TO_QUEUE, PageMenuItem.DOWNLOAD, PageMenuItem.ADD_TO_PLAYLIST,
            PageMenuItem.AUTO_BOOST, PageMenuItem.SUPPORT_LINKS, PageMenuItem.SELECT), PageMenu.shown(pageActions(PageKind.RELEASE, true, true).menu))
    }
}
