package org.rainbrook.rainbrook.ui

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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.dot
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.LibraryArtistRow
import uniffi.musicindex_ffi.LibraryFollowRow
import uniffi.musicindex_ffi.PersonalPlaylist
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowList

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

/** The cover fills the width of the column. The loader crops the image to a square. */
@Composable
internal fun LibraryTile(
    title: String,
    lines: List<RowLine>,
    cover: Cover?,
    entity: RowDotColor?,
    onClick: () -> Unit,
    linkState: LinkState? = null,
    privateMark: String? = null,
    item: LibraryItem? = null,
    artwork: EntityCoverArt? = null,
    trackControls: TrackRowControls? = null,
    playBlock: PlayBlock? = null,
    isExplicit: Boolean = false,
    releaseActions: List<CustomAccessibilityAction> = emptyList(),
    openReleaseMenu: (() -> Unit)? = null,
    stateIcon: (@Composable () -> Unit)? = null,
) {
    val color = entity?.let { EntityColors.color(it, isSystemInDarkTheme()) }
    val titleLines = if (trackControls == null && wrapsRowText()) Int.MAX_VALUE else 2
    val muted = if (playBlock != null) blockedTrackColor() else Color.Unspecified
    val secondary = if (playBlock != null) muted else MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    val selecting = LocalSelecting.current
    val menuControls = trackControls?.takeIf { !selecting && it.actions.menu.isNotEmpty() }
    var expanded by remember(item, menuControls != null) { mutableStateOf(false) }
    val click = trackClick(playBlock, onClick)
    val longClick = if (menuControls != null) ({ expanded = true }) else openReleaseMenu
    val actions = menuControls?.actions?.menu?.accessibilityActions(menuControls.run) ?: releaseActions
    val interaction = when {
        selecting -> Modifier
        longClick == null -> Modifier.clickable(onClick = click)
        else -> Modifier.combinedClickable(onClick = click, onLongClick = longClick)
            .semantics { customActions = actions }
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
        ExplicitTitle(title, isExplicit, color = muted, style = MaterialTheme.typography.titleSmall, maxLines = titleLines)
        if (trackControls == null) privateMark?.let { Text(it, style = small, color = secondary) }
        lines.forEach { RowTextLine(it, style = small, linkState = linkState, partColor = muted.takeIf { playBlock != null }) }
        val showPrivateLock = trackControls != null && privateMark != null
        val shownStateIcon = stateIcon.takeUnless { selecting }
        if (showPrivateLock || shownStateIcon != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showPrivateLock) {
                    Icon(painterResource(R.drawable.lock_default), privateMark, Modifier.size(16.dp), tint = secondary)
                }
                shownStateIcon?.invoke()
            }
        }
        RowFailureText(item, 0.dp)
        if (menuControls != null) {
            TrackActionMenu(expanded, { expanded = false }, menuControls.actions, menuControls.privateItem, menuControls.run)
        }
    }
}

/** The tile of a release. A long press opens the menu. */
@Composable
internal fun LibraryReleaseTile(row: uniffi.musicindex_ffi.LibraryRelease, onClick: () -> Unit) {
    val language = stringResource(R.string.language_tag)
    val text = privateReleaseText(row, language)
    val item = LibraryItem.Release(row.feedGuid, row.group)
    val control = rememberRowState(item)
    val actions = if (LocalSelecting.current) emptyList() else releaseStateActions(item, control)
    // The slot of a tile is a line of its own. It thus takes no space for the state that has no icon in a Library list.
    val libraryList = LocalLibraryList.current
    val state = control.state?.takeUnless { libraryList && it == LibraryItemState.InLibrary }
    // The tile is the anchor of the menu, as for a track tile. The menu then opens at the tile of the long press.
    Box {
        LibraryTile(text?.title ?: row.title, row.lines(RowList.LibraryReleases, language),
            row.artworkUrl?.let { Cover(it, keyCoverSource(row.feedGuid)) }, RowDotColor.FEED, onClick, privateMark = text?.mark,
            item = item, isExplicit = row.isExplicit,
            releaseActions = actions.filter { it.enabled }.map { it.accessibilityAction() },
            openReleaseMenu = { control.menu = true },
            stateIcon = state?.let { { LibraryStateIcon(it, control.click) } })
        ReleaseStateMenu(control, actions)
    }
}

/** The tile of an artist, with the same marks as the artist row. */
@Composable
internal fun LibraryArtistTile(row: LibraryArtistRow, artwork: EntityCoverArt, onClick: () -> Unit) {
    LibraryTile(row.title, row.lines, null, row.linkState?.let { RowDotColor.ARTIST }, onClick,
        linkState = row.linkState, artwork = artwork, isExplicit = row.isExplicit)
}

/** The tile of a personal playlist, with the same marks as the playlist row. */
@Composable
internal fun LibraryPersonalPlaylistTile(playlist: PersonalPlaylist, onClick: () -> Unit) {
    val artwork = remember(playlist) { EntityArtworkInput.personalPlaylist(playlist).resolve() }
    LibraryTile(playlist.name, playlist.lines(stringResource(R.string.language_tag)), null, RowDotColor.PLAYLIST,
        onClick, artwork = artwork)
}

/** The tile of a curator or a public playlist, with the data of its row. */
@Composable
internal fun LibraryFollowTile(row: LibraryFollowRow, onClick: () -> Unit) {
    val dot = row.curator?.dot()
    LibraryTile(row.title, row.lines, row.artworkUrl?.let { Cover(it, CoverSource.Index) }, dot?.first,
        onClick, isExplicit = row.isExplicit)
}

@Composable
internal fun LibraryTrackTile(row: LibraryTrack, onClick: () -> Unit) {
    val language = stringResource(R.string.language_tag)
    val text = privateTrackText(row, language)
    val item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group)
    val playlists = LocalPlaylistContent.current
    val block = trackPlayBlock(row.isExplicit)
    val controls = trackRowControls(item, row.audioUrl.isNotBlank() || row.candidates.isNotEmpty(), title = row.title, playBlock = block,
        playlist = { playlists?.selectPlaylist(listOf(row)) })
    LibraryTile(text?.title ?: row.title, row.lines(RowList.LibraryTracks, language),
        row.artworkUrl?.let { Cover(it, keyCoverSource(row.feedGuid)) }, RowDotColor.TRACK, onClick,
        privateMark = text?.mark, item = item,
        trackControls = controls, playBlock = block, isExplicit = row.isExplicit)
}
