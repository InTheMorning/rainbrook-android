package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import uniffi.musicindex_ffi.InfoMenuAction
import uniffi.musicindex_ffi.InfoMenuState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import uniffi.musicindex_ffi.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.SliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.media3.session.MediaController
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.rainbrook.rainbrook.player.PlayingSource
import org.rainbrook.rainbrook.relay.ShownTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(station: String, state: PlayerScreenView, track: ShownTrack?, onClose: () -> Unit, onMainAction: () -> Unit, stationSource: Boolean = true,
    source: TransportSource, duration: Double?, mediaId: String?, onSeek: (Double) -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit,
    hasCurrent: Boolean, onUpNext: () -> Unit, onBoost: () -> Unit = {},
    infoMenu: InfoMenuState = InfoMenuState(emptyList(), false), onInfoAction: (InfoMenuAction) -> Unit = {},
    libraryItem: org.rainbrook.rainbrook.library.LibraryItem.Track? = null,
    contextTitle: String? = null,
    liveItem: LiveTabRow? = null,
    showLiveDot: Boolean = false,
    video: PlayerVideoState? = null,
    videoController: MediaController? = null,
    playingSource: PlayingSource? = null,
    onSelectSource: (Any, SourceEntry) -> Unit = { _, _ -> },
) {
    var fullScreen by rememberSaveable { mutableStateOf(false) }
    val showsFullScreen = fullScreen && video?.hasPictureTrack != false
    LaunchedEffect(video?.hasPictureTrack) {
        if (video?.hasPictureTrack == false) fullScreen = false
    }
    var height by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)
    val scrollState = rememberScrollState()
    val appName = stringResource(R.string.app_name)
    val name = remember(liveItem, contextTitle, stationSource, station, appName) {
        sourceName(liveItem, contextTitle?.takeIf { !stationSource && it.isNotBlank() },
            station.takeIf { stationSource }, if (stationSource) station else appName)
    }
    Surface(Modifier.fillMaxSize().onSizeChanged { height = it.height }.pointerInput(height) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dragging = false
            var eligible = scrollState.value == 0
            var distance = 0f
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val offset = change.position - down.position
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
    }) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            TopAppBar(title = {
                Column {
                    Text(name.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    name.subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }, navigationIcon = {
                IconButton(onClick = onClose) { Icon(painterResource(R.drawable.keyboard_arrow_down_default), stringResource(R.string.close_player)) }
            }, actions = {
                if (hasCurrent) IconButton(onClick = onUpNext) {
                    Icon(painterResource(R.drawable.queue_music_default), stringResource(R.string.up_next))
                }
            })
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val artworkSize = (maxHeight - 16.dp).coerceIn(0.dp, 240.dp)
                val compact = maxHeight < 480.dp
                LaunchedEffect(compact) {
                    if (compact) scrollState.scrollTo(0)
                }
                @Composable
                fun Artwork(size: Dp) {
                    PlayerArtwork(track?.cover, size, video.takeUnless { showsFullScreen }, videoController) {
                        fullScreen = true
                    }
                }
                @Composable
                fun Controls() {
                    if (showLiveDot) Row(
                        Modifier.semantics(mergeDescendants = true) {},
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveDot()
                        Text(stringResource(R.string.live_now), style = MaterialTheme.typography.bodySmall)
                    }
                    state.status?.let { Text(it, Modifier.politeLiveRegion(), textAlign = TextAlign.Center) }
                    val current = playingSource?.takeIf { it.mediaId == mediaId }
                    val language = stringResource(R.string.language_tag)
                    val selection = remember(current, language) { current?.selection(language) }
                    val showSourceLine = selection?.showsControl == true
                    val title = track?.takeUnless {
                        !showSourceLine && stationSource && liveItem == null && it.artist == null && it.title == station
                    }?.title ?: name.title.takeIf { showSourceLine }
                    if (title != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                        track?.artist?.let { artist ->
                            Spacer(Modifier.height(if (compact) 4.dp else 24.dp))
                            Text(artist, textAlign = TextAlign.Center, maxLines = if (compact) 1 else 2,
                                overflow = TextOverflow.Ellipsis)
                        }
                        if (current != null && selection != null) key(current.play) {
                            PlayerSourceLine(selection) { onSelectSource(current.play, it) }
                        }
                    }
                    var draft by remember(mediaId) { mutableStateOf<Float?>(null) }
                    val seekRow = state.seekRow
                    val windowRow = state.windowRow
                    if (transportSeekRange(source) == SeekRange.ITEM || transportHasWindow(source)) {
                        val start = windowRow?.start?.toFloat() ?: 0f
                        val end = windowRow?.latestPosition?.toFloat() ?: duration?.toFloat() ?: 0f
                        val position = windowRow?.barPosition?.toFloat() ?: ((seekRow?.fraction ?: 0.0) * (duration ?: 0.0)).toFloat()
                        val spoken = seekRow?.spokenValue ?: windowRow?.spokenBehindLive.orEmpty()
                        val positionLabel = stringResource(R.string.position)
                        Column(Modifier.fillMaxWidth()) {
                            if ((seekRow != null || windowRow != null) && end > start) {
                                val slider = remember(start, end) {
                                    SliderState((draft ?: position).coerceIn(start, end), trackRange = start..end)
                                }
                                SideEffect { slider.value = (draft ?: position).coerceIn(start, end) }
                                Slider(state = slider,
                                    onValueChange = {
                                        draft = it
                                        slider.value = it
                                    },
                                    onValueChangeFinished = {
                                        draft?.let { onSeek(it.toDouble()) }
                                        draft = null
                                    },
                                    track = { SliderDefaults.Track(sliderState = it, drawStopIndicator = null) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).semantics {
                                        contentDescription = positionLabel
                                        if (spoken.isNotEmpty()) stateDescription = spoken
                                    })
                            } else Spacer(Modifier.height(48.dp))
                            if (seekRow != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(seekRow.elapsed)
                                Text(seekRow.remaining)
                            } else Text(windowRow?.behindLive ?: " ")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        val sideControls = transportPreviousNext(source)
                        val leading = when (sideControls) {
                            PreviousNext.QUEUE_TRACKS -> R.drawable.skip_previous_fill1 to R.string.previous
                            PreviousNext.SKIP_BACK_FORWARD -> R.drawable.replay_default to R.string.back_15_seconds
                            PreviousNext.BACK_ONLY ->
                                if (windowRow != null) R.drawable.replay_default to R.string.back_15_seconds else null
                            PreviousNext.EPISODE_SONGS, PreviousNext.NONE -> null
                        }
                        val trailing = when (sideControls) {
                            PreviousNext.QUEUE_TRACKS -> R.drawable.skip_next_fill1 to R.string.next
                            PreviousNext.SKIP_BACK_FORWARD -> R.drawable.forward_30_default to R.string.forward_30_seconds
                            PreviousNext.BACK_ONLY ->
                                if (windowRow?.showsGoLive == true) R.drawable.skip_next_default to R.string.go_live else null
                            PreviousNext.EPISODE_SONGS, PreviousNext.NONE -> null
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (leading != null) IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                                Icon(painterResource(leading.first), stringResource(leading.second))
                            }
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            FilledIconButton(onClick = onMainAction, enabled = state.isControlEnabled, modifier = Modifier.size(80.dp)) {
                                Icon(painterResource(controlIcon(state.control)), controlLabel(state.control), Modifier.size(40.dp))
                            }
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (trailing != null) IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                                Icon(painterResource(trailing.first), stringResource(trailing.second))
                            }
                        }
                    }
                    // ADR 0048 item 39: route, Info, Library state, Boost heart.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        AudioOutputButton()
                        PlayerInfoMenu(infoMenu, onInfoAction)
                        PlayerLibraryState(libraryItem)
                        AutoBoostHeart(onBoost)
                    }
                    // The add of the Library state control gives its failure here, as a Search row does below the row.
                    RowFailureText(libraryItem, 16.dp)
                }
                if (compact) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Artwork(artworkSize)
                        Column(Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Controls()
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Artwork(240.dp)
                        Controls()
                    }
                }
            }
        }
    }
    if (showsFullScreen) FullScreenVideo(video, videoController) { fullScreen = false }
}
