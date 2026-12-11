package org.rainbrook.rainbrook

import org.rainbrook.rainbrook.cover.*
import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.core.net.toUri
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import org.rainbrook.rainbrook.relay.EventStreamAdapter
import org.rainbrook.rainbrook.relay.ShownTrack
import uniffi.musicindex_ffi.DisplayEvent
import uniffi.musicindex_ffi.DisplaySession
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
        /** The HLS buffer of ADR 0020, the default of 30 seconds. The app has no HLS buffer setting. */
        private const val HLS_LIVE_OFFSET_MILLISECONDS = 30_000L
    }

    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var adapter: EventStreamAdapter? = null
    private var displaySession: DisplaySession? = null
    private val displayWaits = mutableSetOf<Runnable>()
    private var client: RelayEventStreamClient? = null
    private var serial: ExecutorService? = null
    /** The station of the running relay. */
    private var relayStation: Station? = null
    /** The reads of the master playlists, off the main thread (Rainbrook ADR 0006 is the example). */
    private val resolver: ExecutorService = Executors.newSingleThreadExecutor()
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            // Player.stop() keeps the play request and the media item, and sets STATE_IDLE.
            // Rainbrook ADR 0011 and ADR 0035: a pause keeps the player state, so it also keeps the ICY session.
            val active = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            val station = Station.byId(player.currentMediaItem?.mediaId)
            // A new station starts a new relay and a new ICY session (Rainbrook ADR 0017 and ADR 0011).
            if (station != relayStation) stopRelay()
            if (active && station != null) startRelay(player, station) else stopRelay()
        }

        // The metadata renderer calls this at the play time of the group, on the main thread.
        @androidx.annotation.OptIn(UnstableApi::class)
        override fun onMetadata(metadata: Metadata) {
            val text = IcyMetadataReader.icyText(metadata) ?: return
            val frame = text.segmentFrame?.let { ", segment ${it.playId ?: "null"}" }.orEmpty()
            Log.i(TAG, "ICY: ${text.text}$frame")
            val display = displaySession ?: return
            val player = session?.player ?: return
            updateDisplay(player, display, DisplayEvent.IcyText(text))
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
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
        val activity = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setBitmapLoader(CoverBitmapLoader(this))
            .setCallback(callback).setSessionActivity(activity).build()
        player.addListener(listener)
    }

    private val callback = object : MediaSession.Callback {
        // The controller sends the station ID as the media ID. The service resolves the stream of the station.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val result = SettableFuture.create<MutableList<MediaItem>>()
            resolver.execute {
                val resolved = mediaItems.map { item ->
                    val station = Station.byId(item.mediaId) ?: return@map (
                        (item.requestMetadata.mediaUri?.let { item.buildUpon().setUri(it).build() } ?: item) to null)
                    val text = MasterPlaylistReader.read(station.streamUrl)
                    val stream = StreamResolver.resolve(
                        station.streamUrl, text, StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH)
                    Log.i(TAG, "Stream of ${station.id}: ${stream.url}, maximum ${stream.maximumBitrate}")
                    playbackItem(item, stream) to stream
                }
                handler.post {
                    // ADR 0020 §Stream quality: a URL as it is gets the maximum of the quality.
                    resolved.firstNotNullOfOrNull { it.second }?.let { stream ->
                        mediaSession.player.trackSelectionParameters = mediaSession.player.trackSelectionParameters
                            .buildUpon()
                            .setMaxAudioBitrate(stream.maximumBitrate ?: Int.MAX_VALUE)
                            .build()
                    }
                    result.set(resolved.map { it.first }.toMutableList())
                }
            }
            return result
        }
    }

    /** Gives the media item that plays [stream]. */
    private fun playbackItem(item: MediaItem, stream: PlaybackStream): MediaItem {
        val builder = item.buildUpon().setUri(stream.url)
        if (stream.isHls) {
            builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
            // ADR 0020 §The HLS live offset: 30 seconds behind the live edge at the start. A playback speed of 1.0
            // stops the player from a move back to the offset after a stall.
            builder.setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(HLS_LIVE_OFFSET_MILLISECONDS)
                    .setMinPlaybackSpeed(1f)
                    .setMaxPlaybackSpeed(1f)
                    .build(),
            )
        }
        return builder.build()
    }

    private fun startRelay(player: Player, station: Station) {
        if (adapter != null) return
        val event = parseRelayEvent(station.relayAddress)
        val display = DisplaySession(event)
        val feed = RelayEventStreamClient(
            RelayEventStreamConfig(event.displayUrl, event.displayEventsUrl, "display",
                // Rainbrook ADR 0018 and ADR 0030: the replay fills the ICY sync list on connect.
                icySyncCapacity().toULong(), emptyList(), 35u),
        )
        val queue = Executors.newSingleThreadExecutor()
        displaySession = display
        client = feed
        relayStation = station
        serial = queue
        adapter = EventStreamAdapter(feed, listener = { update ->
            handler.post {
                if (displaySession !== display) return@post
                logRelayState(update)
                updateDisplay(player, display, DisplayEvent.Relay(update, player.totalBufferedDuration / 1000.0))
            }
        }, serial = queue).also { it.start() }
    }

    private fun updateDisplay(player: Player, display: DisplaySession, event: DisplayEvent) {
        val result = display.update(event)
        for (wait in result.waits) {
            val runnable = object : Runnable {
                override fun run() {
                    displayWaits.remove(this)
                    if (displaySession === display) {
                        updateDisplay(player, display, DisplayEvent.Fire(wait.id))
                    }
                }
            }
            displayWaits.add(runnable)
            handler.postDelayed(runnable, wait.milliseconds.toLong())
        }
        if (result.changed) {
            val track = display.view().shown?.let { shown ->
                ShownTrack(shown.artist, shown.title, shown.artworkUrl, CoverSource.Relay)
            }
            Log.i(TAG, "Show: ${track?.artist} - ${track?.title}")
            showTrack(player, track)
        }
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
        relayStation = null
        displayWaits.forEach { handler.removeCallbacks(it) }
        displayWaits.clear()
        displaySession?.close()
        displaySession = null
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
            .setTitle(track?.title ?: Station.byId(item.mediaId)?.name ?: getString(R.string.app_name))
            // An empty artist, not null: Media3 fills a null field from the ID3 frames of the stream.
            .setArtist(if (track == null) getString(R.string.app_name) else track.artist.orEmpty())
        if (track != null) {
            track.artworkUrl?.let { metadata.setArtworkUri(it.toUri()) }
            metadata.setExtras(coverExtras(track.coverSource))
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
        resolver.shutdownNow()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
