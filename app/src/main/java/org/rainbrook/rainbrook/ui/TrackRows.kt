package org.rainbrook.rainbrook.ui

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowActions
import uniffi.musicindex_ffi.TrackRowInput
import uniffi.musicindex_ffi.TrackRowPlace
import uniffi.musicindex_ffi.UpNextPlace
import uniffi.musicindex_ffi.trackRowActions
import uniffi.musicindex_ffi.playTimeSpoken
import uniffi.musicindex_ffi.playTimeText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.page.PageDates
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.NewView
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.playBlock
import org.rainbrook.rainbrook.player.PlaybackCenter

/** The feed GUID and the track GUID of the current queue item. */
val LocalPlayingTrack = compositionLocalOf<Pair<String, String>?> { null }

internal val LocalPlayBlockNotice = compositionLocalOf<(PlayBlock) -> Unit> { PlaybackCenter::showPlayBlock }

@Composable
internal fun trackPlayBlock(isExplicit: Boolean): PlayBlock? {
    val library = LocalPlaylistContent.current
    val show by (library?.showExplicit ?: PlaybackCenter.showExplicit).collectAsState()
    return playBlock(isExplicit, show)
}

@Composable
internal fun blockedTrackColor(): Color = SuiteColors.value("text-muted", androidx.compose.foundation.isSystemInDarkTheme())

/** TalkBack removes the click action of a disabled row, so the row has only the state text. */
@Composable
internal fun Modifier.blockedTrackSemantics(block: PlayBlock?): Modifier {
    if (block == null || LocalSelecting.current) return this
    val unavailable = stringResource(R.string.queue_tool_unavailable)
    return semantics { stateDescription = unavailable }
}

@Composable
internal fun trackClick(block: PlayBlock?, onClick: () -> Unit): () -> Unit {
    val show = LocalPlayBlockNotice.current
    return if (block == null) onClick else ({ show(block) })
}

/** The publish date of an episode, or null for a music track (musicindex ADR 0175 R-EPISODEDATE-2). */
@Composable
internal fun episodeDate(group: MediumGroup?, pubDate: Long?): String? =
    if (group == MediumGroup.PODCAST && pubDate != null) PageDates.date(pubDate, labelLocale()) else null

/**
 * The text of a track row (musicindex ADR 0141). A release row has a number and no artist. A playlist row has no
 * number, and its second line is "artist · duration" (R-TRACKROW-3). The date of an episode is the first item of the
 * second line (musicindex ADR 0175 R-EPISODEDATE-3).
 */
data class TrackRowText(val number: Int?, val title: String, val artist: String?, val durationSeconds: Long?,
    val isExplicit: Boolean = false, val date: String? = null) {
    val duration: String? get() = durationSeconds?.let { playTimeText(it.toDouble()) }
    val secondLine: String? get() = secondLineParts(duration).joinToString(" · ").ifEmpty { null }

    @Composable
    internal fun spokenSecondLine(): String? =
        secondLineParts(durationSeconds?.let { playTimeSpoken(it.toDouble(), stringResource(R.string.language_tag)) })
            .joinToString(", ").ifEmpty { null }

    private fun secondLineParts(duration: String?) = listOfNotNull(date, artist, duration).filter { it.isNotBlank() }

    companion object {
        fun release(number: Int, title: String, durationSeconds: Long?, isExplicit: Boolean = false, date: String? = null) =
            TrackRowText(number, title, null, durationSeconds, isExplicit, date)
        fun playlist(title: String, artist: String?, durationSeconds: Long?, isExplicit: Boolean = false, date: String? = null) =
            TrackRowText(null, title, artist, durationSeconds, isExplicit, date)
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

@Composable
internal fun trackWaitReason(item: LibraryItem?): String? {
    val track = item as? LibraryItem.Track ?: return null
    if (LocalSelecting.current) return null
    val model = LocalLibraryRows.current ?: return null
    model.downloadRevision?.collectAsState()?.value
    return model.waitReason(track, stringResource(R.string.language_tag))
}

@Composable
internal fun TrackWaitReasonText(reason: String?) {
    if (reason != null) Text(reason, Modifier.clearAndSetSemantics {},
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The library state icon of a track row. A tap on the check opens a menu with Remove from Library. */
@Composable
internal fun TrackStateIcon(item: LibraryItem?, waitReason: String?) {
    if (item == null) return
    val control = rememberRowState(item)
    val state = control.state ?: return
    Box {
        LibraryStateIcon(state, control.click, waitReason = waitReason)
        DropdownMenu(control.menu, onDismissRequest = { control.menu = false }) {
            DownloadMenuItems(item) { control.menu = false }
            LibraryRemoveMenuItem(item) {
                control.menu = false
                control.model?.remove(item)
            }
        }
    }
}

/** More with the actions of a Library item. */
@Composable
internal fun LibraryItemMore(item: LibraryItem, title: String, onPlay: (() -> Unit)?) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AccentIconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, title))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            LibraryItemActions(item, onPlay) { expanded = false }
        }
    }
}

