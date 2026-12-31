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

    /** musicindex ADR 0166 "How This Decision Is Checked" item 7 (R-PAGEHEADER-5 item 4). */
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

    // A narrow row showed "21 h" and "00" on two lines.
    @Test fun theTimeOfALiveItemHasOnlyNoBreakSpaces() {
        val evening = 1_764_968_400L // 2025-12-05 21:00 UTC.
        val french = PageDates.dateTime(evening, Locale.CANADA_FRENCH, utc)
        assertTrue(french, french.endsWith("21\u00A0h\u00A000"))
        assertTrue(french, french.contains("2025"))
        val english = PageDates.dateTime(evening, Locale.US, utc)
        assertTrue(english, english.endsWith("9:00\u00A0PM"))
        assertTrue(english, english.startsWith("Dec 5, 2025"))
    }

    @Test fun joinsTheMetadataLineWithTheDateOfTheApp() {
        assertEquals("Album · 2025", PageDates.metadataText(releaseMetadataLine("Album", time)!!, Locale.US, "en", utc))
        assertEquals("Playlist · updated Dec 2025", PageDates.metadataText(playlistMetadataLine(time, "en"), Locale.US, "en", utc))
        assertEquals("Playlist", PageDates.metadataText(playlistMetadataLine(null, "en"), Locale.US, "en", utc))
    }

    /** musicindex ADR 0166 "How This Decision Is Checked" item 6 (R-PAGEHEADER-1 item 2). */
    @Test fun theBarHasNoTitleBeforeTheHeaderTitleGoesUnderTheBar() {
        assertNull(pageBarTitle("Release", 0, 0, 400))
        assertNull(pageBarTitle("Release", 0, 399, 400))
        assertEquals("Release", pageBarTitle("Release", 0, 400, 400))
        assertEquals("Release", pageBarTitle("Release", 3, 0, 400))
    }

    @Test fun theMenuHasOnlyTheItemsOfTheApp() {
        assertEquals(listOf(PageMenuItem.SELECT, PageMenuItem.REVERSE_ORDER, PageMenuItem.FOLLOW),
            PageMenu.shown(listOf(PageMenuItem.SELECT, PageMenuItem.REVERSE_ORDER, PageMenuItem.SHARE, PageMenuItem.FOLLOW)))
        assertEquals(listOf(PageMenuItem.PLAY_NEXT, PageMenuItem.ADD_TO_QUEUE, PageMenuItem.DOWNLOAD,
            PageMenuItem.REMOVE_DOWNLOADS, PageMenuItem.ADD_TO_PLAYLIST, PageMenuItem.FOLLOW,
            PageMenuItem.AUTO_BOOST, PageMenuItem.SELECT, PageMenuItem.REVERSE_ORDER, PageMenuItem.REPORT),
            PageMenu.shown(pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = true, hasFunding = true, hasInformation = false, trackCount = 8u, completeTracks = true,
                downloads = null, library = null, language = "en", privateFeed = false).menu))
    }

    /**
     * Musicindex ADR 0122 R-CLIENT-6 item 3 gives the minimum of two tracks.
     * The binding gives the rows in the opposite sequence (musicindex ADR 0054 R-LIST-13 item 7).
     */
    @Test fun theMenuKeepsTheReverseOfTheCrate() {
        assertTrue(PageMenuItem.REVERSE_ORDER in PageMenu.shown(pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = true,
            hasFunding = true, hasInformation = false, trackCount = 8u, completeTracks = true, downloads = null, library = null, language = "en", privateFeed = false).menu))
        assertTrue(PageMenuItem.REVERSE_ORDER !in PageMenu.shown(pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = true,
            hasFunding = true, hasInformation = false, trackCount = 1u, completeTracks = true, downloads = null, library = null, language = "en", privateFeed = false).menu))
        assertTrue(PageMenuItem.REVERSE_ORDER !in PageMenu.shown(pageActions(kind = PageKind.PERSONAL_PLAYLIST, group = MediumGroup.MUSIC, canPlay = true,
            hasFunding = true, hasInformation = false, trackCount = 30u, completeTracks = true, downloads = null, library = null, language = "en", privateFeed = false).menu,
            kind = PageKind.PERSONAL_PLAYLIST))
        assertEquals(listOf(1, 0), rowOrder(PageKind.RELEASE, 2, true))
        assertEquals((7 downTo 0).toList(), rowOrder(PageKind.RELEASE, 8, true))
        assertEquals((0 until 8).toList(), rowOrder(PageKind.RELEASE, 8, false))
    }

    /** musicindex ADR 0169 R-SINGLES-4 item 6: the crate joins the two days of the reader. */
    @Test fun joinsTheDateRangeOfAGroupInTheZoneOfTheReader() {
        // 2024-10-08 01:00 UTC and 2024-10-20 12:00 UTC.
        assertEquals("Oct 8 to Oct 20", PageDates.span(1_728_349_200, 1_729_425_600, Locale.US, "en", utc).replace('\u00A0', ' '))
        assertEquals("Oct 7 to Oct 20", PageDates.span(1_728_349_200, 1_729_425_600, Locale.US, "en",
            java.util.TimeZone.getTimeZone("America/New_York")).replace('\u00A0', ' '))
    }
}
