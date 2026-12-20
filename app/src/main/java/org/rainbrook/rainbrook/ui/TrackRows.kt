package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.LibraryItemState

/** The feed GUID and the track GUID of the current queue item. */
val LocalPlayingTrack = compositionLocalOf<Pair<String, String>?> { null }

/**
 * The text of a track row (musicindex ADR 0141). A release row has a number and no artist. A playlist row has no
 * number, and its second line is "artist · duration" (R-TRACKROW-3).
 */
data class TrackRowText(val number: Int?, val title: String, val artist: String?, val durationSeconds: Long?) {
    val duration: String? get() = durationSeconds?.let { PlayTimeText.text(it.toDouble()) }
    val secondLine: String? get() = listOfNotNull(artist?.takeIf { it.isNotBlank() }, duration).joinToString(" · ").ifEmpty { null }

    companion object {
        fun release(number: Int, title: String, durationSeconds: Long?) = TrackRowText(number, title, null, durationSeconds)
        fun playlist(title: String, artist: String?, durationSeconds: Long?) = TrackRowText(null, title, artist, durationSeconds)
    }
}

/**
 * The text that sets the width of the number column of a list (musicindex ADR 0141 R-TRACKROW-1 items 1 and 2): two
 * digits, or more digits for a list with a larger number. A list with no number has no column.
 */
fun numberColumnText(numbers: Iterable<Int>): String? {
    val largest = numbers.maxOrNull() ?: return null
    return "0".repeat(maxOf(2, largest.toString().length))
}

@Composable
internal fun playsNow(feedGuid: String?, trackGuid: String?): Boolean {
    val playing = LocalPlayingTrack.current ?: return false
    return playing.first == feedGuid && playing.second == trackGuid
}

private val BARS_SIZE = 14.dp

@Composable
private fun NumberColumn(number: Int?, columnText: String, playing: Boolean, color: Color) {
    val style = MaterialTheme.typography.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum"))
    val measurer = rememberTextMeasurer()
    val measured = with(LocalDensity.current) { measurer.measure(columnText, style).size.width.toDp() }
    Box(Modifier.width(maxOf(measured, BARS_SIZE)), contentAlignment = Alignment.Center) {
        if (playing) Icon(painterResource(R.drawable.equalizer_default), stringResource(R.string.now_playing),
            Modifier.size(BARS_SIZE), tint = MaterialTheme.colorScheme.primary)
        else number?.let { Text(it.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
    }
}

/** The library state icon of a track row. A tap on the check opens a menu with Remove from Library. */
@Composable
internal fun TrackStateIcon(item: LibraryItem?) {
    if (item == null) return
    val control = rememberRowState(item)
    val state = control.state ?: return
    Box {
        LibraryStateIcon(state, control.click)
        DropdownMenu(control.menu, onDismissRequest = { control.menu = false }) {
            DownloadMenuItems(item) { control.menu = false }
            DropdownMenuItem(text = { Text(stringResource(R.string.library_remove)) }, onClick = {
                control.menu = false
                control.model?.remove(item)
            })
        }
    }
}

/** More with the actions of a Library item. */
@Composable
internal fun LibraryItemMore(item: LibraryItem, title: String, onPlay: (() -> Unit)?) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        androidx.compose.material3.IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, title))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            LibraryItemActions(item, onPlay) { expanded = false }
        }
    }
}

/**
 * The track row of a release page (musicindex ADR 0141 R-TRACKROW-2): the number column, the artwork of 44 dp, the
 * title on one or two lines with the duration under it, the state icon and More.
 */
@Composable
internal fun ReleaseTrackRow(
    text: TrackRowText,
    columnText: String,
    playing: Boolean,
    artwork: @Composable (Dp) -> Unit,
    item: LibraryItem?,
    titleColor: Color,
    secondaryColor: Color,
    loading: Boolean = false,
    enabled: Boolean = true,
    more: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val wraps = wrapsRowText()
    val selecting = LocalSelecting.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (selecting) Modifier else Modifier.clickable(enabled = enabled, onClick = onClick))
            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberColumn(text.number, columnText, playing, secondaryColor)
            artwork(44.dp)
            Column(Modifier.weight(1f)) {
                Text(text.title, style = MaterialTheme.typography.bodyLarge,
                    color = if (playing) MaterialTheme.colorScheme.primary else titleColor,
                    maxLines = if (wraps) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                if (loading) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp).loadingLabel(), strokeWidth = 2.dp)
                else text.durationSeconds?.let { RowDuration(it, MaterialTheme.typography.bodySmall, secondaryColor) }
            }
            if (!selecting) Row(verticalAlignment = Alignment.CenterVertically) {
                TrackStateIcon(item)
                more()
            }
        }
        RowFailureText(item, 16.dp)
    }
}

/**
 * The track row of a list of many releases (musicindex ADR 0141 R-TRACKROW-3): the artwork of 48 dp with the bars
 * icon on the row that plays now, the title, the second line "artist · duration", the state icon and More.
 */
@Composable
internal fun PlaylistTrackRow(
    text: TrackRowText,
    imageUrl: String?,
    coverSource: CoverSource,
    placeholder: Color,
    playing: Boolean,
    item: LibraryItem?,
    privateMark: String? = null,
    secondaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = Color.Unspecified,
    enabled: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
    end: @Composable RowScope.() -> Unit = {},
    more: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val wraps = wrapsRowText()
    val resources = LocalResources.current
    val selecting = LocalSelecting.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (selecting) Modifier else Modifier.clickable(enabled = enabled, onClick = onClick))
            .padding(start = 16.dp, end = if (selecting) 16.dp else 0.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                TrackArtwork(imageUrl?.let { Cover(it, coverSource) }, CoverUse.Page, size = 48.dp, shape = MaterialTheme.shapes.small) {
                    MarkPlaceholder(placeholder)
                }
                if (playing) Box(Modifier.size(48.dp).background(Color.Black.copy(alpha = .45f), MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.equalizer_default), stringResource(R.string.now_playing),
                        Modifier.size(20.dp), tint = Color.White)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(text.title, style = MaterialTheme.typography.bodyLarge,
                    color = if (playing) MaterialTheme.colorScheme.primary else titleColor,
                    maxLines = if (wraps) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                privateMark?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = secondaryColor) }
                // A long second line wraps, and the duration stays in view (R-TRACKROW-3 item 1.2).
                text.secondLine?.let { line ->
                    val spoken = listOfNotNull(text.artist?.takeIf { it.isNotBlank() },
                        text.durationSeconds?.let { PlayTimeText.spoken(it.toDouble(), resources) }).joinToString(", ")
                    Text(line, Modifier.clearAndSetSemantics { this.text = AnnotatedString(spoken) },
                        style = MaterialTheme.typography.bodyMedium, color = secondaryColor)
                }
            }
            // In the selection, the circle replaces the controls (Rainbrook ADR 0044 item 17).
            if (!selecting) Row(verticalAlignment = Alignment.CenterVertically) {
                TrackStateIcon(item)
                trailing()
                more()
                // The drag handle is at the trailing edge, in the Material form.
                end()
            }
        }
        RowFailureText(item, 80.dp)
    }
}