internal val RELEASE_TRACK_COVER_SIZE = 44.dp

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
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
    isNew: Boolean = false,
    playBlock: PlayBlock? = null,
    more: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val wraps = wrapsRowText()
    val selecting = LocalSelecting.current
    val click = trackClick(playBlock, onClick)
    val muted = if (playBlock != null) blockedTrackColor() else null
    val shownSecondary = muted ?: secondaryColor
    val waitReason = trackWaitReason(item)
    Column {
        Row(modifier.newTrackLabel(isNew, text, playing).fillMaxWidth().heightIn(min = 64.dp)
            .then(if (selecting) Modifier else Modifier.clickable(enabled = enabled || playBlock != null, onClick = click))
            .blockedTrackSemantics(playBlock)
            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clearNewTrackText(isNew)) { NumberColumn(text.number, columnText, playing, shownSecondary) }
            artwork(RELEASE_TRACK_COVER_SIZE)
            Column(Modifier.weight(1f).clearNewTrackText(isNew)) {
                ExplicitTitle(text.title, text.isExplicit, style = MaterialTheme.typography.bodyLarge,
                    color = muted ?: if (playing) MaterialTheme.colorScheme.primary else titleColor,
                    maxLines = if (wraps) Int.MAX_VALUE else 2)
                if (loading) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp).loadingLabel(), strokeWidth = 2.dp)
                else if (!text.date.isNullOrBlank()) text.secondLine?.let { line ->
                    WordWrapText(line, style = MaterialTheme.typography.bodySmall, color = shownSecondary,
                        spoken = text.spokenSecondLine() ?: line)
                }
                else text.durationSeconds?.let { RowDuration(it, MaterialTheme.typography.bodySmall, shownSecondary) }
                TrackWaitReasonText(waitReason)
            }
            if (!selecting) Row(verticalAlignment = Alignment.CenterVertically) {
                TrackStateIcon(item, waitReason)
                more()
            }
            if (isNew) NewTrackDot(Modifier.padding(end = 16.dp))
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
    modifier: Modifier = Modifier,
    privateMark: String? = null,
    secondaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = Color.Unspecified,
    enabled: Boolean = true,
    isNew: Boolean = false,
    playBlock: PlayBlock? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    end: @Composable RowScope.() -> Unit = {},
    more: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val wraps = wrapsRowText()
    val selecting = LocalSelecting.current
    val click = trackClick(playBlock, onClick)
    val muted = if (playBlock != null) blockedTrackColor() else null
    val shownSecondary = muted ?: secondaryColor
    val waitReason = trackWaitReason(item)
    Column {
        Row(modifier.newTrackLabel(isNew, text, playing, privateMark).fillMaxWidth().heightIn(min = 64.dp)
            .then(if (selecting) Modifier else Modifier.clickable(enabled = enabled || playBlock != null, onClick = click))
            .blockedTrackSemantics(playBlock)
            .padding(start = 16.dp, end = if (selecting) 16.dp else 0.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clearNewTrackText(isNew), contentAlignment = Alignment.Center) {
                TrackArtwork(imageUrl?.let { Cover(it, coverSource) }, CoverUse.Page, size = 48.dp) {
                    MarkPlaceholder(placeholder)
                }
                if (playing) ArtworkBars(stringResource(R.string.now_playing))
            }
            Column(Modifier.weight(1f).clearNewTrackText(isNew)) {
                // A line breaks only at a space, so the row with its controls does not cut a word.
                val titleStyle = MaterialTheme.typography.bodyLarge
                val shownColor = muted ?: if (playing) MaterialTheme.colorScheme.primary else titleColor
                val lines = if (wraps) Int.MAX_VALUE else 2
                ExplicitTitle(text.title, text.isExplicit, style = titleStyle, color = shownColor,
                    maxLines = lines) { titleModifier, onEnd ->
                    WordWrapText(text.title, titleModifier, style = titleStyle, color = shownColor, maxLines = lines,
                        onLastLineEnd = onEnd)
                }
                privateMark?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = shownSecondary) }
                // A long second line wraps, and the duration stays in view (R-TRACKROW-3 item 1.2).
                text.secondLine?.let { line ->
                    WordWrapText(line, style = MaterialTheme.typography.bodyMedium, color = shownSecondary,
                        spoken = text.spokenSecondLine() ?: line)
                }
                TrackWaitReasonText(waitReason)
            }
            // In the selection, the circle replaces the controls (Rainbrook ADR 0044 item 17).
            if (!selecting) Row(verticalAlignment = Alignment.CenterVertically) {
                TrackStateIcon(item, waitReason)
                trailing()
                more()
                // The drag handle is at the trailing edge, in the Material form.
                end()
            }
            if (isNew) NewTrackDot(Modifier.padding(end = 16.dp))
        }
        RowFailureText(item, 80.dp)
    }
}

