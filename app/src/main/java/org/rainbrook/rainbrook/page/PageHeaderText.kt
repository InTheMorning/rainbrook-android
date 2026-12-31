package org.rainbrook.rainbrook.page

import android.text.format.DateFormat
import java.text.DateFormat as JavaDateFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.PageDatePart
import uniffi.musicindex_ffi.PageKind
import uniffi.musicindex_ffi.PageMenuItem
import uniffi.musicindex_ffi.PageMetadataLine
import uniffi.musicindex_ffi.ShuffleKey
import uniffi.musicindex_ffi.SpanDay
import uniffi.musicindex_ffi.StartTime
import uniffi.musicindex_ffi.pageMetadataText
import uniffi.musicindex_ffi.pageTrackOrder
import uniffi.musicindex_ffi.shuffleOrder
import uniffi.musicindex_ffi.singlesSpanText

/**
 * The date texts of a page header (musicindex ADR 0166 R-PAGEHEADER-5 item 4). The crate gives each date as Unix
 * seconds. The app formats it in the language and the time zone of the reader, with the short forms of musicindex
 * ADR 0085 R-DATE-1 item 1.
 */
object PageDates {
    /** The full date under the list, for example "Dec 5, 2025" in en_US and "5 Dec 2025" in en_GB. */
    fun date(unixSecs: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()) =
        format(unixSecs, "yMMMd", locale, zone)

    /** The year or the short month and year of a metadata line, for example "2025" or "Dec 2025". */
    fun part(unixSecs: Long, part: PageDatePart, locale: Locale,
        zone: TimeZone = TimeZone.getDefault()) =
        format(unixSecs, if (part == PageDatePart.YEAR) "y" else "yMMM", locale, zone)

    /** The metadata line with the date of the reader, for example "Playlist · updated Dec 2025". */
    fun metadataText(line: PageMetadataLine, locale: Locale, language: String,
        zone: TimeZone = TimeZone.getDefault()): String? =
        pageMetadataText(line, line.date?.let { part(it.unixSecs, it.part, locale, zone) }, language).ifEmpty { null }

    /** The date range of a group of singles, for example "Oct 8 to Oct 20" (musicindex ADR 0169 R-SINGLES-4 item 6). */
    fun span(oldestSecs: Long, newestSecs: Long, locale: Locale, language: String,
        zone: TimeZone = TimeZone.getDefault()): String =
        singlesSpanText(spanDay(oldestSecs, locale, zone), spanDay(newestSecs, locale, zone), language)

    private fun spanDay(unixSecs: Long, locale: Locale, zone: TimeZone): SpanDay {
        val day = Instant.ofEpochSecond(unixSecs).atZone(zone.toZoneId())
        return SpanDay(day.year, day.monthValue.toUInt(), day.dayOfMonth.toUInt(),
            format(unixSecs, "MMMd", locale, zone), date(unixSecs, locale, zone))
    }

    /**
     * The date and the time of a live item that starts soon, or of a boost. The time has only no-break spaces, so a
     * line never breaks in "21 h 00".
     */
    fun dateTime(unixSecs: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()): String {
        val date = Date(unixSecs * 1000)
        val time = clock(date, locale, zone)
        return JavaDateFormat.getDateTimeInstance(JavaDateFormat.MEDIUM, JavaDateFormat.SHORT, locale)
            .apply { timeZone = zone }.format(date).replace(time, time.replace(anySpace, "\u00A0"))
    }

    fun startTime(start: Long, now: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()) =
        StartTime(start, now, zone.getOffset(start * 1000) / 1000, zone.getOffset(now * 1000) / 1000,
            clock(Date(start * 1000), locale, zone).replace(anySpace, "\u00A0"),
            format(start, "EEEdMMM", locale, zone))

    private fun clock(date: Date, locale: Locale, zone: TimeZone): String =
        JavaDateFormat.getTimeInstance(JavaDateFormat.SHORT, locale).apply { timeZone = zone }.format(date)

    private val anySpace = Regex("\\p{Zs}")

    private fun format(unixSecs: Long, skeleton: String, locale: Locale, zone: TimeZone): String {
        val format = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        format.timeZone = zone
        return format.format(Date(unixSecs * 1000))
    }
}

/**
 * The title of the top bar (musicindex ADR 0166 R-PAGEHEADER-1 item 2): no title while the header title is in view.
 * [titleBottom] is the bottom of the header title in the first list item, in pixels.
 */
fun pageBarTitle(title: String?, firstItem: Int, firstItemOffset: Int, titleBottom: Int): String? =
    title.takeIf { firstItem > 0 || firstItemOffset >= titleBottom }

/** The items of ⋯ that this app has (musicindex ADR 0166 R-PAGEHEADER-1 item 3). The app has no Share. */
object PageMenu {
    val supported = setOf(PageMenuItem.PLAY_NEXT, PageMenuItem.ADD_TO_QUEUE, PageMenuItem.ADD_TO_PLAYLIST,
        PageMenuItem.SUPPORT_LINKS, PageMenuItem.DOWNLOAD, PageMenuItem.AUTO_BOOST, PageMenuItem.SELECT,
        PageMenuItem.REVERSE_ORDER, PageMenuItem.REMOVE_DOWNLOADS, PageMenuItem.FOLLOW, PageMenuItem.REPORT,
        PageMenuItem.ADD_TO_LIBRARY, PageMenuItem.STOP_DOWNLOADS, PageMenuItem.REMOVE_FROM_LIBRARY)

    fun shown(menu: List<PageMenuItem>, kind: PageKind? = null): List<PageMenuItem> = menu.filter {
        it in supported && (kind != PageKind.PERSONAL_PLAYLIST || it != PageMenuItem.REVERSE_ORDER)
    }
}

/**
 * The indexes of all rows in the shown order of the crate. A reverse changes all rows, not only the loaded rows
 * (musicindex ADR 0054 R-LIST-13 item 7).
 */
fun rowOrder(kind: PageKind, count: Int, reversed: Boolean): List<Int> =
    pageTrackOrder(kind, count.toUInt(), reversed).map { it.toInt() }

/** Shuffle plays the page one time in the sequence of the crate (musicindex ADR 0166 "Open Points" item 1). */
fun List<FeedPageItem>.inShuffleOrder(seed: Long): List<FeedPageItem> =
    shuffleOrder(map { ShuffleKey(artist = it.artist, release = it.feedGuid) }, seed.toULong()).map { this[it.toInt()] }
