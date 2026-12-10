package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.cover.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.rainbrook.rainbrook.PlaybackState
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.Station
import org.rainbrook.rainbrook.relay.ShownTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(station: Station, state: PlaybackState, track: ShownTrack?, onClose: () -> Unit, onMainAction: () -> Unit, stationSource: Boolean = true) {
    var height by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)
    val scrollState = rememberScrollState()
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
            TopAppBar(title = { Text(if (stationSource) station.name else track?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = {
                IconButton(onClick = onClose) { Icon(painterResource(R.drawable.keyboard_arrow_down_default), stringResource(R.string.close_player)) }
            })
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(when (state) {
                    PlaybackState.Stopped -> R.string.state_stopped
                    PlaybackState.Connecting -> R.string.state_connecting
                    PlaybackState.Playing -> R.string.state_playing
                    PlaybackState.Failed -> R.string.state_failed
                }), textAlign = TextAlign.Center)
                TrackArtwork(track?.cover, CoverUse.Playback)
                track?.let {
                    Text(it.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    it.artist?.let { artist -> Text(artist, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                Button(onClick = onMainAction, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Text(stringResource(if (state.stops) R.string.action_stop else R.string.action_play), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
