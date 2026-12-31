package org.rainbrook.rainbrook.ui

import uniffi.musicindex_ffi.storedTypeWordText
import uniffi.musicindex_ffi.DownloadTap
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.libraryItemTap
import uniffi.musicindex_ffi.playTimeSpoken
import uniffi.musicindex_ffi.playTimeText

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.LibraryView
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListRowTarget

// Rainbrook ADR 0044 item 51: at this text size, the text of a list row wraps.
private const val WRAPPED_ROW_SCALE = 1.8f

// The distance from the baseline of the second line to the center of its dot.
private val DOT_RISE = 5.sp

@Composable
internal fun wrapsRowText(): Boolean = LocalDensity.current.fontScale >= WRAPPED_ROW_SCALE

@Composable
internal fun RowDuration(seconds: Long, style: TextStyle, color: Color = Color.Unspecified) {
    val spoken = playTimeSpoken(seconds.toDouble(), stringResource(R.string.language_tag))
    Text(playTimeText(seconds.toDouble()), style = style, color = color, maxLines = 1, softWrap = false,
        modifier = Modifier.semantics { contentDescription = spoken })
}

/** The second line with the publish date as its first item (musicindex ADR 0175 R-EPISODEDATE-3). */
private fun String?.afterDate(date: String?): String? =
    if (date == null) this else listOfNotNull(date, this?.takeIf { it.isNotBlank() }).joinToString(" · ")

@Composable
fun SearchRow(row: SearchListRow, onClick: () -> Unit) {
    val date = if (row.target is SearchListRowTarget.Episode) episodeDate(MediumGroup.PODCAST, row.pubDate) else null
    EntityRow(row.title, row.subtitle.afterDate(date), row.subtitleIsFallback, row.imageUrl, row.dot to row.hollow,
        row.typeWord, row.durationSecs, item = row.libraryItem(), isExplicit = row.isExplicit, linkState = row.linkState,
        subtitleMaxLines = if (date == null) 1 else 2, onClick = onClick)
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
    item: LibraryItem? = null,
    coverSource: CoverSource = CoverSource.Index,
    privateMark: String? = null,
    linkState: uniffi.musicindex_ffi.LinkState? = null,
    hasStateWord: Boolean = !typeWord.isNullOrEmpty(),
    typeFromHeading: Boolean = false,
    playable: Boolean = true,
    artwork: EntityCoverArt? = null,
    titleMaxLines: Int? = null,
    isExplicit: Boolean = false,
    subtitleMaxLines: Int = 1,
    onClick: (() -> Unit)?,
) {
    val control = rememberRowState(item)
    val block = (item as? LibraryItem.Track)?.let { trackPlayBlock(isExplicit) }
    val controls = (item as? LibraryItem.Track)?.let {
        trackRowControls(it, playable, control = control, title = title, playBlock = block)
    }
    TrackRowSlide(controls?.actions, controls?.privateItem == true, { controls?.run?.invoke(it) }) { modifier ->
        Column {
            EntityRowContent(title, subtitle, subtitleIsFallback, imageUrl, dot, typeWord, durationSecs,
                modifier = modifier, entity = entity, state = control.state, waitReason = trackWaitReason(item),
                stateClick = control.click, stateMenu = { EntityStateMenu(control, item) }, coverSource = coverSource,
                privateMark = privateMark, linkState = linkState, hasStateWord = hasStateWord, typeFromHeading = typeFromHeading,
                more = controls?.let { { LibraryTrackMenu(title, it.actions, it.privateItem, it.run) } },
                artwork = artwork, titleMaxLines = titleMaxLines, isExplicit = isExplicit,
                subtitleMaxLines = subtitleMaxLines, playBlock = block, onClick = onClick)
            RowFailureText(item, 80.dp)
        }
    }
}

