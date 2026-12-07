package org.rainbrook.rainbrook

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.core.net.toUri
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import org.rainbrook.rainbrook.relay.Cancelable
import org.rainbrook.rainbrook.relay.EventStreamAdapter
import org.rainbrook.rainbrook.relay.ShownTrack
import org.rainbrook.rainbrook.relay.TrackDisplayModel
import uniffi.musicindex_ffi.RelayEventStreamClient
import uniffi.musicindex_ffi.RelayEventStreamConfig
import uniffi.musicindex_ffi.parseRelayEvent

/**
 * The Media3 session service that owns the player. The service keeps the playback on when the screen is locked,
 * and the media session gives the lock screen controls.
 */
class PlaybackService : MediaSessionService() {
    companion object {
        const val EXTRA_RELAY_TRACK = "org.rainbrook.rainbrook.RELAY_TRACK"
    }

    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var adapter: EventStreamAdapter? = null
    private var model: TrackDisplayModel? = null
    private var client: RelayEventStreamClient? = null
    private var serial: ExecutorService? = null
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            // Player.stop() keeps the play request and the media item, and sets STATE_IDLE.
            val active = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (active && player.playWhenReady && player.currentMediaItem != null) startRelay(player) else stopRelay()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        session = MediaSession.Builder(this, player).build()
        player.addListener(listener)
    }

    private fun startRelay(player: Player) {
        if (adapter != null) return
        val event = parseRelayEvent(Station.RELAY_ADDRESS)
        val display = TrackDisplayModel(
            event,
            bufferedAheadSeconds = { player.totalBufferedDuration / 1000.0 },
            schedule = { delay, action ->
                val runnable = Runnable { action() }
                handler.postDelayed(runnable, delay)
                Cancelable { handler.removeCallbacks(runnable) }
            },
            show = { track -> showTrack(player, track) },
        )
        val feed = RelayEventStreamClient(
            RelayEventStreamConfig(event.displayUrl, event.displayEventsUrl, "display", 0uL, emptyList(), 35u),
        )
        val queue = Executors.newSingleThreadExecutor()
        model = display
        client = feed
        serial = queue
        adapter = EventStreamAdapter(feed, listener = { update ->
            handler.post { if (model === display) display.update(update) }
        }, serial = queue).also { it.start() }
    }

    private fun stopRelay() {
        val stoppedAdapter = adapter ?: return
        val stoppedClient = checkNotNull(client)
        val queue = checkNotNull(serial)
        adapter = null
        model?.close()
        model = null
        client = null
        serial = null
        stoppedAdapter.stop()
        // Stop uses the serial queue. Close the binding after its last call.
        try {
            queue.execute { stoppedClient.close() }
        } catch (_: RejectedExecutionException) {
            // A terminal status closed the queue after its last binding call.
            stoppedClient.close()
        }
    }

    private fun showTrack(player: Player, track: ShownTrack?) {
        val item = player.currentMediaItem ?: return
        val metadata = MediaMetadata.Builder()
            .setTitle(track?.title ?: getString(R.string.station_name))
            .setArtist(track?.artist ?: getString(R.string.app_name))
        if (track != null) {
            track.artworkUrl?.let { metadata.setArtworkUri(it.toUri()) }
            metadata.setExtras(Bundle().apply { putBoolean(EXTRA_RELAY_TRACK, true) })
        }
        player.replaceMediaItem(
            player.currentMediaItemIndex,
            item.buildUpon().setMediaMetadata(metadata.build()).build(),
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.player?.removeListener(listener)
        stopRelay()
        handler.removeCallbacksAndMessages(null)
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
