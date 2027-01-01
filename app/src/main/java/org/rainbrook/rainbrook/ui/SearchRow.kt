package org.rainbrook.rainbrook.ui

import uniffi.musicindex_ffi.DownloadTap
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.libraryItemTap

import org.rainbrook.rainbrook.cover.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.RowListeningLook
import uniffi.musicindex_ffi.SearchListRowTarget
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.LibraryView
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.UpNextPlace
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.SearchListRow

// Rainbrook ADR 0044 item 51: at this text size, the text of a list row wraps.
private const val WRAPPED_ROW_SCALE = 1.8f

@Composable
internal fun wrapsRowText(): Boolean = LocalDensity.current.fontScale >= WRAPPED_ROW_SCALE

@Composable
fun SearchRow(row: SearchListRow, onClick: () -> Unit) {
    val item = row.libraryItem()
    if (row.target is SearchListRowTarget.Episode) {
        DiscoveryEpisodeRow(row.title, row.isExplicit, row.lines, row.listening,
            row.imageUrl?.let { Cover(it, CoverSource.Index) }, item as? LibraryItem.Track,
            linkState = row.linkState, onClick = onClick)
    } else EntityRow(row.title, row.lines, row.imageUrl, entity = row.dot, item = item,
        isExplicit = row.isExplicit, linkState = row.linkState, onClick = onClick)
}

@Composable
internal fun DiscoveryEpisodeRow(
    title: String,
    isExplicit: Boolean,
    lines: List<RowLine>,
    listening: RowListeningLook,
    cover: Cover?,
    item: LibraryItem.Track?,
    privateMark: String? = null,
    linkState: LinkState? = null,
    playable: Boolean = true,
    onClick: (() -> Unit)?,
) {
    val control = rememberRowState(item)
    val block = item?.let { trackPlayBlock(isExplicit) }
    val controls = item?.let { trackRowControls(it, playable, control = control, title = title, playBlock = block) }
    val reason = trackWaitReason(item)
    TrackRowSlide(controls?.actions, controls?.privateItem == true, { controls?.run?.invoke(it) }) { modifier ->
        EpisodeRow(title, isExplicit, lines, listening, cover, EntityColors.color(RowDotColor.TRACK, isSystemInDarkTheme()),
            item, modifier, playing = playsNow(item?.feedGuid, item?.trackGuid), privateMark = privateMark,
            linkState = linkState, waitReason = reason, playBlock = block,
            stateIcon = {
                control.state?.let { state ->
                    Box {
                        LibraryStateIcon(state, control.click, waitReason = reason)
                        EntityStateMenu(control, item)
                    }
                }
            },
            more = { controls?.let { LibraryTrackMenu(title, it.actions, it.privateItem, it.run) } }, onClick = onClick)
    }
}

@Composable
fun EntityRow(
    title: String,
    lines: List<RowLine>,
    imageUrl: String?,
    entity: RowDotColor? = null,
    item: LibraryItem? = null,
    coverSource: CoverSource = CoverSource.Index,
    privateMark: String? = null,
    linkState: uniffi.musicindex_ffi.LinkState? = null,
    playable: Boolean = true,
    artwork: EntityCoverArt? = null,
    titleMaxLines: Int? = null,
    isExplicit: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val control = rememberRowState(item)
    val block = (item as? LibraryItem.Track)?.let { trackPlayBlock(isExplicit) }
    val controls = (item as? LibraryItem.Track)?.let {
        trackRowControls(it, playable, control = control, title = title, playBlock = block)
    }
    val releaseMore = item is LibraryItem.Release && LocalLibraryList.current
    TrackRowSlide(controls?.actions, controls?.privateItem == true, { controls?.run?.invoke(it) }) { modifier ->
        Column {
            EntityRowContent(title, lines, imageUrl,
                modifier = modifier, entity = entity, state = control.state, waitReason = trackWaitReason(item),
                stateClick = control.click, stateMenu = { if (!releaseMore) EntityStateMenu(control, item) }, coverSource = coverSource,
                privateMark = privateMark, linkState = linkState,
                more = if (releaseMore) { {
                    Box {
                        IconButton(onClick = { control.menu = true }, Modifier.size(48.dp)) {
                            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, title),
                                Modifier.rotate(90f))
                        }
                        EntityStateMenu(control, item)
                    }
                } } else controls?.let { { LibraryTrackMenu(title, it.actions, it.privateItem, it.run) } },
                artwork = artwork, titleMaxLines = titleMaxLines, isExplicit = isExplicit,
                playBlock = block, onClick = onClick)
            RowFailureText(item, 80.dp)
        }
    }
}

