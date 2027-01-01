package org.rainbrook.rainbrook.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.util.Locale
import java.util.TimeZone
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.page.PageDates
import uniffi.musicindex_ffi.PageDatePart
import uniffi.musicindex_ffi.RowDatePart
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowPart
import uniffi.musicindex_ffi.playTimeText
import uniffi.musicindex_ffi.startTimeText

/** The separator between two parts of a row line (musicindex ADR 0180 R-ROWTEXT-1). */
internal const val ROW_PART_SEPARATOR = " · "

/** The crate gives a date, a play time and a start time as a number. The app writes it in the language of the labels. */
internal fun RowPart.text(locale: Locale, language: String, now: Long, zone: TimeZone = TimeZone.getDefault()): String =
    when (this) {
        is RowPart.Type -> word
        is RowPart.Date -> when (part) {
            RowDatePart.YEAR -> PageDates.part(unixSecs, PageDatePart.YEAR, locale, zone)
            RowDatePart.DAY -> PageDates.date(unixSecs, locale, zone)
        }
        is RowPart.State -> word
        is RowPart.Credit -> text
        is RowPart.FeedName -> text
        is RowPart.ItemTitle -> text
        is RowPart.Count -> text
        is RowPart.Duration -> playTimeText(secs.toDouble())
        is RowPart.TimeLeft -> text
        is RowPart.Played -> word
        is RowPart.DateRange -> PageDates.span(oldest, newest, locale, language, zone)
        is RowPart.LiveNow -> word
        is RowPart.StartTime -> startTimeText(PageDates.startTime(unixSecs, now, locale, zone), language)
    }

internal fun RowLine.text(locale: Locale, language: String, now: Long, zone: TimeZone = TimeZone.getDefault()): String =
    parts.joinToString(ROW_PART_SEPARATOR) { it.text(locale, language, now, zone) }

@Composable
internal fun rowLineText(line: RowLine): String =
    line.text(labelLocale(), stringResource(R.string.language_tag), System.currentTimeMillis() / 1000)
