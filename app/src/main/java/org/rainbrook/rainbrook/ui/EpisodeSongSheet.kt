package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.EpisodeSongList
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import uniffi.musicindex_ffi.EpisodeSongRow
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.playTimeSpoken
import uniffi.musicindex_ffi.playTimeText

// A song image is an address of the index.
private fun EpisodeSongRow.cover() = imageUrl?.let { Cover(it, CoverSource.Index) }

/** The button between the two times of the seek bar, which opens the song list. */
@Composable
internal fun SongsButton(text: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
        Icon(painterResource(R.drawable.music_note_default), null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, textAlign = TextAlign.Center)
    }
}

/** The songs of the episode (Rainbrook ADR 0035 §The songs of an episode items 13 and 14). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpisodeSongSheet(songs: EpisodeSongList, onSeek: (Double) -> Unit, onClose: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // The list opens at the current song, and a subsequent song does not move it.
    val list = rememberLazyListState(songs.currentIndex ?: 0)
    val earlyRows = remember(songs.rows) { songs.rows.map { row -> earlyCoverRow(row.split.toInt(), cover = row::cover) } }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, dragHandle = null,
        modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxSize()) {
            CenterAlignedTopAppBar(title = { SmallBarTitle(songs.title) }, actions = {
                TextButton(onClick = onClose) { Text(stringResource(R.string.done)) }
            })
            EarlyCovers(list, earlyRows)
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(songs.rows, key = { _, row -> row.split.toInt() }) { index, row ->
                    EpisodeSongItem(row, index == songs.currentIndex) { onSeek(row.start) }
                }
            }
        }
    }
}

/** One song. A row that is not read, or that failed, has no title and no artist. */
@Composable
internal fun EpisodeSongItem(row: EpisodeSongRow, isCurrent: Boolean, onClick: () -> Unit) {
    val wraps = wrapsRowText()
    val dark = isSystemInDarkTheme()
    val spoken = playTimeSpoken(row.start, stringResource(R.string.language_tag))
    @Composable
    fun Time() {
        Text(playTimeText(row.start), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            modifier = Modifier.semantics { contentDescription = spoken })
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = isCurrent }.padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.Center) {
            val placeholder = EntityColors.color(RowDotColor.TRACK, dark)
            TrackArtwork(row.cover(), CoverUse.Page, size = 48.dp, shape = MaterialTheme.shapes.small) {
                MarkPlaceholder(placeholder)
            }
            // The selected state tells TalkBack which song is current.
            if (isCurrent) ArtworkBars(null)
        }
        Column(Modifier.weight(1f)) {
            row.title?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                    color = if (row.isTitleUnknown) SuiteColors.value("text-muted", dark) else Color.Unspecified,
                    maxLines = if (wraps) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            }
            row.artist?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (wraps) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            }
            if (wraps) Time()
        }
        if (!wraps) Time()
    }
}
