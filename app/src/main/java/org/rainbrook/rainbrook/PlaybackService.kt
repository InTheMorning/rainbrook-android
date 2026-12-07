package org.rainbrook.rainbrook

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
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
import uniffi.musicindex_ffi.RelayUpdate
import uniffi.musicindex_ffi.RelayEventStreamConfig
import uniffi.musicindex_ffi.decodeTrackDisplay
import uniffi.musicindex_ffi.icySyncCapacity
import uniffi.musicindex_ffi.parseRelayEvent

/**
 * The Media3 session service that owns the player. The service keeps the playback on when the screen is locked,
 * and the media session gives the lock screen controls.
 */
class PlaybackService : MediaSessionService() {
    companion object {
        /** The extras key that tells the screen that the metadata holds the lines of a track. */
        const val EXTRA_SHOWN_TRACK = "org.rainbrook.rainbrook.SHOWN_TRACK"
        private const val TAG = "Rainbrook"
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
            // Rainbrook ADR 0011 and ADR 0035: a pause keeps the player state, so it also keeps the ICY session.
            val active = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (active && player.currentMediaItem != null) startRelay(player) else stopRelay()
        }

        // The metadata renderer calls this at the play time of the group, on the main thread.
        @androidx.annotation.OptIn(UnstableApi::class)
        override fun onMetadata(metadata: Metadata) {
            val text = IcyMetadataReader.icyText(metadata) ?: return
            val frame = text.segmentFrame?.let { ", segment ${it.playId ?: "null"}" }.orEmpty()
            Log.i(TAG, "ICY: ${text.text}$frame")
            model?.icyText(text)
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
            show = { track ->
                Log.i(TAG, "Show: ${track?.artist} - ${track?.title}")
                showTrack(player, track)
            },
        )
        val feed = RelayEventStreamClient(
            RelayEventStreamConfig(event.displayUrl, event.displayEventsUrl, "display",
                // Rainbrook ADR 0018 and ADR 0030: the replay fills the ICY sync list on connect.
                icySyncCapacity().toULong(), emptyList(), 35u),
        )
        val queue = Executors.newSingleThreadExecutor()
        model = display
        client = feed
        serial = queue
        adapter = EventStreamAdapter(feed, listener = { update ->
            handler.post {
                if (model !== display) return@post
                logRelayState(update)
                display.update(update)
            }
        }, serial = queue).also { it.start() }
    }

    /** Writes each relay state to the log when it arrives, so that the log shows when the display changes. */
    private fun logRelayState(update: RelayUpdate) {
        val (kind, body) = when (update) {
            is RelayUpdate.Snapshot -> "snapshot" to update.value
            is RelayUpdate.Event -> "event" to update.value.data.toByteArray(Charsets.UTF_8)
            is RelayUpdate.Replay -> "replay" to update.value.data.toByteArray(Charsets.UTF_8)
            is RelayUpdate.Status -> return
        }
        val track = runCatching { decodeTrackDisplay(body) }.getOrNull()
        Log.i(TAG, "Relay $kind arrived: ${track?.artist} - ${track?.title}")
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
            // An empty artist, not null: Media3 fills a null field from the ID3 frames of the stream.
            .setArtist(if (track == null) getString(R.string.app_name) else track.artist.orEmpty())
        if (track != null) {
            track.artworkUrl?.let { metadata.setArtworkUri(it.toUri()) }
            metadata.setExtras(Bundle().apply { putBoolean(EXTRA_SHOWN_TRACK, true) })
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
