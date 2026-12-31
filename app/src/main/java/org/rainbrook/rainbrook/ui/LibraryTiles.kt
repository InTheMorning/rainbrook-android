package org.rainbrook.rainbrook.ui

import uniffi.musicindex_ffi.storedTypeWordText
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.dot
import org.rainbrook.rainbrook.page.PageDates
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.LibraryArtistRow
import uniffi.musicindex_ffi.LibraryFollowRow
import uniffi.musicindex_ffi.PersonalPlaylist
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.itemTypeWord
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.playTimeSpoken
import uniffi.musicindex_ffi.playTimeText

// ADR 0013 R-NAV-13 item 4: the Tiles view shows two columns of equal width with 16 dp between them.
internal val TILE_SPACING = 16.dp
internal val TILE_HORIZONTAL_PADDING = 16.dp

/**
 * One line of the tile grid. Each tile gets the width of its column. When the line has one tile, the second column
 * stays empty.
 */
@Composable
internal fun LibraryTileRow(tiles: List<@Composable () -> Unit>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = TILE_HORIZONTAL_PADDING, vertical = TILE_SPACING / 2),
        horizontalArrangement = Arrangement.spacedBy(TILE_SPACING), verticalAlignment = Alignment.Top) {
        tiles.forEach { tile -> Box(Modifier.weight(1f)) { tile() } }
        repeat(2 - tiles.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * The cover fills the width of the column. The loader crops the image to a square. The dot follows [showsTypeDot].
 * Without the dot, [entity] gives only the color of the placeholder.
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
    dates: String? = null,
    durationSecs: Long? = null,
    item: LibraryItem? = null,
    artwork: EntityCoverArt? = null,
    trackControls: TrackRowControls? = null,
    playBlock: PlayBlock? = null,
    isExplicit: Boolean = false,
    lockedType: Boolean = false,
    typeFromHeading: Boolean = false,
    stateInSubtitle: Boolean = false,
    stateIcon: @Composable () -> Unit = {},
) {
    val color = entity?.let { EntityColors.color(it, isSystemInDarkTheme()) }
    val marker = linkMarkerPresentation(linkState, hollow, stateInSubtitle || !typeWord.isNullOrEmpty(), stringResource(R.string.language_tag))
    // A stored release with no known kind has an empty type word.
    val shownTypeWord = typeWord?.takeIf { it.isNotEmpty() } ?: marker.word
    val showsDot = color != null && showsTypeDot(shownTypeWord, typeFromHeading) || color != null && stateInSubtitle
    val lines = if (trackControls == null && wrapsRowText()) Int.MAX_VALUE else 2
    val muted = if (playBlock != null) blockedTrackColor() else Color.Unspecified
    val secondary = if (playBlock != null) muted else MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    val selecting = LocalSelecting.current
    val menuControls = trackControls?.takeIf { !selecting && it.actions.menu.isNotEmpty() }
    var expanded by remember(item, menuControls != null) { mutableStateOf(false) }
    val click = trackClick(playBlock, onClick)
    val interaction = when {
        selecting -> Modifier
        menuControls == null -> Modifier.clickable(onClick = click)
        else -> Modifier.combinedClickable(onClick = click, onLongClick = { expanded = true })
            .semantics { customActions = menuControls.actions.menu.accessibilityActions(menuControls.run) }
    }
    Column(Modifier.fillMaxWidth().testTag("library-tile").then(interaction).blockedTrackSemantics(playBlock),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val coverArt = artwork ?: cover?.let { EntityCoverArt.Image(it) } ?: EntityCoverArt.Placeholder
            EntityArtworkView(coverArt, maxWidth,
                color ?: EntityColors.color(RowDotColor.ARTIST, isSystemInDarkTheme()), Modifier.testTag("library-tile-cover")) {
                Box(Modifier.fillMaxSize().testTag("library-tile-placeholder")) {
                    if (color != null) MarkPlaceholder(color)
                    else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }
        ExplicitTitle(title, isExplicit, color = muted, style = MaterialTheme.typography.titleSmall, maxLines = lines)
        if (trackControls == null) privateMark?.let { Text(it, style = small, color = secondary) }
        subtitle?.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = small, color = secondary, maxLines = if (trackControls == null) lines else 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (showsDot || shownTypeWord != null || item != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (color != null && showsDot) LinkStateMarker(marker, color)
                if (trackControls != null && privateMark != null) {
                    Icon(painterResource(R.drawable.lock_default), privateMark, Modifier.size(16.dp), tint = secondary)
                }
                // The type word tells that the playlist is on this phone, so the lock has no description.
                if (lockedType) Icon(painterResource(R.drawable.lock_default), null, Modifier.size(16.dp), tint = secondary)
                shownTypeWord?.let { word ->
                    val typeModifier = Modifier.weight(1f, fill = false)
                    if (durationSecs == null) {
                        Text(word, typeModifier, style = small, maxLines = if (trackControls == null) lines else 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (typeWord == null) secondary else muted)
                    } else {
                        val seconds = durationSecs.toDouble()
                        val spoken = playTimeSpoken(seconds, stringResource(R.string.language_tag))
                        Text("$word · ${playTimeText(seconds)}",
                            typeModifier.semantics { contentDescription = "$word, $spoken" },
                            style = small, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!selecting) stateIcon()
            }
        }
        dates?.let { Text(it, style = small, color = secondary) }
        RowFailureText(item, 0.dp)
        if (menuControls != null) {
            TrackActionMenu(expanded, { expanded = false }, menuControls.actions, menuControls.privateItem, menuControls.run)
        }
    }
}

/** The tile of a release. The state icon has the menu of the release row. */
@Composable
internal fun LibraryReleaseTile(row: uniffi.musicindex_ffi.LibraryRelease, onClick: () -> Unit) {
    val text = privateReleaseText(row, stringResource(R.string.language_tag))
    val item = LibraryItem.Release(row.feedGuid, row.group)
    LibraryTile(text?.title ?: row.title, text?.secondLine ?: row.artist,
        row.artworkUrl?.let { Cover(it, keyCoverSource(row.feedGuid)) }, RowDotColor.FEED, false,
        storedTypeWordText(row.typeWord, stringResource(R.string.language_tag)), onClick, privateMark = text?.mark,
        dates = row.releaseDate?.let { PageDates.date(it, labelLocale()) },
        item = item, isExplicit = row.isExplicit) { EntityStateIcon(item) }
}

/** The tile of an artist, with the same marks as the artist row. */
@Composable
internal fun LibraryArtistTile(row: LibraryArtistRow, artwork: EntityCoverArt, onClick: () -> Unit) {
    LibraryTile(row.title, null, null, row.linkState?.let { RowDotColor.ARTIST }, row.hollow, row.typeWord, onClick,
        linkState = row.linkState, artwork = artwork, isExplicit = row.isExplicit, typeFromHeading = true)
}

/** The tile of a personal playlist, with the same marks as the playlist row. */
@Composable
internal fun LibraryPersonalPlaylistTile(playlist: PersonalPlaylist, onClick: () -> Unit) {
    val artwork = remember(playlist) { EntityArtworkInput.personalPlaylist(playlist).resolve() }
    val count = playlist.entries.size
    LibraryTile(playlist.name, pluralStringResource(R.plurals.playlist_count, count, count), null, RowDotColor.PLAYLIST,
        false, stringResource(R.string.your_playlist_phone), onClick, artwork = artwork, lockedType = true)
}

/** The tile of a curator or a public playlist, with the data of its row. */
@Composable
internal fun LibraryFollowTile(row: LibraryFollowRow, onClick: () -> Unit) {
    val dot = row.curator?.dot()
    LibraryTile(row.title, row.note, row.artworkUrl?.let { Cover(it, CoverSource.Index) }, dot?.first, dot?.second,
        row.curator?.label, onClick, isExplicit = row.isExplicit)
}

@Composable
internal fun LibraryTrackTile(row: LibraryTrack, onClick: () -> Unit) {
    val text = privateTrackText(row, stringResource(R.string.language_tag))
    val item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group)
    val playlists = LocalPlaylistContent.current
    val block = trackPlayBlock(row.isExplicit)
    val controls = trackRowControls(item, row.audioUrl.isNotBlank() || row.candidates.isNotEmpty(), title = row.title, playBlock = block,
        playlist = { playlists?.selectPlaylist(listOf(row)) })
    val subtitle = listOfNotNull(storedTrackCredit(row, stringResource(R.string.language_tag)), row.releaseTitle)
        .filter { it.isNotBlank() }.joinToString(" · ")
    LibraryTile(text?.title ?: row.title, subtitle,
        row.artworkUrl?.let { Cover(it, keyCoverSource(row.feedGuid)) }, RowDotColor.TRACK, false,
        itemTypeWord(row.medium, stringResource(R.string.language_tag)), onClick, privateMark = text?.mark,
        durationSecs = row.durationSeconds, item = item,
        trackControls = controls, playBlock = block, isExplicit = row.isExplicit)
}