/** The menu of the library icon of a release or an artist: the item actions and Remove from Library. */
@Composable
internal fun EntityStateMenu(control: RowStateControl, item: LibraryItem?) {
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

/** The play, Up Next and playlist actions of a Library item. */
@Composable
internal fun LibraryItemActions(item: LibraryItem, onPlay: (() -> Unit)?, close: () -> Unit) {
    val model = LocalLibraryRows.current
    val playlists = LocalPlaylistContent.current
    DownloadMenuItems(item, close)
    val contents = model?.views?.collectAsState()?.value
    val canQueue = when (item) {
        is LibraryItem.Release -> contents?.releases?.any { it.feedGuid == item.feedGuid && it.tracks.isNotEmpty() } == true
        is LibraryItem.Track -> contents?.allTracks?.any { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid } == true
    }
    if (onPlay != null) ActionMenuItem(stringResource(R.string.action_play), R.drawable.play_arrow_default) {
        close()
        onPlay()
    }
    UpNextMenuItems(canQueue) { place ->
        close()
        model?.upNext(item, place)
    }
    ActionMenuItem(stringResource(R.string.add_to_playlist), TrackRowAction.ADD_TO_PLAYLIST.glyph().drawable, canQueue) {
        close()
        val tracks = when (item) {
            is LibraryItem.Release -> contents?.releases?.find { it.feedGuid == item.feedGuid }?.tracks.orEmpty()
            is LibraryItem.Track -> contents?.allTracks?.filter { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid }.orEmpty()
        }
        if (tracks.isNotEmpty()) playlists?.selectPlaylist(tracks)
    }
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
    subtitle: String?,
    subtitleIsFallback: Boolean,
    imageUrl: String?,
    dot: Pair<RowDotColor, Boolean>?,
    typeWord: String?,
    durationSecs: Long?,
    modifier: Modifier = Modifier,
    entity: RowDotColor? = dot?.first,
    state: LibraryItemState? = null,
    stateClick: (() -> Unit)? = null,
    waitReason: String? = null,
    stateMenu: @Composable () -> Unit = {},
    coverSource: CoverSource = CoverSource.Index,
    privateMark: String? = null,
    linkState: uniffi.musicindex_ffi.LinkState? = null,
    hasStateWord: Boolean = !typeWord.isNullOrEmpty(),
    typeFromHeading: Boolean = false,
    more: (@Composable () -> Unit)? = null,
    artwork: EntityCoverArt? = null,
    titleMaxLines: Int? = null,
    isExplicit: Boolean = false,
    subtitleMaxLines: Int = 1,
    playBlock: PlayBlock? = null,
    onClick: (() -> Unit)?,
) {
    val click = trackClick(playBlock) { onClick?.invoke() }
    val muted = if (playBlock != null) blockedTrackColor() else Color.Unspecified
    val selecting = LocalSelecting.current
    val state = state.takeUnless { selecting }
    val rowMore = more.takeUnless { selecting }
    val language = stringResource(R.string.language_tag)
    val shownTypeWord = typeWord?.takeIf { it.isNotEmpty() } ?: linkMarkerPresentation(linkState, dot?.second, hasStateWord, language).word
    val color = entity?.let { EntityColors.color(it, isSystemInDarkTheme()) }
    val wraps = wrapsRowText()
    val lines = if (wraps) Int.MAX_VALUE else 1
    val subtitleColor = if (playBlock != null) muted else if (subtitleIsFallback) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant
    val typeColor = when {
        playBlock != null -> muted
        typeWord == null -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> Color.Unspecified
    }
    val duration: @Composable (() -> Unit)? =
        durationSecs?.let { { RowDuration(it, MaterialTheme.typography.labelSmall, muted) } }
    val columnText = LocalDurationColumn.current
    val style = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val columnWidth = columnText?.let { with(LocalDensity.current) { measurer.measure(it, style).size.width.toDp() } }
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
        supportingContent = {
            Column {
                privateMark?.let { Text(it, color = muted) }
                val rowDot: @Composable (Modifier) -> Unit = { modifier ->
                    val presentation = linkMarkerPresentation(linkState, dot?.second, hasStateWord, language)
                    // With hasStateWord and no type word, the subtitle has the word.
                    if (color != null && (hasStateWord || showsTypeDot(shownTypeWord, typeFromHeading))) LinkStateMarker(presentation, color, modifier)
                }
                if (wraps || subtitleMaxLines > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        // The dot stays at the middle of the first line.
                        val rise = with(LocalDensity.current) { DOT_RISE.roundToPx() }
                        rowDot(Modifier.alignBy { it.measuredHeight / 2 + rise })
                        if (shownTypeWord != null || !subtitle.isNullOrEmpty()) Text(buildAnnotatedString {
                            shownTypeWord?.let { if (typeColor != Color.Unspecified) withStyle(SpanStyle(typeColor)) { append(it) } else append(it) }
                            subtitle?.takeIf { it.isNotEmpty() }?.let { withStyle(SpanStyle(subtitleColor)) { append((if (shownTypeWord != null) " · " else "") + it) } }
                        }, Modifier.alignByBaseline(), maxLines = if (wraps) Int.MAX_VALUE else subtitleMaxLines,
                            overflow = if (wraps) TextOverflow.Clip else TextOverflow.Ellipsis)
                    }
                    if (wraps) duration?.invoke()
                } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowDot(Modifier)
                    shownTypeWord?.let { Text(it, maxLines = 1, color = typeColor) }
                    // An empty credit, for example of a private feed with no author, shows no separator.
                    subtitle?.takeIf { it.isNotEmpty() }?.let {
                        Text((if (shownTypeWord != null) "· " else "") + it, color = subtitleColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TrackWaitReasonText(waitReason)
            }
        },
        trailingContent = if (state != null || rowMore != null || (!wraps && columnWidth != null)) { {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state != null) Box {
                    LibraryStateIcon(state, stateClick, waitReason = waitReason)
                    stateMenu()
                }
                if (!wraps && columnWidth != null) Box(Modifier.width(columnWidth), contentAlignment = Alignment.CenterEnd) {
                    duration?.invoke()
                }
                rowMore?.invoke()
            }
        } } else duration.takeUnless { wraps },
    ) { ExplicitTitle(title, isExplicit, color = muted, maxLines = titleMaxLines ?: lines) }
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
fun LibraryReleaseRow(row: uniffi.musicindex_ffi.LibraryRelease, matchedTrack: String? = null, onClick: () -> Unit) {
    val language = stringResource(R.string.language_tag)
    val text = privateReleaseText(row, language)
    val subtitle = listOfNotNull((text?.secondLine ?: row.artist).takeIf { it.isNotEmpty() },
        matchedTrack?.let { stringResource(R.string.library_matched_track, it) }).joinToString(" · ")
    EntityRow(text?.title ?: row.title, subtitle, false, row.artworkUrl, RowDotColor.FEED to false,
        storedTypeWordText(row.typeWord, language), null, item = LibraryItem.Release(row.feedGuid, row.group),
        coverSource = keyCoverSource(row.feedGuid),
        privateMark = text?.mark, isExplicit = row.isExplicit, onClick = onClick)
}

