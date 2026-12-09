package org.rainbrook.rainbrook

import android.content.ComponentName
import android.os.Bundle
import androidx.core.net.toUri
import org.rainbrook.rainbrook.page.PageQueue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import org.rainbrook.rainbrook.relay.ShownTrack
import org.rainbrook.rainbrook.ui.AppFrame
import org.rainbrook.rainbrook.ui.RainbrookTheme

/** The activity controls the player of [PlaybackService] through a Media3 controller. */
class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var state by mutableStateOf(PlaybackState.Stopped)
    private var track by mutableStateOf<ShownTrack?>(null)
    private var station by mutableStateOf(Station.all.first())
    private var sourceLoaded by mutableStateOf(false)
    private var stationSource by mutableStateOf(true)
    private var playerRequest by mutableStateOf(false)

    companion object { const val OPEN_PLAYER = "org.rainbrook.rainbrook.OPEN_PLAYER" }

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
        // After the end of the process, the system sends the old intent again. Do not open the player again.
        if (savedInstanceState == null) readPlayerIntent(intent)
        setContent {
            RainbrookTheme {
                AppFrame(
                    station = station,
                    state = state,
                    track = track,
                    sourceLoaded = sourceLoaded,
                    stationSource = stationSource,
                    playerRequest = playerRequest,
                    onPlayerRequestHandled = { playerRequest = false },
                    onStation = ::onStation,
                    onMainAction = ::onMainAction,
                    onPlayQueue = ::playQueue,
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readPlayerIntent(intent)
    }

    private fun readPlayerIntent(intent: android.content.Intent) {
        if (intent.getBooleanExtra(OPEN_PLAYER, false)) {
            playerRequest = true
            intent.removeExtra(OPEN_PLAYER)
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
        sourceLoaded = player.currentMediaItem != null
        stationSource = !sourceLoaded || Station.byId(player.currentMediaItem?.mediaId) != null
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
        if (Station.byId(controller?.currentMediaItem?.mediaId) == selected && state.stops) return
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
        if (player.currentMediaItem != null && Station.byId(player.currentMediaItem?.mediaId) == null) {
            player.prepare()
            player.play()
        } else play(station)
    }

    private fun playQueue(queue: PageQueue) {
        val player = controller ?: return
        val items = queue.items.map { item ->
            MediaItem.Builder()
                .setMediaId("track:" + item.feedGuid + "/" + item.trackGuid)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(item.audioUrl.toUri()).build())
                .setMediaMetadata(MediaMetadata.Builder()
                    .setTitle(item.title)
                    .setArtist(item.artist.orEmpty())
                    .setArtworkUri(item.imageUrl?.toUri())
                    .setExtras(Bundle().apply { putBoolean(PlaybackService.EXTRA_SHOWN_TRACK, true) })
                    .build())
                .build()
        }
        player.setMediaItems(items, queue.start, 0)
        player.prepare()
        player.play()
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
