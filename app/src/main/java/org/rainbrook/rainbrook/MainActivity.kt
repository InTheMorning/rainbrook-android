package org.rainbrook.rainbrook

import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.core.net.toUri
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.rainbrook.rainbrook.relay.ShownTrack

/** The one screen of the app. It controls the player of [PlaybackService] through a Media3 controller. */
class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var state by mutableStateOf(PlaybackState.Stopped)
    private var track by mutableStateOf<ShownTrack?>(null)
    private var station by mutableStateOf(Station.all.first())
    private val debugLine by lazy { ValueProbe.line() }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            update(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            state = PlaybackState.Failed
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RainbrookTheme {
                PlayerScreen(
                    station = station,
                    state = state,
                    track = track,
                    debugLine = debugLine,
                    onStation = ::onStation,
                    onMainAction = ::onMainAction,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (future.isCancelled) return@addListener
            val connected = runCatching { future.get() }.getOrElse {
                state = PlaybackState.Failed
                return@addListener
            }
            controller = connected
            connected.addListener(listener)
            update(connected)
        }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        controller?.removeListener(listener)
        controller = null
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        super.onStop()
    }

    private fun update(player: Player) {
        Station.byId(player.currentMediaItem?.mediaId)?.let { station = it }
        state = PlaybackState.of(player.playbackState, player.playWhenReady, player.playerError != null)
        val metadata = player.mediaMetadata
        track = if (metadata.extras?.getBoolean(PlaybackService.EXTRA_SHOWN_TRACK) == true) {
            ShownTrack(
                metadata.artist?.toString()?.ifEmpty { null },
                metadata.title?.toString().orEmpty(),
                metadata.artworkUri?.toString(),
            )
        } else null
    }

    /** Rainbrook ADR 0017: a tap on a station selects it and starts its playback. */
    private fun onStation(selected: Station) {
        if (selected == station && state.stops) return
        station = selected
        play(selected)
    }

    private fun onMainAction() {
        val player = controller ?: return
        if (state.stops) {
            player.stop()
            player.clearMediaItems()
            return
        }
        play(station)
    }

    private fun play(station: Station) {
        val player = controller ?: return
        // The service resolves the stream from the media ID (PlaybackService.onAddMediaItems).
        val item = MediaItem.Builder()
            .setMediaId(station.id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist(getString(R.string.app_name))
                    .build(),
            )
            .build()
        player.setMediaItem(item)
        player.prepare()
        player.play()
    }
}

@Composable
private fun RainbrookTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
fun PlayerScreen(
    station: Station,
    state: PlaybackState,
    track: ShownTrack?,
    debugLine: String,
    onStation: (Station) -> Unit,
    onMainAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            Station.all.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = item == station,
                    onClick = { onStation(item) },
                    shape = SegmentedButtonDefaults.itemShape(index, Station.all.size),
                ) {
                    Text(text = item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text(text = station.name, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(
            text = stringResource(
                when (state) {
                    PlaybackState.Stopped -> R.string.state_stopped
                    PlaybackState.Connecting -> R.string.state_connecting
                    PlaybackState.Playing -> R.string.state_playing
                    PlaybackState.Failed -> R.string.state_failed
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (track != null) {
            TrackArtwork(track.artworkUrl)
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            track.artist?.let { artist ->
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Button(
            onClick = onMainAction,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            Text(
                text = stringResource(if (state.stops) R.string.action_stop else R.string.action_play),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        // The result of one call of the musicindex-ffi binding (ValueProbe).
        Text(
            text = debugLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TrackArtwork(url: String?) {
    val context = LocalContext.current
    val loader = remember(context) { DataSourceBitmapLoader.Builder(context).build() }
    val bitmap by produceState<Bitmap?>(null, url, loader) {
        value = null
        if (url == null) return@produceState
        val future = runCatching { loader.loadBitmap(url.toUri()) }.getOrNull() ?: return@produceState
        value = suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { future.cancel(true) }
            future.addListener({
                continuation.resume(runCatching { future.get() }.getOrNull())
            }, MoreExecutors.directExecutor())
        }
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.widthIn(max = 240.dp).fillMaxWidth().aspectRatio(1f),
        )
    }
}

@Preview
@Composable
private fun PlayerScreenPreview() {
    RainbrookTheme {
        PlayerScreen(
            station = Station.all.first(),
            state = PlaybackState.Playing,
            track = ShownTrack("Miles Davis", "Pharaoh's Dance", null),
            debugLine = "95000 50000 | 812250 42750",
            onStation = {},
            onMainAction = {},
        )
    }
}