@Composable
fun LibraryTrackRow(row: uniffi.musicindex_ffi.LibraryTrack, onClick: (() -> Unit)?) {
    val language = stringResource(R.string.language_tag)
    val text = privateTrackText(row, language)
    val typeWord = if (text == null) storedTypeWordText(row.typeWord, language) else null
    val date = episodeDate(row.group, row.pubDate)
    val secondLine = (text?.secondLine ?: storedTrackSecondLine(row, language)).afterDate(date)
    EntityRow(text?.title ?: row.title, secondLine, false, row.artworkUrl,
        RowDotColor.TRACK to false, typeWord, row.durationSeconds, item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group),
        coverSource = keyCoverSource(row.feedGuid), privateMark = text?.mark,
        playable = row.audioUrl.isNotBlank() || row.candidates.isNotEmpty(), isExplicit = row.isExplicit,
        subtitleMaxLines = if (date == null) 1 else 2, onClick = onClick)
}

/**
 * The credit of a stored track. The crate gives the text for a track with no artist (musicindex ADR 0122
 * R-CLIENT-3 item 1). An episode with no author has no credit.
 */
internal fun storedTrackCredit(row: uniffi.musicindex_ffi.LibraryTrack, language: String): String? =
    uniffi.musicindex_ffi.trackCreditLine(
        if (row.group == uniffi.musicindex_ffi.MediumGroup.PODCAST) "podcast" else row.medium,
        row.artist.ifEmpty { null }, language)?.text