/** The menu of the library icon of a release or an artist: the item actions and Remove from Library. */
@Composable
internal fun EntityStateMenu(control: RowStateControl, item: LibraryItem?) {
    if (item is LibraryItem.Release) {
        ReleaseStateMenu(control, releaseStateActions(item, control))
        return
    }
    DropdownMenu(control.menu, onDismissRequest = { control.menu = false }) {
        if (item != null) LibraryItemActions(item, null) { control.menu = false }
        LibraryRemoveMenuItem(item) {
            control.menu = false
            if (item != null) control.model?.remove(item)
        }
    }
}

@Composable
internal fun LibraryRemoveMenuItem(item: LibraryItem?, onClick: () -> Unit) {
    val removal = item?.libraryRemoval() ?: Removal.LIBRARY
    ActionMenuItem(stringResource(R.string.library_remove), removal.drawable(), onClick = onClick)
}

/** The state of the library icon of one row (musicindex ADR 0126 R-LIBRARY-1 and R-LIBRARY-2). */
internal class RowStateControl(val model: LibraryRowModel?, val state: LibraryItemState?, val click: (() -> Unit)?,
    menuState: MutableState<Boolean>) {
    var menu by menuState
}

@Composable
internal fun rememberRowState(item: LibraryItem?,
    tap: (LibraryItemState) -> DownloadTap = ::libraryItemTap): RowStateControl {
    val model = LocalLibraryRows.current
    model?.views?.collectAsState()?.value
    model?.downloadRevision?.collectAsState()?.value
    val state = item?.let { model?.state(it) ?: LibraryItemState.NotInLibrary }
    val menu = remember(item) { mutableStateOf(false) }
    val click = if (model == null || item == null) null else { {
        model.clearFailure()
        org.rainbrook.rainbrook.library.performLibraryItemTap(tap(requireNotNull(state)), { model.add(item) },
            { menu.value = true }, { model.stopDownload(item) }, { model.download(item) })
    } }
    return RowStateControl(model, state, click, menu)
}

internal class LibraryMenuAction(
    val label: String,
    val drawable: Int?,
    val enabled: Boolean = true,
    val run: () -> Unit,
) {
    fun accessibilityAction() = CustomAccessibilityAction(label) { run(); true }
}

@Composable
internal fun releaseStateActions(item: LibraryItem.Release, control: RowStateControl): List<LibraryMenuAction> {
    val actions = libraryItemActions(item, null)
    val model = control.model
    val libraryAction = if (control.state == LibraryItemState.NotInLibrary) {
        LibraryMenuAction(stringResource(R.string.library_add), R.drawable.add_default, model != null) { model?.add(item) }
    } else {
        LibraryMenuAction(stringResource(R.string.library_remove), item.libraryRemoval().drawable(), model != null) {
            model?.remove(item)
        }
    }
    return actions + libraryAction
}

@Composable
internal fun ReleaseStateMenu(control: RowStateControl, actions: List<LibraryMenuAction>) {
    DropdownMenu(control.menu, onDismissRequest = { control.menu = false }) {
        LibraryMenuItems(actions) { control.menu = false }
    }
}

@Composable
private fun LibraryMenuItems(actions: List<LibraryMenuAction>, close: () -> Unit) {
    actions.forEach { action ->
        ActionMenuItem(action.label, action.drawable, action.enabled) {
            close()
            action.run()
        }
    }
}

/** The play, Up Next and playlist actions of a Library item. */
@Composable
internal fun LibraryItemActions(item: LibraryItem, onPlay: (() -> Unit)?, close: () -> Unit) {
    LibraryMenuItems(libraryItemActions(item, onPlay), close)
}

