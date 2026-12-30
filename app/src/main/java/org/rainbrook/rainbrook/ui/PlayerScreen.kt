package org.rainbrook.rainbrook.ui

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import org.rainbrook.rainbrook.player.FullScreenState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import uniffi.musicindex_ffi.InfoMenuAction
import uniffi.musicindex_ffi.InfoMenuState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.audio.MoodbarColors
import androidx.compose.ui.zIndex
import kotlin.math.abs
import uniffi.musicindex_ffi.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.media3.session.MediaController
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.EpisodeSongList
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.rainbrook.rainbrook.player.PlayingSource
import org.rainbrook.rainbrook.player.SeekBarStyle
import org.rainbrook.rainbrook.relay.ShownTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerScreen(station: String, state: PlayerScreenView, track: ShownTrack?, onClose: () -> Unit, onMainAction: () -> Unit, stationSource: Boolean = true,
    source: TransportSource, duration: Double?, mediaId: String?, onSeek: (SeekRequest) -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit,
    hasCurrent: Boolean, onUpNext: () -> Unit, onBoost: () -> Unit = {},
    infoMenu: InfoMenuState = InfoMenuState(emptyList(), false), onInfoAction: (InfoMenuAction) -> Unit = {},
    libraryItem: org.rainbrook.rainbrook.library.LibraryItem.Track? = null,
    contextTitle: String? = null,
    contextPage: QueuePage? = null,
    stationKind: StationKind? = null,
    liveItem: LiveTabRow? = null,
    showLiveDot: Boolean = false,
    video: PlayerVideoState? = null,
    videoController: MediaController? = null,
    playingSource: PlayingSource? = null,
    onSelectSource: (Any, SourceEntry) -> Unit = { _, _ -> },
    onSelectQuality: (Any, QualityEntry) -> Unit = { _, _ -> },
    /** The title of the queue item, for the Library state control. */
    itemTitle: String? = null,
    songs: EpisodeSongList = EpisodeSongList(),
    statusIsError: Boolean = false,
    lines: PlayerLines = PlayerLines(null, false, null, false),
    album: String? = null,
    singleAudioFile: Boolean = false,
    moodbar: MoodbarColors? = null,
    onLineTarget: (SearchListRowTarget) -> Unit = {},
    onSourcePage: (QueuePage, String) -> Unit = { _, _ -> },
    canOpenAppPage: (QueuePage.App, String) -> Boolean = { _, _ -> false },
    onRelease: (PlayerReleaseRoute) -> Unit = {},
    seekBarStyle: SeekBarStyle = SeekBarStyle.PLAIN,
    playBlock: uniffi.musicindex_ffi.PlayBlock? = null,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var savedFullScreen by rememberSaveable(stateSaver = listSaver({ it.saved() }, FullScreenState::restored)) {
        mutableStateOf(FullScreenState())
    }
    val fullScreen = savedFullScreen.at(landscape, video?.hasPictureTrack)
    SideEffect { savedFullScreen = fullScreen }
    var songsOpen by rememberSaveable { mutableStateOf(false) }
    // An episode that ends removes its songs.
    LaunchedEffect(songs.rows.isEmpty()) {
        if (songs.rows.isEmpty()) songsOpen = false
    }
    var height by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)
    val scrollState = rememberScrollState()
    val seekTouch = remember { SeekTouch() }
    val reduceMotion = rememberReduceMotion()
    val dim = animateFloatAsState(if (seekTouch.lens != null) 0.7f else 0f,
        if (reduceMotion) snap() else tween(180), label = "seek dim")
    val pageColor = MaterialTheme.colorScheme.surfaceContainer
    val dimmed = Modifier.drawWithContent {
        drawContent()
        if (dim.value > 0f) drawRect(pageColor.copy(alpha = dim.value))
    }
    val appName = stringResource(R.string.app_name)
    val name = remember(liveItem, contextTitle, contextPage, stationSource, station, stationKind, appName) {
        sourceName(liveItem, contextTitle?.takeIf { !stationSource && it.isNotBlank() },
            station.takeIf { stationSource }, if (stationSource) station else appName, contextPage, stationKind)
    }
    val barPage = name.page?.takeIf { it !is QueuePage.App || canOpenAppPage(it, name.title) }
    // The page color shows behind the status bar, above the rounded top corners (ADR 0012 R-LOOK-5 item 2).
    Surface(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).onSizeChanged { height = it.height }.pointerInput(height) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            seekTouch.blocksParent = false
            var dragging = false
            var eligible = scrollState.value == 0
            var distance = 0f
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (seekTouch.blocksParent && seekTouch.state == SeekGesture.State.Idle) {
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                    continue
                }
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val offset = change.position - down.position
                if (seekTouch.blocksParent) eligible = false
                if (!dragging && eligible) {
                    if (abs(offset.x) > viewConfiguration.touchSlop || offset.y < -viewConfiguration.touchSlop) {
                        eligible = false
                    } else if (offset.y > viewConfiguration.touchSlop) {
                        dragging = true
                    }
                }
                if (dragging) {
                    distance = offset.y
                    change.consume()
                }
                if (!change.pressed) {
                    if (dragging && height > 0 && distance > height / 4f) close()
                    break
                }
            } while (true)
        }
    }.statusBarsPadding(), shape = BottomSheetDefaults.ExpandedShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            CenterAlignedTopAppBar(modifier = dimmed, title = {
                SmallBarTitle(name.title, subtitle = name.subtitle, accent = barPage != null && name.pageAccent,
                    onClick = barPage?.let { page -> { onSourcePage(page, name.title) } })
            }, navigationIcon = {
                AccentIconButton(onClick = onClose) { Icon(painterResource(R.drawable.keyboard_arrow_down_default), stringResource(R.string.close_player)) }
            }, actions = {
                if (hasCurrent) AccentIconButton(onClick = onUpNext) {
                    Icon(painterResource(R.drawable.format_list_bulleted_default), stringResource(R.string.queue))
                }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val titleStyle = MaterialTheme.typography.titleLarge
                val titleLine = textLineHeight(titleStyle)
                val artistStyle = LocalTextStyle.current
                val albumStyle = MaterialTheme.typography.bodyMedium
                val artistLine = textLineHeight(artistStyle)
                val albumLine = textLineHeight(albumStyle)
                val layout = playerLayout(maxWidth, maxHeight, titleLine, artistLine, albumLine,
                    seekSlotHeight(), boostHeartHeight())
                @Composable
                fun Artwork() {
                    Box(dimmed) {
                        PlayerArtwork(track?.cover, layout.cover, video.takeUnless { fullScreen.open }, videoController) {
                            savedFullScreen = fullScreen.opened()
                        }
                    }
                }
                // Each part has a constant height, so a change of the source moves nothing (musicindex ADR 0165 R-VIDEO-4).
                @Composable
                fun Texts() {
                    val current = playingSource?.takeIf { it.mediaId == mediaId }
                    val language = stringResource(R.string.language_tag)
                    val selection = remember(current, language) { current?.selection(language) }
                    val showSourceLine = selection?.showsControl == true
                    val thirdLine = lines.showTitle ?: album
                    // A station with no track shows its name here also, as on the iPhone (ADR 0012 R-LOOK-5 item 5).
                    val title = track?.title
                        ?: name.title.takeIf { showSourceLine || (stationSource && liveItem == null) }
                    // The block has the constant height, and its lines have no space between them (ADR 0012 R-LOOK-5 item 5).
                    Column(Modifier.fillMaxWidth().then(dimmed)
                        .heightIn(min = titleLine * layout.titleLines + artistLine + PLAYER_BUTTON + albumLine),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (title != null) {
                            PlayerTrackTitle(title, titleStyle, layout.titleLines, lines.titleAccent, lines.artist != null,
                                lines.title?.let { route -> { onLineTarget(route) } })
                            track?.artist?.let { artist ->
                                PlayerTextLine(artist, artistStyle, artistLine, lines.artistAccent,
                                    if (showSourceLine || thirdLine != null) Alignment.Bottom else Alignment.Top,
                                    lines.artist?.let { route -> { onLineTarget(route) } })
                            }
                        }
                        Row(Modifier, Arrangement.spacedBy(PLAYER_GAP),
                            Alignment.CenterVertically) {
                            if (showLiveDot) LiveNowLabel()
                            state.status?.let {
                                Text(it, Modifier.weight(1f, fill = false).politeLiveRegion(), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (statusIsError) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (current != null && selection != null) key(current.play) {
                                PlayerSourceLine(selection, Modifier.weight(1f, fill = false),
                                    onSelectQuality = { onSelectQuality(current.play, it) }) {
                                    onSelectSource(current.play, it)
                                }
                            }
                        }
                        if (thirdLine == null) Box(Modifier.height(albumLine))
                        else PlayerTextLine(thirdLine, albumStyle, albumLine, lines.releaseAccent, Alignment.Top,
                            lines.release?.let { route -> { onRelease(route) } })
                    }
                }
                @Composable
                fun Seek() {
                    val currentMoodbar = moodbar?.takeIf { it.mediaId == mediaId }
                    val look = if (seekBarStyle == SeekBarStyle.COLORS && singleAudioFile &&
                        video?.hasPictureTrack != true && currentMoodbar?.plain != true) {
                        SeekLook.GRAY
                    } else SeekLook.PLAIN
                    PlayerSeekRow(state, source, duration, mediaId, onSeek, marks = songs.marks,
                        look = look, moodParts = currentMoodbar?.parts.orEmpty(),
                        touch = seekTouch, textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        songsButton = if (songs.rows.isEmpty()) null else {
                            { Box(dimmed) { SongsButton(songs.buttonText) { songsOpen = true } } }
                        })
                }
                val windowRow = state.windowRow
                val sideControls = transportPreviousNext(source)
                val leading = when (sideControls) {
                    PreviousNext.QUEUE_TRACKS, PreviousNext.EPISODE_SONGS ->
                        R.drawable.skip_previous_fill1 to R.string.previous
                    PreviousNext.SKIP_BACK_FORWARD -> R.drawable.replay_15_default to R.string.back_15_seconds
                    PreviousNext.BACK_ONLY ->
                        if (windowRow != null) R.drawable.replay_15_default to R.string.back_15_seconds else null
                    PreviousNext.NONE -> null
                }
                val trailing = when (sideControls) {
                    PreviousNext.QUEUE_TRACKS, PreviousNext.EPISODE_SONGS ->
                        R.drawable.skip_next_fill1 to R.string.next
                    PreviousNext.SKIP_BACK_FORWARD -> R.drawable.forward_30_default to R.string.forward_30_seconds
                    PreviousNext.BACK_ONLY ->
                        if (windowRow?.showsGoLive == true) R.drawable.skip_next_default to R.string.go_live else null
                    PreviousNext.NONE -> null
                }
                @Composable
                fun SideButton(button: Pair<Int, Int>?, onClick: () -> Unit) {
                    Box(Modifier.size(PLAYER_BUTTON)) {
                        if (button != null) AccentIconButton(onClick, Modifier.fillMaxSize()) {
                            Icon(painterResource(button.first), stringResource(button.second))
                        }
                    }
                }
                @Composable
                fun MainButton(size: Dp) {
                    FilledIconButton(onClick = onMainAction, enabled = state.isControlEnabled, modifier = Modifier.size(size)) {
                        Icon(painterResource(controlIcon(state.control)), controlLabel(state.control), Modifier.size(size / 2))
                    }
                }
                // ADR 0048 item 39: route, Info, Library state, Boost heart.
                @Composable
                fun ItemButtons(transport: (@Composable () -> Unit)? = null) {
                    Row(Modifier.fillMaxWidth().then(dimmed), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                        AudioOutputButton()
                        PlayerInfoMenu(infoMenu, onInfoAction)
                        transport?.invoke()
                        PlayerLibraryState(libraryItem, itemTitle ?: track?.title ?: station, playBlock)
                        AutoBoostHeart(onBoost)
                    }
                    // The add of the Library state control gives its failure here, as a Search row does below the row.
                    Box(dimmed) { RowFailureText(libraryItem, 16.dp) }
                }
                if (layout.sideBySide) {
                    Row(Modifier.fillMaxSize().padding(horizontal = PLAYER_MARGIN),
                        Arrangement.spacedBy(PLAYER_MARGIN), Alignment.CenterVertically) {
                        Artwork()
                        Column(Modifier.weight(1f).verticalScroll(scrollState),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Texts()
                            Seek()
                            ItemButtons {
                                SideButton(leading, onPrevious)
                                MainButton(PLAYER_SMALL_MAIN_BUTTON)
                                SideButton(trailing, onNext)
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(scrollState).heightIn(min = maxHeight)
                        .padding(horizontal = PLAYER_MARGIN, vertical = PLAYER_GAP),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Artwork()
                        Box(Modifier.padding(top = PLAYER_GAP)) { Texts() }
                        Box(Modifier.padding(top = PLAYER_GAP)) { Seek() }
                        Row(Modifier.fillMaxWidth().padding(top = PLAYER_GAP).then(dimmed), Arrangement.SpaceEvenly,
                            Alignment.CenterVertically) {
                            SideButton(leading, onPrevious)
                            MainButton(PLAYER_MAIN_BUTTON)
                            SideButton(trailing, onNext)
                        }
                        Column(Modifier.padding(top = PLAYER_GAP)) { ItemButtons() }
                    }
                }
            }
        }
    }
    if (songsOpen && songs.rows.isNotEmpty()) EpisodeSongSheet(songs, { onSeek(SeekRequest(mediaId, it)) }) { songsOpen = false }
    if (fullScreen.open) {
        FullScreenVideo(video, videoController, state, source, duration, mediaId, onMainAction, onSeek, songs.marks) {
            savedFullScreen = fullScreen.closed()
        }
    }
}

private val PlayerTitleTextTop = HorizontalAlignmentLine(::minOf)

@Composable
private fun PlayerTrackTitle(
    title: String,
    style: TextStyle,
    maxLines: Int,
    accent: Boolean,
    hasArtistAction: Boolean,
    onClick: (() -> Unit)?,
) {
    val touch = when {
        // The touch area extends above the title. The text height sets the layout height.
        onClick != null -> Modifier.zIndex(1f).layout { measurable, constraints ->
            val target = measurable.measure(constraints.copy(minHeight = 0,
                maxHeight = maxOf(constraints.maxHeight, PLAYER_BUTTON.roundToPx())))
            val textTop = target[PlayerTitleTextTop]
            layout(target.width, target.height - textTop) { target.placeRelative(0, -textTop) }
        }.heightIn(min = PLAYER_BUTTON).widthIn(min = PLAYER_BUTTON).clickable(role = Role.Button, onClick = onClick)
        // The title receives taps where the artist touch area covers the title text.
        hasArtistAction -> Modifier.zIndex(1f)
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
        else -> Modifier
    }
    Box(touch, contentAlignment = Alignment.BottomCenter) {
        val textPosition = if (onClick == null) Modifier else Modifier.layout { measurable, constraints ->
            val text = measurable.measure(constraints)
            layout(text.width, text.height, mapOf(PlayerTitleTextTop to 0)) { text.placeRelative(0, 0) }
        }
        Text(title, textPosition, style = style, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PlayerTextLine(
    text: String,
    style: TextStyle,
    height: Dp,
    accent: Boolean,
    touchAlignment: Alignment.Vertical,
    onClick: (() -> Unit)?,
) {
    val color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val line = Modifier.height(height)
    val target = if (onClick == null) line else line
        .wrapContentHeight(touchAlignment, unbounded = true)
        .heightIn(min = PLAYER_BUTTON)
        .widthIn(min = PLAYER_BUTTON)
        .clickable(role = Role.Button, onClick = onClick)
    val textAlignment = if (touchAlignment == Alignment.Bottom) Alignment.BottomCenter else Alignment.TopCenter
    Box(target, contentAlignment = textAlignment) {
        Text(text, style = style, color = color, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