/** The credit and the release title of a stored track. */
private fun storedTrackSecondLine(row: uniffi.musicindex_ffi.LibraryTrack, language: String): String =
    listOfNotNull(storedTrackCredit(row, language), row.releaseTitle).filter { it.isNotEmpty() }.joinToString(" · ")

/** The TalkBack label of a release in a selection: the title and the second line of its row. */
@Composable
internal fun releaseLabel(row: uniffi.musicindex_ffi.LibraryRelease, language: String): String {
    val text = privateReleaseText(row, language)
    return listOf((text?.title ?: row.title).withExplicitLabel(row.isExplicit), text?.secondLine ?: row.artist).filter { it.isNotEmpty() }.joinToString(", ")
}

/** The TalkBack label of a track in a selection: the title and the artist of its row. */
@Composable
internal fun trackLabel(row: uniffi.musicindex_ffi.LibraryTrack, language: String): String {
    val text = privateTrackText(row, language)
    return listOfNotNull((text?.title ?: row.title).withExplicitLabel(row.isExplicit), storedTrackCredit(row, language)).filter { it.isNotEmpty() }.joinToString(", ")
}

/**
 * A row of the Library Tracks segment. The segment shows tracks from many releases (musicindex ADR 0141
 * R-TRACKROW-3). The crate gives the title, the mark and the credit of a private row.
 */
@Composable
fun LibraryTracksSegmentRow(row: uniffi.musicindex_ffi.LibraryTrack, onClick: (() -> Unit)?) {
    val language = stringResource(R.string.language_tag)
    val text = privateTrackText(row, language)
    val artist = storedTrackCredit(row, language)
    val item = LibraryItem.Track(row.feedGuid, row.trackGuid, row.group)
    val title = text?.title ?: row.title
    val playlists = LocalPlaylistContent.current
    val block = trackPlayBlock(row.isExplicit)
    val controls = trackRowControls(item, row.audioUrl.isNotBlank() || row.candidates.isNotEmpty(), title = title, playBlock = block,
        playlist = { playlists?.selectPlaylist(listOf(row)) })
    TrackRowSlide(controls.actions, controls.privateItem, controls.run) { modifier ->
        PlaylistTrackRow(TrackRowText.playlist(title, artist, row.durationSeconds, row.isExplicit,
            episodeDate(row.group, row.pubDate)), row.artworkUrl,
            keyCoverSource(row.feedGuid), EntityColors.color(RowDotColor.TRACK, isSystemInDarkTheme()),
            playsNow(row.feedGuid, row.trackGuid), item, privateMark = text?.mark,
            more = { LibraryTrackMenu(title, controls.actions, controls.privateItem, controls.run) }, modifier = modifier,
            enabled = onClick != null, playBlock = block, onClick = { onClick?.invoke() })
    }
}

@Composable
fun LibrarySearchRow(row: uniffi.musicindex_ffi.LibrarySearchRow, onPage: (org.rainbrook.rainbrook.navigation.Page) -> Unit) {
    when (row) {
        is uniffi.musicindex_ffi.LibrarySearchRow.Release -> LibraryReleaseRow(row.release, row.matchedTrack) {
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
    val model = LocalLibraryRows.current ?: return
    model.views.collectAsState().value
    model.downloadRevision?.collectAsState()?.value
    if (model.canDownload(item)) ActionMenuItem(stringResource(R.string.download), TrackRowAction.DOWNLOAD.glyph().drawable) {
        close()
        model.download(item)
    }
    if (model.hasDownload(item)) ActionMenuItem(stringResource(R.string.remove_download), Removal.DOWNLOAD.drawable()) {
        close()
        model.removeDownload(item)
    }
}