@Composable
private fun libraryItemActions(item: LibraryItem, onPlay: (() -> Unit)?): List<LibraryMenuAction> {
    val model = LocalLibraryRows.current
    val playlists = LocalPlaylistContent.current
    val contents = model?.views?.collectAsState()?.value
    val tracks = when (item) {
        is LibraryItem.Release -> contents?.releases?.find { it.feedGuid == item.feedGuid }?.tracks.orEmpty()
        is LibraryItem.Track -> contents?.allTracks?.filter { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid }.orEmpty()
    }
    val canQueue = tracks.isNotEmpty()
    val downloadActions = downloadMenuActions(item)
    val play = onPlay?.let { LibraryMenuAction(stringResource(R.string.action_play), R.drawable.play_arrow_default, run = it) }
    val playNext = LibraryMenuAction(stringResource(R.string.play_next), TrackRowAction.PLAY_NEXT.glyph().drawable, canQueue) {
        model?.upNext(item, UpNextPlace.NEXT)
    }
    val addToQueue = LibraryMenuAction(stringResource(R.string.add_to_queue), TrackRowAction.ADD_TO_QUEUE.glyph().drawable, canQueue) {
        model?.upNext(item, UpNextPlace.END)
    }
    val addToPlaylist = LibraryMenuAction(stringResource(R.string.add_to_playlist), TrackRowAction.ADD_TO_PLAYLIST.glyph().drawable, canQueue) {
        playlists?.selectPlaylist(tracks)
    }
    return downloadActions + listOfNotNull(play, playNext, addToQueue, addToPlaylist)
}

/** The failure text of an add, below the row of that item. */
@Composable
internal fun RowFailureText(item: LibraryItem?, start: androidx.compose.ui.unit.Dp) {
    val failure = LocalLibraryRows.current?.failure?.collectAsState()?.value?.takeIf { item != null && it.item == item }
    if (failure != null) FailureText(failure.text ?: stringResource(R.string.index_not_available),
        Modifier.padding(start = start, end = 16.dp, bottom = 8.dp))
}

@Composable
internal fun FailureText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.politeLiveRegion(),
        color = SuiteColors.warning(isSystemInDarkTheme()), style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun EntityRowContent(
    title: String,
    lines: List<RowLine>,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    entity: RowDotColor? = null,
    state: LibraryItemState? = null,
    stateClick: (() -> Unit)? = null,
    waitReason: String? = null,
    stateMenu: @Composable () -> Unit = {},
    coverSource: CoverSource = CoverSource.Index,
    privateMark: String? = null,
    linkState: uniffi.musicindex_ffi.LinkState? = null,
    more: (@Composable () -> Unit)? = null,
    artwork: EntityCoverArt? = null,
    titleMaxLines: Int? = null,
    isExplicit: Boolean = false,
    playBlock: PlayBlock? = null,
    onClick: (() -> Unit)?,
) {
    val click = trackClick(playBlock) { onClick?.invoke() }
    val muted = if (playBlock != null) blockedTrackColor() else Color.Unspecified
    val selecting = LocalSelecting.current
    val state = state.takeUnless { selecting }
    val rowMore = more.takeUnless { selecting }
    val color = entity?.let { EntityColors.color(it, isSystemInDarkTheme()) }
    val titleLines = if (wrapsRowText()) Int.MAX_VALUE else 1
    ListItem(
        modifier = if (selecting || (onClick == null && playBlock == null)) modifier
            else modifier.clickable(onClick = click).blockedTrackSemantics(playBlock),
        leadingContent = {
            val coverArt = artwork ?: imageUrl?.let { EntityCoverArt.Image(Cover(it, coverSource)) } ?: EntityCoverArt.Placeholder
            EntityArtworkView(coverArt, 48.dp,
                color ?: EntityColors.color(RowDotColor.ARTIST, isSystemInDarkTheme())) {
                if (color != null) MarkPlaceholder(color)
                else Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceVariant))
            }
        },
        supportingContent = if (privateMark != null || lines.isNotEmpty() || waitReason != null) { {
            Column {
                privateMark?.let { Text(it, color = muted) }
                lines.forEach { RowTextLine(it, linkState = linkState, partColor = muted.takeIf { playBlock != null }) }
                TrackWaitReasonText(waitReason)
            }
        } } else null,
        trailingContent = if (state != null || rowMore != null) { {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state != null) Box {
                    LibraryStateIcon(state, stateClick, waitReason = waitReason)
                    stateMenu()
                }
                rowMore?.invoke()
            }
        } } else null,
    ) { ExplicitTitle(title, isExplicit, color = muted, maxLines = titleMaxLines ?: titleLines) }
}

