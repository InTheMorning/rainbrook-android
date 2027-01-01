package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import java.util.Locale
import java.util.TimeZone
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.page.PageDates
import uniffi.musicindex_ffi.FeedLiveRow
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.LibraryShowRow
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PageDatePart
import uniffi.musicindex_ffi.PersonalPlaylist
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.RowDatePart
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.RowPart
import uniffi.musicindex_ffi.playTimeSpoken
import uniffi.musicindex_ffi.playTimeText
import uniffi.musicindex_ffi.rowLines
import uniffi.musicindex_ffi.startTimeText
import uniffi.musicindex_ffi.storedTypeWordText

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
    annotatedText(locale, language, now, zone, Color.Unspecified).text

private fun RowLine.annotatedText(locale: Locale, language: String, now: Long, zone: TimeZone, fallback: Color) =
    buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (index > 0) append(ROW_PART_SEPARATOR)
            val text = part.text(locale, language, now, zone)
            if (part is RowPart.Credit && part.fallback) withStyle(SpanStyle(fallback)) { append(text) }
            else append(text)
        }
    }

internal fun RowLine.spoken(locale: Locale, language: String, now: Long, zone: TimeZone = TimeZone.getDefault()): String =
    parts.joinToString(", ") {
        if (it is RowPart.Duration) playTimeSpoken(it.secs.toDouble(), language) else it.text(locale, language, now, zone)
    }

@Composable
internal fun List<RowLine>.spoken(): String? {
    val locale = labelLocale()
    val language = stringResource(R.string.language_tag)
    val now = System.currentTimeMillis() / 1000
    return map { it.spoken(locale, language, now) }.filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }
}

@Composable
internal fun RowTextLine(
    line: RowLine,
    style: TextStyle = LocalTextStyle.current,
    linkState: LinkState? = null,
    partColor: Color? = null,
    feedLink: (@Composable (String) -> Unit)? = null,
) {
    val part = line.parts.singleOrNull()
    when {
        part is RowPart.LiveNow -> LiveNowLabel(label = part.word)
        part is RowPart.StartTime -> UpcomingStart(part.unixSecs)
        part is RowPart.FeedName && feedLink != null -> feedLink(part.text)
        else -> {
            val colors = MaterialTheme.colorScheme
            val secondary = partColor ?: colors.onSurfaceVariant
            val fallback = partColor ?: colors.outline
            val locale = labelLocale()
            val language = stringResource(R.string.language_tag)
            val now = System.currentTimeMillis() / 1000
            val spans = line.annotatedText(locale, language, now, TimeZone.getDefault(), fallback)
            val dot = line.dot
            val maxLines = if (wrapsRowText()) Int.MAX_VALUE else 2
            if (dot == null) {
                if (spans.isNotEmpty()) WordWrapText(spans, style = style, color = secondary,
                    maxLines = maxLines, spoken = line.spoken(locale, language, now))
            } else {
                val color = EntityColors.color(dot.color, isSystemInDarkTheme())
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinkStateMarker(dot.presentation(linkState, language), color, Modifier.alignBy { it.measuredHeight / 2 })
                    if (spans.isNotEmpty()) WordWrapText(spans, Modifier.alignBy(FirstLineCenter), style = style,
                        color = secondary, maxLines = maxLines, spoken = line.spoken(locale, language, now),
                        alignFirstLine = true)
                }
            }
        }
    }
}

internal fun LibraryTrack.lines(list: RowList, language: String): List<RowLine> {
    val episode = when (list) {
        RowList.LibraryEpisodes, RowList.ShowPage -> true
        RowList.LibraryTracks, RowList.ReleasePage -> false
        else -> group == MediumGroup.PODCAST
    }
    return rowLines(list, RowItem(
        kind = if (episode) RowItemKind.EPISODE else RowItemKind.TRACK,
        credit = artist.takeIf { it.isNotBlank() && (!episode || list == RowList.PlaylistPage) },
        feedTitle = releaseTitle.takeIf { episode && it.isNotBlank() },
        date = pubDate.takeIf { episode },
        durationSecs = durationSeconds,
    ), language)
}

internal fun LibraryRelease.lines(list: RowList, language: String, matchedTrack: String? = null): List<RowLine> =
    rowLines(list, RowItem(
        kind = if (group == MediumGroup.PODCAST && list == RowList.SearchLibrary) RowItemKind.SHOW else RowItemKind.RELEASE,
        typeWord = typeWord.takeUnless { it.isBlank() }?.let { storedTypeWordText(it, language) }?.takeUnless { it.isBlank() },
        credit = artist.takeUnless { it.isBlank() || artistInputs?.releaseArtistSource == "placeholder" },
        itemTitle = matchedTrack?.takeUnless { it.isBlank() },
    ), language)

internal fun LibraryShowRow.lines(language: String): List<RowLine> =
    rowLines(RowList.LibraryShows, RowItem(RowItemKind.SHOW, credit = artist.takeUnless { it.isBlank() }), language)

internal fun PersonalPlaylist.lines(language: String): List<RowLine> =
    rowLines(RowList.PersonalPlaylists, RowItem(RowItemKind.PLAYLIST, count = entries.size.toULong()), language)

internal fun QueueItem.lines(language: String): List<RowLine> =
    rowLines(RowList.Queue, RowItem(
        kind = if (group == MediumGroup.PODCAST) RowItemKind.EPISODE else RowItemKind.TRACK,
        credit = artist?.takeUnless { it.isBlank() },
    ), language)

internal fun FeedLiveRow.lines(language: String): List<RowLine> =
    rowLines(RowList.LivePageRow, RowItem(RowItemKind.LIVE, itemTitle = title.takeUnless { it.isBlank() }), language)
