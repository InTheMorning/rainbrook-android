@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import org.rainbrook.rainbrook.cover.*
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.media.MediaPlayer
import android.net.Network
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import org.rainbrook.rainbrook.boost.*
import android.os.SystemClock
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.hls.HlsManifest
import org.rainbrook.rainbrook.player.*
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*
import java.util.Locale
import java.util.UUID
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
import org.rainbrook.rainbrook.relay.SocketIoAdapter
import org.rainbrook.rainbrook.relay.LiveValueSource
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
        const val TARGET_DURATION = "org.rainbrook.rainbrook.TARGET_DURATION"
        const val LIMIT_RELEASED = "org.rainbrook.rainbrook.LIMIT_RELEASED"
        const val LIMIT_MESSAGE = "org.rainbrook.rainbrook.LIMIT_MESSAGE"
        private const val TAG = "Rainbrook"
        /** The HLS buffer of ADR 0020, the default of 30 seconds. The app has no HLS buffer setting. */
        private const val HLS_LIVE_OFFSET_MILLISECONDS = 30_000L
    }

    private lateinit var engine: ExoPlayer
    private lateinit var driver: LimitsDriver
    private lateinit var queueSettings: QueueSettingsStore
    private lateinit var preferences: SharedPreferences
    private var chime: MediaPlayer? = null
    private var chimeAllowed = false
    @Volatile private var networkPathSatisfied = false
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            networkPathSatisfied = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        override fun onLost(network: Network) { networkPathSatisfied = false }
    }
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == QueueSettingsStore.CHIME_KEY) handler.post { updateChime() }
    }
    @Volatile private var playedPhase = false
    private var driverAction = false
    private var limitStopPending = false
    private var limitPausePending = false
    private var limitsMediaId: String? = null
    private var released = false
    private var limitMessage: String? = null
    private var dropping = false
    private var loadedQueueId: String? = null
    private var changingItem = false
    private val playTick = PlayTickGate(
        isPlaying = { engine.isPlaying },
        post = { handler.postDelayed(it, 1000) },
        remove = { handler.removeCallbacks(it) },
        changed = ::playingChanged,
        tick = {
            if (engine.currentMediaItem?.mediaId?.startsWith("queue:") == true) {
                demand(OnDemandEvent.Played(engine.currentPosition / 1000.0))
            }
            boost.refresh()
            armBoostWait()
        },
    )

    private val boost get() = PlaybackCenter.autoBoost
    private var valueAdapter: EventStreamAdapter? = null
    private var valueClient: RelayEventStreamClient? = null
    private var valueSerial: ExecutorService? = null
    private var boostWait: Runnable? = null
    private var socketKeys = SocketIoSongKeys()
    private var lastSocketTrack: RelayTrackDisplay? = null
    private var pendingBoostText: String? = null
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var adapter: EventStreamAdapter? = null
    private var socketAdapter: SocketIoAdapter? = null
    private var socketClient: RelaySocketIoEventClient? = null
    private var source: LiveSource? = null
    private var sourceEvent: RelayEvent? = null
    private var socketTrack: RelayTrackDisplay? = null
    private var lastIcyText: String? = null
    private var displaySession: DisplaySession? = null
    private val displayWaits = mutableSetOf<Runnable>()
    private var client: RelayEventStreamClient? = null
    private var serial: ExecutorService? = null
    /** The station of the running relay. */
    private var relayStation: List<String?>? = null
    /** The reads of the master playlists, off the main thread (Rainbrook ADR 0006 is the example). */
    private val resolver: ExecutorService = Executors.newSingleThreadExecutor()
    private val liveValueExecutor: ExecutorService = Executors.newCachedThreadPool()
    private val liveValues = LiveValueSource(liveValueExecutor)
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val fromLimit = driverAction || (!playWhenReady && limitPausePending)
            if (!playWhenReady) limitPausePending = false
            if (!fromLimit) {
                if (playWhenReady) {
                    clearLimitsExtras()
                    dropping = false
                    driver.play()
                } else if (engine.currentMediaItem != null) {
                    dropping = false
                    driver.pause()
                }
            }
            if (engine.currentMediaItem != null) PlaybackCenter.log(if (playWhenReady) "Resume" else "Pause")
            if (playWhenReady) saveLastSource(engine.currentMediaItem)
            if (!playWhenReady) saveResume()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                playedPhase = true
                if (dropping) {
                    dropping = false
                    driver.dropEnd()
                }
            }
            playTick.playingChanged(isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_BUFFERING && engine.playWhenReady && playedPhase) {
                dropping = true
                driver.dropStart()
            }
            if (playbackState == Player.STATE_IDLE) {
                val fromLimit = driverAction || limitStopPending
                limitStopPending = false
                if (engine.playbackState == Player.STATE_IDLE) {
                    playedPhase = false
                    dropping = false
                    if (!fromLimit && engine.playerError == null) {
                        driver.stop()
                        clearLimitsExtras()
                    }
                }
            }
            val text = when (playbackState) {
                Player.STATE_BUFFERING -> "buffering"
                Player.STATE_READY -> "ready"
                Player.STATE_ENDED -> "ended"
                else -> "idle"
            }
            PlaybackCenter.log("Status change: $text")
            if (playbackState == Player.STATE_IDLE) saveResume()
            if (playbackState == Player.STATE_ENDED) {
                PlaybackCenter.log("Item end")
                if (loadedQueueId != null) {
                    demand(OnDemandEvent.Leave(true))
                    nextQueue()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (playedPhase && error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                engine.seekToDefaultPosition()
                engine.prepare()
                return
            }
            playedPhase = false
            dropping = false
            driver.stop()
            boost.sessionEnded()
            PlaybackCenter.log("Item failed: ${error.errorCodeName}")
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (oldPosition.mediaItem?.mediaId != newPosition.mediaItem?.mediaId) {
                if (oldPosition.mediaItem?.mediaId == "queue:" + PlaybackCenter.queue.value.current?.id) {
                    PlaybackCenter.queue(QueueEvent.SetResumeSeconds(oldPosition.positionMs / 1000.0))
                }
            }
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                driver.seek()
                val seconds = newPosition.positionMs / 1000.0
                demand(OnDemandEvent.Seek(seconds))
                if (transportSource(engine) == TransportSource.HLS_STATION) {
                    boost.positionJumped()
                    armBoostWait()
                    hlsWindow(engine, targetDuration())?.use { window ->
                        PlaybackCenter.log(String.format(Locale.US, "Seek: %.1f s behind live", window.distanceBehind(seconds)))
                    }
                }
                saveResume()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem?.mediaId != limitsMediaId) {
                limitsMediaId = mediaItem?.mediaId
                playedPhase = engine.isPlaying
                dropping = false
                driver.sourceChange()
                clearLimitsExtras()
            }
            val nextId = mediaItem?.mediaId?.takeIf { it.startsWith("queue:") }
            if (nextId != null) boost.selectedTrack(null, false)
            if (nextId != loadedQueueId) {
                demand(OnDemandEvent.Leave(false))
                loadedQueueId = nextId
                if (engine.isPlaying) startDemand()
            }
            boost.playingSource(playingShowSource(mediaItem))
            PlaybackCenter.log("New item: ${mediaItem?.mediaId.orEmpty()}")
            if (engine.playWhenReady) saveLastSource(mediaItem)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            publishTargetDuration()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            // Player.stop() keeps the play request and the media item, and sets STATE_IDLE.
            // Rainbrook ADR 0011 and ADR 0035: a pause keeps the player state, so it also keeps the ICY session.
            updateChime()
            val active = relayActive(player)
            val station = player.currentMediaItem?.takeIf(::isStationItem)
            // A new station starts a new relay and a new ICY session (Rainbrook ADR 0017 and ADR 0011).
            if (station?.let(::stationKey) != relayStation) stopRelay()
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
            lastIcyText = text.text
            updateDisplay(player, display, DisplayEvent.IcyText(text))
            when (source) {
                LiveSource.RELAY -> boost.icyText(text.text, display.view().relayTrack)
                LiveSource.SOCKET_IO -> Unit
                null -> pendingBoostText = text.text
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        PlaybackCenter.initialize(this)
        StationsModel.initialize(this)
        queueSettings = QueueSettingsStore(this)
        preferences = getSharedPreferences("rainbrook", MODE_PRIVATE)
        preferences.registerOnSharedPreferenceChangeListener(settingsListener)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
        driver = LimitsDriver(
            now = { SystemClock.elapsedRealtime() / 1000.0 },
            post = { task, delay -> handler.postDelayed(task, delay) },
            remove = { handler.removeCallbacks(it) },
            release = { stopAtLimit(true, null) },
            fail = { stopAtLimit(false, it) },
            pathSatisfied = { networkPathSatisfied },
            onChimeAllowed = { chimeAllowed = it; updateChime() },
        )
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this)
                .setLoadErrorHandlingPolicy(DropRetryPolicy { playedPhase }))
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
        engine = player
        val activity = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, QueuePlayer(player, ::nextQueue, ::previousQueue, ::beforePlay))
            .setBitmapLoader(CoverBitmapLoader(this))
            .setCallback(callback).setSessionActivity(activity).build()
        player.addListener(listener)
        // The stored last source decides what the mini player shows. Playback does not start (Rainbrook ADR 0034 §Persistence).
        val saved = PlaybackCenter.queue.value
        val stations = StationsModel.shared.views.value.rows
        val showQueueItem = { saved.current?.let { player.setMediaItem(queueMediaItem(it, org.rainbrook.rainbrook.download.DownloadCenter.get(this).source(it)), (saved.resumeSeconds * 1000).toLong()) } }
        when (val shown = launchShownFor(PlaybackCenter.lastSource, stations, null, saved.current != null)) {
            is LaunchShown.Station -> stations.find { it.id == shown.id }?.let { player.setMediaItem(launchStationItem(it)) }
            LaunchShown.QueueItem -> showQueueItem()
            // The queue item shows while the activity waits for the first read of the Live tab.
            LaunchShown.WaitForLive -> { showQueueItem(); PlaybackCenter.waitsForLive = true }
            is LaunchShown.LiveItem, LaunchShown.Nothing -> Unit
        }
    }

    private fun beforePlay() {
        driver.time()
        seekAfterLimitRelease(engine, released)
    }

    private fun updateChime() {
        val shouldPlay = chimeShouldPlay(playbackState(engine), queueSettings.chimeWhileConnecting(),
            if (playedPhase) chimeAllowed else null)
        if (shouldPlay && chime == null) {
            chime = MediaPlayer.create(this, R.raw.chime,
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build(), 0)?.apply {
                isLooping = true
                start()
            }
        } else if (!shouldPlay) stopChime()
    }

    private fun stopChime() {
        chime?.stop()
        chime?.release()
        chime = null
    }

    private fun playingChanged(isPlaying: Boolean) {
        boost.clock.playing(isPlaying)
        boost.refresh()
        armBoostWait()
        if (isPlaying) startDemand() else {
            if (loadedQueueId != null) demand(OnDemandEvent.Played(engine.currentPosition / 1000.0))
            demand(OnDemandEvent.Pause)
            saveResume()
        }
    }

    private fun targetDuration(): Double =
        (engine.currentManifest as? HlsManifest)?.mediaPlaylist?.targetDurationUs?.div(1_000_000.0) ?: 0.0

    private fun publishTargetDuration() = publishSessionExtras()

    private fun publishSessionExtras() {
        session?.setSessionExtras(Bundle().apply {
            putDouble(TARGET_DURATION, targetDuration())
            putBoolean(LIMIT_RELEASED, released)
            limitMessage?.let { putString(LIMIT_MESSAGE, it) }
        })
    }

    private fun clearLimitsExtras() {
        released = false
        limitMessage = null
        publishSessionExtras()
    }

    private fun stopAtLimit(release: Boolean, message: String?) {
        playedPhase = false
        dropping = false
        driverAction = true
        limitStopPending = engine.playbackState != Player.STATE_IDLE
        limitPausePending = engine.playWhenReady
        try {
            engine.stop()
            // Play then sends onPlayWhenReadyChanged.
            engine.pause()
        } finally {
            driverAction = false
        }
        released = release
        limitMessage = message
        publishSessionExtras()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        driver.time()
        return super.onStartCommand(intent, flags, startId)
    }

    /** The last source is the source that the listener started, so an item that shows at the start does not change it. */
    private fun saveLastSource(item: MediaItem?) {
        lastSourceOf(item?.mediaId, isStationItem(item))?.let(PlaybackCenter::setLastSource)
    }

    private fun saveResume() {
        if (changingItem) return
        if (engine.currentMediaItem?.mediaId == "queue:" + PlaybackCenter.queue.value.current?.id) {
            PlaybackCenter.queue(QueueEvent.SetResumeSeconds(engine.currentPosition / 1000.0))
        }
    }

    private fun demand(event: OnDemandEvent) {
        val result = PlaybackCenter.plays.update(event)
        if (result is OnDemandResult.Left) {
            PlaybackCenter.log(String.format(Locale.US, "Play end: played %.1f s of %.1f s",
                result.moment.playedSeconds, result.moment.durationSeconds ?: 0.0))
        }
    }

    private fun startDemand() {
        val item = PlaybackCenter.queue.value.current ?: return
        if (engine.currentMediaItem?.mediaId != "queue:" + item.id) return
        demand(OnDemandEvent.Start(item.id, UUID.randomUUID().toString(),
            engine.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0) ?: item.durationSeconds,
            engine.currentPosition / 1000.0))
    }

    private fun nextQueue() {
        if (transportPreviousNext(transportSource(engine)) != PreviousNext.QUEUE_TRACKS) return
        applyQueue(PlaybackCenter.queue(QueueEvent.Next(PlaybackCenter.endAction.value, true)))
    }

    private fun previousQueue() {
        if (transportPreviousNext(transportSource(engine)) != PreviousNext.QUEUE_TRACKS) return
        applyQueue(PlaybackCenter.queue(QueueEvent.Previous(engine.currentPosition / 1000.0)))
    }

    private fun applyQueue(result: QueueResult) {
        when (result) {
            is QueueResult.Play -> {
                demand(OnDemandEvent.Leave(false))
                changingItem = true
                engine.setMediaItem(queueMediaItem(result.item, org.rainbrook.rainbrook.download.DownloadCenter.get(this).source(result.item)),
                    (PlaybackCenter.queue.value.resumeSeconds * 1000).toLong())
                changingItem = false
                engine.prepare()
                engine.play()
            }
            QueueResult.Restart -> engine.seekTo(0)
            QueueResult.PlayStation -> {
                saveResume()
                demand(OnDemandEvent.Leave(false))
                playStation()
            }
            QueueResult.EndOfQueue -> {
                demand(OnDemandEvent.Leave(false))
                saveResume()
                engine.stop()
            }
            else -> Unit
        }
    }

    private fun playStation() {
        val selected = StationsModel.shared.selected ?: return
        StationsModel.shared.play(selected.id, { play ->
            val item = stationMediaItem(play, StationsModel.shared.views.value.rows.find { it.id == play.id }?.name.orEmpty())
            val url = play.streams.first()
            resolver.execute {
                val stream = StreamResolver.resolve(url, MasterPlaylistReader.read(url),
                    StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH)
                handler.post {
                    engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
                        .setMaxAudioBitrate(stream.maximumBitrate ?: Int.MAX_VALUE).build()
                    engine.setMediaItem(playbackItem(item, stream))
                    engine.prepare()
                    engine.play()
                }
            }
        })
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            driver.time()
            return super.onConnect(session, controller)
        }

        // The controller sends the station ID as the media ID. The service resolves the stream of the station.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val result = SettableFuture.create<MutableList<MediaItem>>()
            resolver.execute {
                val resolved = mediaItems.map { item ->
                    if (!isStationItem(item)) return@map (
                        (item.requestMetadata.mediaUri?.let { item.buildUpon().setUri(it).build() } ?: item) to null)
                    val url = (item.localConfiguration?.uri ?: item.requestMetadata.mediaUri).toString()
                    val text = MasterPlaylistReader.read(url)
                    val stream = StreamResolver.resolve(
                        url, text, StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH)
                    Log.i(TAG, "Stream of ${item.mediaId}: ${stream.url}, maximum ${stream.maximumBitrate}")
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

    private fun stationKey(item: MediaItem): List<String?> = listOf(item.mediaId,
        item.requestMetadata.mediaUri?.toString(), item.mediaMetadata.extras?.getString(TRACK_INFO)) +
        stationLiveValues(item).flatMap { listOf(it.uri, it.protocol) }

    private fun startRelay(player: Player, station: MediaItem) {
        if (displaySession != null) return
        val values = stationLiveValues(station)
        val event = if (values.isEmpty()) stationRelayEvent(station) else null
        val display = DisplaySession(event)
        displaySession = display
        relayStation = stationKey(station)
        if (values.isNotEmpty()) {
            liveValues.executor.execute {
                val value = liveValues.resolve(values)
                handler.post {
                    if (displaySession !== display) return@post
                    updateDisplay(player, display, DisplayEvent.EventChanged(value?.event))
                    value?.let { selectSource(player, display, it.event, it.source) }
                }
            }
        } else if (event != null) {
            selectSource(player, display, event, null)
        }
    }

    private fun selectSource(player: Player, display: DisplaySession, event: RelayEvent, selected: LiveSource?) {
        if (selected == null && event.form == RelayEventForm.EVENT_QUERY) {
            liveValues.executor.execute {
                val choice = liveValues.decide(event)
                handler.post {
                    if (displaySession === display) startSource(player, display, event, choice)
                }
            }
        } else {
            startSource(player, display, event, selected ?: LiveSource.RELAY)
        }
    }

    private fun startSource(player: Player, display: DisplaySession, event: RelayEvent, selected: LiveSource) {
        source = selected
        sourceEvent = event
        if (selected == LiveSource.RELAY) pendingBoostText?.let { boost.icyText(it, display.view().relayTrack) }
        pendingBoostText = null
        if (selected == LiveSource.SOCKET_IO) {
            showSocketTrack(player, display)
            val socket = try {
                RelaySocketIoEventClient(RelaySocketIoConfig(event.socketIoPollingUrl, "/event", "remoteValue"))
            } catch (_: RelayException) {
                return
            }
            val queue = Executors.newSingleThreadExecutor()
            socketClient = socket
            serial = queue
            socketAdapter = SocketIoAdapter(socket, listener = { update ->
                handler.post {
                    if (displaySession !== display) return@post
                    when (update) {
                        is RelayUpdate.Event -> {
                            val body = update.value.data.toByteArray(Charsets.UTF_8)
                            val track = remoteValueTrack(body)
                            if (track != null) {
                                if (track == lastSocketTrack) {
                                    socketKeys.repeatedState()
                                } else {
                                    val settings = BoostSettingsStore(this@PlaybackService)
                                    val key = relaySongKey(track, relayBlockType(body) ?: RelayBlockType.OTHER,
                                        RelayBlockSelection(settings.music, settings.chapter, settings.podcast, settings.other))
                                    boost.socketKey(socketKeys.key(key), track)
                                    lastSocketTrack = track
                                }
                                decodeBoostValue(update)?.let { boost.payload(it) }
                                socketTrack = track
                                boost.selectedTrack(track, false)
                                showSocketTrack(player, display)
                            } else decodeBoostValue(update)?.let { boost.payload(it) }
                        }
                        is RelayUpdate.Status -> { socketKeys.status(update.value); Log.i(TAG, "Socket.IO client: ${update.value}") }
                        else -> Unit
                    }
                }
            }, serial = queue).also { it.start() }
            return
        }
        startValueClient(player, display, event)
        val feed = RelayEventStreamClient(
            RelayEventStreamConfig(event.displayUrl, event.displayEventsUrl, "display",
                // Rainbrook ADR 0018 and ADR 0030: the replay fills the ICY sync list on connect.
                icySyncCapacity().toULong(), emptyList(), 35u),
        )
        val queue = Executors.newSingleThreadExecutor()
        displaySession = display
        client = feed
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
        if (source != LiveSource.SOCKET_IO) {
            val view = display.view()
            boost.selectedTrack(view.relayTrack, view.valueEnded)
        }
        if (source == LiveSource.SOCKET_IO) {
            showSocketTrack(player, display)
        } else if (result.changed) {
            val track = display.view().shown?.let { shown ->
                ShownTrack(shown.artist, shown.title, shown.artworkUrl, CoverSource.Relay)
            }
            Log.i(TAG, "Show: ${track?.artist} - ${track?.title}")
            showTrack(player, track)
        }
    }

    private fun showSocketTrack(player: Player, display: DisplaySession) {
        val icyTrack = if (display.view().hasIcy) lastIcyText?.let(::icyTitleParse) else null
        val lines = trackLinesSelect(socketTrack, icyTrack)
        val artwork = when (val value = lines.artwork) {
            is RelayArtwork.Url -> value.url
            is RelayArtwork.Relay -> sourceEvent?.let { relayArtworkUrl(it, value.sha256) }
            null -> null
        }
        showTrack(player, ShownTrack(lines.artist, lines.title, artwork, CoverSource.Relay))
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

    private fun startValueClient(player: Player, display: DisplaySession, event: RelayEvent) {
        val feed = RelayEventStreamClient(RelayEventStreamConfig(event.metadataUrl, event.valueEventsUrl,
            "remoteValue", boostPairingCapacity().toULong(), listOf("metadata_not_found"), 35u))
        val queue = Executors.newSingleThreadExecutor()
        valueClient = feed
        valueSerial = queue
        valueAdapter = EventStreamAdapter(feed, listener = { update ->
            handler.post {
                if (displaySession !== display) return@post
                decodeBoostValue(update)?.let { payload ->
                    val seconds = displayDelayMilliseconds(player.totalBufferedDuration / 1000.0).toDouble() / 1000.0
                    boost.payload(payload, boost.clock.seconds() + seconds, SystemClock.elapsedRealtime() / 1000.0 + seconds)
                    armBoostWait()
                }
            }
        }, serial = queue).also { it.start() }
    }

    private fun armBoostWait() {
        boostWait?.let(handler::removeCallbacks)
        boostWait = null
        if (!engine.isPlaying) return
        val due = boost.nextAudioTime() ?: return
        val wait = Runnable {
            boostWait = null
            boost.hearPayloads(boost.clock.seconds())
            armBoostWait()
        }
        boostWait = wait
        handler.postDelayed(wait, ((due - boost.clock.seconds()) * 1000).toLong().coerceAtLeast(1))
    }

    private fun stopRelay() {
        boost.sessionEnded()
        boostWait?.let(handler::removeCallbacks)
        boostWait = null
        pendingBoostText = null
        socketKeys.reset()
        lastSocketTrack = null
        val stoppedValueClient = valueClient
        val stoppedValueSerial = valueSerial
        valueAdapter?.stop()
        valueAdapter = null
        valueClient = null
        valueSerial = null
        if (stoppedValueSerial != null) {
            try { stoppedValueSerial.execute { stoppedValueClient?.close() } }
            catch (_: RejectedExecutionException) { stoppedValueClient?.close() }
        }

        val stoppedAdapter = adapter
        val stoppedClient = client
        val stoppedSocketAdapter = socketAdapter
        val stoppedSocketClient = socketClient
        val queue = serial
        adapter = null
        socketAdapter = null
        socketClient = null
        socketTrack = null
        lastIcyText = null
        source = null
        sourceEvent = null
        relayStation = null
        displayWaits.forEach { handler.removeCallbacks(it) }
        displayWaits.clear()
        displaySession?.close()
        displaySession = null
        client = null
        serial = null
        stoppedAdapter?.stop()
        stoppedSocketAdapter?.stop()
        if (queue != null && (stoppedClient != null || stoppedSocketClient != null)) {
            // Stop uses the serial queue. Close the binding after its last call.
            try {
                queue.execute {
                    stoppedClient?.close()
                    stoppedSocketClient?.close()
                }
            } catch (_: RejectedExecutionException) {
                stoppedClient?.close()
                stoppedSocketClient?.close()
            }
        }
    }

    private fun showTrack(player: Player, track: ShownTrack?) {
        val item = player.currentMediaItem ?: return
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            remove(EXTRA_SHOWN_TRACK)
            if (track != null) putAll(coverExtras(track.coverSource))
        }
        val metadata = MediaMetadata.Builder().setExtras(extras)
            .setTitle(track?.title ?: extras.getString(STATION_NAME) ?: getString(R.string.app_name))
            // An empty artist, not null: Media3 fills a null field from the ID3 frames of the stream.
            .setArtist(if (track == null) getString(R.string.app_name) else track.artist.orEmpty())
        if (track != null) {
            track.artworkUrl?.let { metadata.setArtworkUri(it.toUri()) }
        }
        player.replaceMediaItem(
            player.currentMediaItemIndex,
            item.buildUpon().setMediaMetadata(metadata.build()).build(),
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        stopChime()
        driver.close()
        playTick.playingChanged(false)
        playTick.stop()
        saveResume()
        demand(OnDemandEvent.Leave(false))
        boost.clock.playing(false)
        engine.removeListener(listener)
        stopRelay()
        handler.removeCallbacksAndMessages(null)
        resolver.shutdownNow()
        liveValueExecutor.shutdownNow()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

internal fun seekAfterLimitRelease(player: Player, released: Boolean) {
    if (!released) return
    val item = player.currentMediaItem ?: return
    if (item.mediaId.startsWith("live:") || transportSource(player) == TransportSource.HLS_STATION ||
        (isStationItem(item) && item.localConfiguration?.mimeType == androidx.media3.common.MimeTypes.APPLICATION_M3U8)) {
        player.seekToDefaultPosition()
    }
}