/** The page of a Library record. A show of the group podcast opens the podcast page (musicindex ADR 0149 R-PODSEARCH-1). */
internal fun libraryReleasePage(feedGuid: String, title: String, group: uniffi.musicindex_ffi.MediumGroup,
    trackGuid: String? = null): org.rainbrook.rainbrook.navigation.Page =
    if (keyCoverSource(feedGuid) == CoverSource.PrivateFeed) org.rainbrook.rainbrook.navigation.Page.PrivateRelease(feedGuid, title)
    else if (group == uniffi.musicindex_ffi.MediumGroup.PODCAST) org.rainbrook.rainbrook.navigation.Page.Podcast(feedGuid, null, title)
    else org.rainbrook.rainbrook.navigation.Page.Release(feedGuid, title, trackGuid)

internal fun libraryTrackPage(row: LibraryTrack, view: LibraryView?): Page? {
    if (keyCoverSource(row.feedGuid) == CoverSource.PrivateFeed &&
        (view == null || privateReleaseTracks(view, row.feedGuid).isEmpty())) return null
    return libraryReleasePage(row.feedGuid, row.releaseTitle, row.group)
}

/** The crate texts of a private release row, or null for a public release. */
internal fun privateReleaseText(row: uniffi.musicindex_ffi.LibraryRelease, language: String) = if (keyCoverSource(row.feedGuid) == CoverSource.PrivateFeed) {
    try { uniffi.musicindex_ffi.privateReleaseRow(row, language) } catch (_: uniffi.musicindex_ffi.LibraryBindingException) { null }
} else null

/** The crate texts of a private track row, or null for a public track. */
internal fun privateTrackText(row: uniffi.musicindex_ffi.LibraryTrack, language: String) = if (keyCoverSource(row.feedGuid) == CoverSource.PrivateFeed) {
    try { uniffi.musicindex_ffi.privateTrackRow(row, language) } catch (_: uniffi.musicindex_ffi.LibraryBindingException) { null }
} else null

/** The library state icon of a release, with the item actions and Remove from Library in its menu. */
@Composable
internal fun EntityStateIcon(item: LibraryItem) {
    val control = rememberRowState(item)
    val state = control.state ?: return
    Box {
        LibraryStateIcon(state, control.click)
        EntityStateMenu(control, item)
    }
}

@Composable
internal fun LibraryReleaseRow(row: LibraryRelease, list: RowList = RowList.LibraryReleases,
    matchedTrack: String? = null, onClick: () -> Unit) {
    val language = stringResource(R.string.language_tag)
    val text = privateReleaseText(row, language)
    EntityRow(text?.title ?: row.title, row.lines(list, language, matchedTrack), row.artworkUrl, entity = RowDotColor.FEED,
        item = LibraryItem.Release(row.feedGuid, row.group),
        coverSource = keyCoverSource(row.feedGuid),
        privateMark = text?.mark, isExplicit = row.isExplicit, onClick = onClick)
}

@Composable
internal fun LibraryTrackRow(row: LibraryTrack, onClick: (() -> Unit)?) {
    val language = stringResource(R.string.language_tag)
    val text = privateTrackText(row, language)
    val title = text?.title ?: row.title
    val lines = row.lines(RowList.SearchLibrary, language)
    val item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group)
    val source = keyCoverSource(row.feedGuid)
    val playable = row.audioUrl.isNotBlank() || row.candidates.isNotEmpty()
    if (row.group == MediumGroup.PODCAST) {
        DiscoveryEpisodeRow(title, row.isExplicit, lines, notStartedEpisodeLook(),
            row.artworkUrl?.let { Cover(it, source) }, item, privateMark = text?.mark, playable = playable, onClick = onClick)
    } else EntityRow(title, lines, row.artworkUrl, entity = RowDotColor.TRACK, item = item,
        coverSource = source, privateMark = text?.mark, playable = playable, isExplicit = row.isExplicit, onClick = onClick)
}

/** The TalkBack label of a release in a selection: the title and the second line of its row. */
@Composable
internal fun releaseLabel(row: uniffi.musicindex_ffi.LibraryRelease, language: String): String {
    val text = privateReleaseText(row, language)
    return listOfNotNull((text?.title ?: row.title).withExplicitLabel(row.isExplicit), text?.mark,
        row.lines(RowList.LibraryReleases, language).spoken()).joinToString(", ")
}

