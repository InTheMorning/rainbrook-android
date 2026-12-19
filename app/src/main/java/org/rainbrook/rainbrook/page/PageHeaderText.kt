package org.rainbrook.rainbrook.page

import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.PageDatePart
import uniffi.musicindex_ffi.PageMenuItem
import uniffi.musicindex_ffi.PageMetadataLine
import uniffi.musicindex_ffi.pageMetadataText
import uniffi.musicindex_ffi.shuffleOrder

/**
 * The date texts of a page header (musicindex ADR 0142 R-PAGEHEADER-5 item 4). The crate gives each date as Unix
 * seconds. The app formats it in the language and the time zone of the reader, with the short forms of musicindex
 * ADR 0085 R-DATE-1 item 1.
 */
object PageDates {
    /** The full date under the list, for example "Dec 5, 2025" in en_US and "5 Dec 2025" in en_GB. */
    fun date(unixSecs: Long, locale: Locale = Locale.getDefault(), zone: TimeZone = TimeZone.getDefault()) =
        format(unixSecs, "yMMMd", locale, zone)

    /** The year or the short month and year of a metadata line, for example "2025" or "Dec 2025". */
    fun part(unixSecs: Long, part: PageDatePart, locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault()) =
        format(unixSecs, if (part == PageDatePart.YEAR) "y" else "yMMM", locale, zone)

    /** The metadata line with the date of the reader, for example "Playlist · updated Dec 2025". */
    fun metadataText(line: PageMetadataLine, locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault()): String? =
        pageMetadataText(line, line.date?.let { part(it.unixSecs, it.part, locale, zone) }).ifEmpty { null }

    private fun format(unixSecs: Long, skeleton: String, locale: Locale, zone: TimeZone): String {
        val format = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        format.timeZone = zone
        return format.format(Date(unixSecs * 1000))
    }
}

/**
 * The title of the top bar (musicindex ADR 0142 R-PAGEHEADER-1 item 2): no title while the header title is in view.
 * [titleBottom] is the bottom of the header title in the first list item, in pixels.
 */
fun pageBarTitle(title: String?, firstItem: Int, firstItemOffset: Int, titleBottom: Int): String? =
    title.takeIf { firstItem > 0 || firstItemOffset >= titleBottom }

/** The items of ⋯ that this app has (musicindex ADR 0142 R-PAGEHEADER-1 item 3). The app has no Share. */
object PageMenu {
    val supported = setOf(PageMenuItem.PLAY_NEXT, PageMenuItem.ADD_TO_QUEUE, PageMenuItem.ADD_TO_PLAYLIST,
        PageMenuItem.SUPPORT_LINKS, PageMenuItem.DOWNLOAD, PageMenuItem.AUTO_BOOST, PageMenuItem.SELECT,
        PageMenuItem.REVERSE_ORDER)

    /**
     * [reversibleTracks] is the count of tracks in one fixed order. Reverse order shows from
     * [TrackOrder.REVERSE_FROM] tracks. A personal playlist gives 0, because the listener edits its order
     * (musicindex ADR 0054 R-LIST-14 applies only to a list that the user does not edit).
     */
    fun shown(menu: List<PageMenuItem>, reversibleTracks: Int = 0): List<PageMenuItem> = menu.filter {
        it in supported && (it != PageMenuItem.REVERSE_ORDER || TrackOrder.hasReverse(reversibleTracks))
    }
}

/** The reverse toggle of the tracks of a page (musicindex ADR 0054 R-LIST-14, Rainbrook ADR 0048 item 35). */
object TrackOrder {
    const val REVERSE_FROM = 8

    fun hasReverse(count: Int): Boolean = count >= REVERSE_FROM

    /** The indexes of all rows in the shown order. A reverse changes all rows, not only the loaded rows (R-LIST-13 item 7). */
    fun indexes(count: Int, reversed: Boolean): List<Int> =
        if (reversed) (count - 1 downTo 0).toList() else (0 until count).toList()
}

/** Shuffle plays the page one time in the sequence of the crate (musicindex ADR 0142 "Open Points" item 1). */
fun List<FeedPageItem>.inShuffleOrder(seed: Long): List<FeedPageItem> =
    shuffleOrder(size.toUInt(), seed.toULong()).map { this[it.toInt()] }