/** The bars icon on a cover of 48 dp (musicindex ADR 0141 R-TRACKROW-3). */
@Composable
internal fun ArtworkBars(description: String?) {
    Box(Modifier.size(48.dp).background(Color.Black.copy(alpha = .45f), artShape(48.dp)),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.equalizer_default), description, Modifier.size(20.dp), tint = Color.White)
    }
}

@Composable
internal fun privateRowMark(feedGuid: String): String? =
    if (keyCoverSource(feedGuid) == CoverSource.PrivateFeed) uniffi.musicindex_ffi.privateFeedRowMark(stringResource(R.string.language_tag)) else null

internal class TrackRowControls(
    val actions: TrackRowActions,
    val privateItem: Boolean,
    val run: (TrackRowAction) -> Unit,
)

@Composable
internal fun trackRowControls(
    item: LibraryItem.Track,
    playable: Boolean,
    title: String,
    place: TrackRowPlace = TrackRowPlace.LIST,
    control: RowStateControl = rememberRowState(item),
    upNext: (UpNextPlace) -> Unit = { control.model?.upNext(item, it) },
    playlist: () -> Unit = { control.model?.playlist(item) },
    add: () -> Unit = { control.model?.add(item) },
    download: () -> Unit = { control.model?.download(item) },
    removeFromPlace: () -> Unit = {},
    markHeard: () -> Unit = {},
    playBlock: PlayBlock? = null,
): TrackRowControls {
    val privateFeed = keyCoverSource(item.feedGuid) == CoverSource.PrivateFeed
    val actions = trackRowActions(TrackRowInput(playBlock, place, requireNotNull(control.state), LocalSelecting.current,
        playable, privateFeed, item.feedGuid.isNotBlank() && item.trackGuid.isNotBlank()), stringResource(R.string.language_tag))
    val report = LocalReportContent.current
    val information = LocalTrackInformation.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return TrackRowControls(actions, privateFeed) { action ->
        when (action) {
            TrackRowAction.PLAY_NEXT -> upNext(UpNextPlace.NEXT)
            TrackRowAction.ADD_TO_QUEUE -> upNext(UpNextPlace.END)
            TrackRowAction.ADD_TO_PLAYLIST -> playlist()
            TrackRowAction.COPY_RSS_URL -> {
                val url = control.model?.views?.value?.privateFeeds?.firstOrNull { it.feedGuid == item.feedGuid }?.source?.url
                if (url != null) scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(url, url)))
                }
            }
            TrackRowAction.ADD_TO_LIBRARY -> add()
            TrackRowAction.REMOVE_FROM_LIBRARY -> control.model?.remove(item)
            TrackRowAction.DOWNLOAD -> download()
            TrackRowAction.REMOVE_DOWNLOAD -> control.model?.removeDownload(item)
            TrackRowAction.MARK_HEARD -> markHeard()
            TrackRowAction.INFORMATION -> information(item.feedGuid, item.trackGuid, item.group ?: MediumGroup.MUSIC)
            TrackRowAction.REPORT -> report(item.reportSubject(title))
            TrackRowAction.REMOVE_FROM_PLAYLIST, TrackRowAction.REMOVE_FROM_UP_NEXT -> removeFromPlace()
        }
    }
}


@Composable
internal fun NewTrackDot(modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).background(Color(0xFF0A84FF), CircleShape))
}

@Composable
private fun Modifier.newTrackLabel(isNew: Boolean, text: TrackRowText, playing: Boolean, privateMark: String? = null): Modifier {
    if (!isNew) return this
    val label = listOfNotNull(
        if (playing) stringResource(R.string.now_playing) else text.number?.toString(),
        text.title.withExplicitLabel(text.isExplicit),
        privateMark,
        text.spokenSecondLine(),
    ).joinToString(", ").withNewTrackLabel(true)
    return semantics { contentDescription = label }
}

private fun Modifier.clearNewTrackText(isNew: Boolean): Modifier =
    if (isNew) clearAndSetSemantics {} else this

@Composable
internal fun String.withNewTrackLabel(isNew: Boolean): String =
    if (isNew) "$this, ${stringResource(R.string.library_new)}" else this

@Composable
internal fun NewView.trackGuids(): Set<String> =
    remember(newTrackGuids) { newTrackGuids.toSet() }