/** The TalkBack label of a track in a selection: the title and the artist of its row. */
@Composable
internal fun trackLabel(row: uniffi.musicindex_ffi.LibraryTrack, language: String): String {
    val text = privateTrackText(row, language)
    return listOfNotNull((text?.title ?: row.title).withExplicitLabel(row.isExplicit), text?.mark,
        row.lines(RowList.LibraryTracks, language).spoken()).joinToString(", ")
}

/**
 * A row of the Library Tracks segment. The segment shows tracks from many releases (musicindex ADR 0141
 * R-TRACKROW-3). The crate gives the title, the mark and the credit of a private row.
 */
@Composable
internal fun LibraryTracksSegmentRow(row: LibraryTrack, list: RowList = RowList.LibraryTracks, onClick: (() -> Unit)?) {
    val language = stringResource(R.string.language_tag)
    val text = privateTrackText(row, language)
    val lines = row.lines(list, language)
    val item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group)
    val title = text?.title ?: row.title
    val playlists = LocalPlaylistContent.current
    val block = trackPlayBlock(row.isExplicit)
    val controls = trackRowControls(item, row.audioUrl.isNotBlank() || row.candidates.isNotEmpty(), title = title, playBlock = block,
        playlist = { playlists?.selectPlaylist(listOf(row)) })
    TrackRowSlide(controls.actions, controls.privateItem, controls.run) { modifier ->
        val source = keyCoverSource(row.feedGuid)
        val placeholder = EntityColors.color(RowDotColor.TRACK, isSystemInDarkTheme())
        val playing = playsNow(row.feedGuid, row.trackGuid)
        val more: @Composable () -> Unit = { LibraryTrackMenu(title, controls.actions, controls.privateItem, controls.run) }
        if (list == RowList.LibraryEpisodes) {
            EpisodeRow(title, row.isExplicit, lines, notStartedEpisodeLook(), row.artworkUrl?.let { Cover(it, source) },
                placeholder, item, modifier, playing = playing, privateMark = text?.mark,
                playBlock = block, more = more, onClick = onClick)
        } else PlaylistTrackRow(title, row.isExplicit, lines, row.artworkUrl, source, placeholder, playing, item,
            privateMark = text?.mark, more = more, modifier = modifier, enabled = onClick != null, playBlock = block,
            onClick = { onClick?.invoke() })
    }
}

@Composable
fun LibrarySearchRow(row: uniffi.musicindex_ffi.LibrarySearchRow, onPage: (org.rainbrook.rainbrook.navigation.Page) -> Unit) {
    when (row) {
        is uniffi.musicindex_ffi.LibrarySearchRow.Release -> LibraryReleaseRow(row.release, RowList.SearchLibrary, row.matchedTrack) {
            onPage(libraryReleasePage(row.release.feedGuid, row.release.title, row.release.group))
        }
        is uniffi.musicindex_ffi.LibrarySearchRow.Track -> {
            val view = LocalPlaylistContent.current?.views?.collectAsState()?.value
            val page = libraryTrackPage(row.track, view)
            LibraryTrackRow(row.track, page?.let { { onPage(it) } })
        }
    }
}

@Composable
internal fun DownloadMenuItems(item: LibraryItem, close: () -> Unit) {
    LibraryMenuItems(downloadMenuActions(item), close)
}

@Composable
private fun downloadMenuActions(item: LibraryItem): List<LibraryMenuAction> {
    val model = LocalLibraryRows.current ?: return emptyList()
    model.views.collectAsState().value
    model.downloadRevision?.collectAsState()?.value
    val download = if (model.canDownload(item)) {
        LibraryMenuAction(stringResource(R.string.download), TrackRowAction.DOWNLOAD.glyph().drawable) { model.download(item) }
    } else null
    val remove = if (model.hasDownload(item)) {
        LibraryMenuAction(stringResource(R.string.remove_download), Removal.DOWNLOAD.drawable()) { model.removeDownload(item) }
    } else null
    return listOfNotNull(download, remove)
}

@Composable
internal fun LibraryShowEntry(show: uniffi.musicindex_ffi.LibraryShowRow, onClick: () -> Unit) {
    EntityRow(show.title, show.lines(stringResource(R.string.language_tag)), show.artworkUrl,
        entity = RowDotColor.FEED, isExplicit = show.isExplicit, onClick = onClick)
}
