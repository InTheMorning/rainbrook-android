package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.cover.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.SearchListRow

@Composable
fun SearchRow(row: SearchListRow, onClick: () -> Unit) {
    EntityRow(row.title, row.subtitle, row.subtitleIsFallback, row.imageUrl, row.dot to row.hollow,
        row.typeWord, row.durationSecs, onClick = onClick)
}

@Composable
fun EntityRow(
    title: String,
    subtitle: String?,
    subtitleIsFallback: Boolean,
    imageUrl: String?,
    dot: Pair<RowDotColor, Boolean>?,
    typeWord: String?,
    durationSecs: Long?,
    entity: RowDotColor? = dot?.first,
    onClick: () -> Unit,
) {
    val color = entity?.let { EntityColors.color(it, isSystemInDarkTheme()) }
    val resources = LocalResources.current
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            TrackArtwork(imageUrl?.let { Cover(it, CoverSource.Index) }, CoverUse.Page, size = 48.dp, shape = MaterialTheme.shapes.small) {
                if (color != null) MarkPlaceholder(color)
                else Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceVariant))
            }
        },
        supportingContent = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (dot != null && color != null) Canvas(Modifier.size(EntityColors.dotSize.dp)) {
                    if (dot.second) {
                        val width = EntityColors.ringWidth.dp.toPx()
                        drawCircle(color, radius = (size.minDimension - width) / 2, style = Stroke(width))
                    } else drawCircle(color)
                }
                typeWord?.let { Text(it, maxLines = 1) }
                subtitle?.let {
                    Text((if (typeWord != null) "· " else "") + it,
                        color = if (subtitleIsFallback) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        trailingContent = durationSecs?.let { seconds -> {
            Text(PlayTimeText.text(seconds.toDouble()), style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.semantics { contentDescription = PlayTimeText.spoken(seconds.toDouble(), resources) })
        } },
    ) { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun LibraryReleaseRow(row: uniffi.musicindex_ffi.LibraryRelease, onClick: () -> Unit) {
    EntityRow(row.title, row.artist, false, row.artworkUrl, RowDotColor.FEED to false,
        row.typeWord, null, onClick = onClick)
}

@Composable
fun LibraryTrackRow(row: uniffi.musicindex_ffi.LibraryTrack, onClick: () -> Unit) {
    EntityRow(row.title, listOf(row.artist, row.releaseTitle).joinToString(" · "), false, row.artworkUrl,
        RowDotColor.TRACK to false, row.typeWord, row.durationSeconds, onClick = onClick)
}

@Composable
fun LibrarySearchRow(row: uniffi.musicindex_ffi.LibrarySearchRow, onPage: (org.rainbrook.rainbrook.navigation.Page) -> Unit) {
    when (row) {
        is uniffi.musicindex_ffi.LibrarySearchRow.Release -> LibraryReleaseRow(row.release) {
            onPage(org.rainbrook.rainbrook.navigation.Page.Release(row.release.feedGuid, row.release.title))
        }
        is uniffi.musicindex_ffi.LibrarySearchRow.Track -> LibraryTrackRow(row.track) {
            onPage(org.rainbrook.rainbrook.navigation.Page.Release(row.track.feedGuid, row.track.releaseTitle))
        }
    }
}
