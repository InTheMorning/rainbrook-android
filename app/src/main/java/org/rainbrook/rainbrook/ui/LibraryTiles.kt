package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.page.PageDates
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.RowDotColor

// ADR 0013 R-NAV-13 item 4: the Tiles view shows two columns of equal width with 16 dp between them.
internal val TILE_SPACING = 16.dp

/**
 * One line of the tile grid. Each tile gets the width of its column. When the line has one tile, the second column
 * stays empty.
 */
@Composable
internal fun LibraryTileRow(tiles: List<@Composable () -> Unit>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = TILE_SPACING / 2),
        horizontalArrangement = Arrangement.spacedBy(TILE_SPACING), verticalAlignment = Alignment.Top) {
        tiles.forEach { tile -> Box(Modifier.weight(1f)) { tile() } }
        repeat(2 - tiles.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * One tile of the Library: the cover, the title, the private mark, the second line, the dot with the type word and
 * the state icon, the date and the duration. The text is the text of the row of the same item.
 *
 * The cover is a square with the width of the column. A wide or a tall image fills the square and the loader crops
 * the remainder, so the image cannot make the tile wider than its column.
 */
@Composable
internal fun LibraryTile(
    title: String,
    subtitle: String?,
    cover: Cover?,
    entity: RowDotColor?,
    hollow: Boolean?,
    typeWord: String?,
    onClick: () -> Unit,
    linkState: LinkState? = null,
    privateMark: String? = null,
    releaseDate: Long? = null,
    durationSecs: Long? = null,
    item: LibraryItem? = null,
    artwork: EntityCoverArt? = null,
    stateIcon: @Composable () -> Unit = {},
) {
    val color = entity?.let { EntityColors.color(it, isSystemInDarkTheme()) }
    val marker = linkMarkerPresentation(linkState, hollow, typeWord != null)
    val shownTypeWord = typeWord ?: marker.word
    val lines = if (wrapsRowText()) Int.MAX_VALUE else 2
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    val selecting = LocalSelecting.current
    Column(Modifier.fillMaxWidth().testTag("library-tile").then(if (selecting) Modifier else Modifier.clickable(onClick = onClick)),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val coverArt = artwork ?: cover?.let { EntityCoverArt.Image(it) } ?: EntityCoverArt.Placeholder
            EntityArtworkView(coverArt, maxWidth, MaterialTheme.shapes.medium,
                color ?: EntityColors.color(RowDotColor.ARTIST, isSystemInDarkTheme()), Modifier.testTag("library-tile-cover")) {
                Box(Modifier.fillMaxSize().testTag("library-tile-placeholder")) {
                    if (color != null) MarkPlaceholder(color)
                    else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = lines, overflow = TextOverflow.Ellipsis)
        privateMark?.let { Text(it, style = small, color = secondary) }
        subtitle?.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = small, color = secondary, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        if (color != null || shownTypeWord != null || item != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (color != null) LinkStateMarker(marker, color)
                shownTypeWord?.let {
                    Text(it, Modifier.weight(1f, fill = false), style = small, maxLines = lines, overflow = TextOverflow.Ellipsis,
                        color = if (typeWord == null) secondary else Color.Unspecified)
                }
                if (!selecting) stateIcon()
            }
        }
        releaseDate?.let { Text(PageDates.date(it), style = small, color = secondary) }
        durationSecs?.let { RowDuration(it, small, secondary) }
        RowFailureText(item, 0.dp)
    }
}

/** The tile of a release. The state icon has the menu of the release row. */
@Composable
internal fun LibraryReleaseTile(row: uniffi.musicindex_ffi.LibraryRelease, onClick: () -> Unit) {
    val text = privateReleaseText(row)
    val item = LibraryItem.Release(row.feedGuid, row.group)
    LibraryTile(text?.title ?: row.title, text?.secondLine ?: row.artist,
        row.artworkUrl?.let { Cover(it, keyCoverSource(row.feedGuid)) }, RowDotColor.FEED, false,
        row.typeWord, onClick, privateMark = text?.mark, releaseDate = row.releaseDate,
        item = item) { EntityStateIcon(item) }
}

/** The tile of a track of the Tracks segment. The state icon and More are the controls of the track row. */
@Composable
internal fun LibraryTrackTile(row: uniffi.musicindex_ffi.LibraryTrack, onClick: () -> Unit) {
    val text = privateTrackText(row)
    val item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group)
    LibraryTile(text?.title ?: row.title, segmentArtist(row, text),
        row.artworkUrl?.let { Cover(it, keyCoverSource(row.feedGuid)) }, RowDotColor.TRACK, false,
        if (text == null) row.typeWord else null, onClick, privateMark = text?.mark, releaseDate = row.releaseDate,
        durationSecs = row.durationSeconds, item = item) {
        TrackStateIcon(item)
        LibraryItemMore(item, text?.title ?: row.title, null)
    }
}
