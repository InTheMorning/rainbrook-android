@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import org.rainbrook.rainbrook.cover.*
import android.app.PendingIntent
import android.content.Intent
import android.content.Context
import android.content.SharedPreferences
import android.media.MediaPlayer
import android.net.Network
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import org.rainbrook.rainbrook.audio.AudioSourceFactory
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
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*
import java.util.Locale
import java.util.UUID
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.SessionCommand
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import org.rainbrook.rainbrook.download.DownloadCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import org.rainbrook.rainbrook.relay.EventStreamAdapter
import org.rainbrook.rainbrook.relay.SocketIoAdapter
import org.rainbrook.rainbrook.relay.LiveValueOrder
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
class PlaybackService : MediaLibraryService() {
    companion object {
        /** The extras key that tells the screen that the metadata holds the lines of a track. */
        const val EXTRA_SHOWN_TRACK = "org.rainbrook.rainbrook.SHOWN_TRACK"
        internal const val WAITING_FOR_NETWORK = "org.rainbrook.rainbrook.WAITING_FOR_NETWORK"
        private val networkReturns = MutableStateFlow(0L)
        private const val PRELOAD_REMAINING_MS = 60_000L
        internal val artworkNetworkReturns = networkReturns.asStateFlow()
        const val TARGET_DURATION = "org.rainbrook.rainbrook.TARGET_DURATION"
        const val LIMIT_ACTION = "org.rainbrook.rainbrook.LIMIT_ACTION"
        /** The load error of an item with no audio from each source (musicindex ADR 0150 R-SOURCEORDER-2). */
        const val LOAD_ERROR = "org.rainbrook.rainbrook.LOAD_ERROR"
        const val LOAD_ERROR_NO_AUDIO = "NO_AUDIO"
        const val LOAD_ERROR_UNPLAYABLE_ITEM = "UNPLAYABLE_ITEM"
        private const val TAG = "Rainbrook"
        private const val STREAM_BUFFER_MS = 90_000
    }

    private lateinit var engine: ExoPlayer
    private lateinit var queuePlayer: QueuePlayer
    private lateinit var driver: LimitsDriver
    private lateinit var queueSettings: QueueSettingsStore
    private var streamPlaySettings: StreamPlaySettings? = null
    private lateinit var preferences: SharedPreferences
    private var chime: MediaPlayer? = null
    private var chimeAllowed = false
    @Volatile private var networkPathSatisfied = false
    private var destroying = false
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updateNetworkPath(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        }
        override fun onLost(network: Network) { updateNetworkPath(false) }
    }
    private fun updateNetworkPath(satisfied: Boolean) {
        if (destroying || networkPathSatisfied == satisfied) return
        networkPathSatisfied = satisfied
        if (satisfied) {
            networkReturns.value += 1
            if (::nextTrackPreload.isInitialized && session != null) {
                earlyPreloadFailure = null
                nextTrackPreload.retryFailure()
                updateNextTrack()
            }
        }
        if (dropping) publishSessionExtras()
    }

    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == QueueSettingsStore.CHIME_KEY) handler.post { updateChime() }
    }
    @Volatile private var playedPhase = false
    private var driverAction = false
    private var limitStopPending = false
    private var limitPausePending = false
    private var limitsMediaId: String? = null
    private var limitAction: LimitsAction? = null
    private var dropping = false
        set(value) {
            if (field == value) return
            field = value
            publishSessionExtras()
        }
    private var loadedQueueId: String? = null
    private val audioCache get() = (application as RainbrookApplication).audioCache
    private val moodbars get() = (application as RainbrookApplication).moodbars
    private lateinit var audioSources: AudioSourceFactory
    private lateinit var nextTrackPreload: NextTrackPreload
    private data class NextTrackInputs(val queue: QueueView, val endAction: QueueEndAction, val stationId: String?,
        val showExplicit: Boolean)
    private var nextTrackInputs: NextTrackInputs? = null
    private var nextTrack: QueueItem? = null
    private var earlyPreloadFailure: MediaItem? = null
    private var queueObserver: Job? = null
    private var changingItem = false
    private var switchingSource = false
    // The player calls onEvents after the call that changed the item, so this value waits for it.
    private var itemChanged = false
    private var demandPositionActive = false
    private val sources get() = PlaybackCenter.sources
    private var uncheckedResume: Pair<String, Long>? = null
    // The source order stays for the current play (musicindex ADR 0150 R-SOURCEORDER-2).
    private var sourceOrder: SourceOrder? = null
    private var noAudioWait: Runnable? = null
    private var loadError: String? = null
    // The songs of one queue item (Rainbrook ADR 0035 §The songs of an episode).
    private var episodeSongs: Pair<String, EpisodePlayerSongs>? = null
    private val libraryPlayTime = LibraryPlayTime { (application as RainbrookApplication).libraryContent.played(it) }
    private val playTick = PlayTickGate(
        isPlaying = { engine.isPlaying },
        post = { handler.postDelayed(it, 1000) },
        remove = { handler.removeCallbacks(it) },
        changed = ::playingChanged,
        tick = {
            libraryPlayTime.update(engine.currentMediaItem, engine.isPlaying, engine.duration)
            if (engine.currentMediaItem?.mediaId?.startsWith("queue:") == true) {
                demand(OnDemandEvent.Played(engine.currentPosition / 1000.0))
            } else boost.refresh()
            updateEpisodeSong()
            armBoostWait()
            updateNextTrack()
        },
    )

    private val boost get() = PlaybackCenter.autoBoost
    private var valueAdapter: EventStreamAdapter? = null
    private var valueClient: RelayEventStreamClient? = null
    private var valueSerial: ExecutorService? = null
    private var boostWait: Runnable? = null
    private val socketTrigger = SocketTrigger()
    // The station identity stays when playback stops.
    private val stationIdentity = StationIdentityState()
    private var pendingBoostText: String? = null
    private var session: MediaLibrarySession? = null
    private var libraryObserver: Job? = null
    private var seekBarObserver: Job? = null
    private var buttonPreferences = emptyList<CommandButton>()
    private val handler = Handler(Looper.getMainLooper())
    private var adapter: EventStreamAdapter? = null
    private var socketAdapter: SocketIoAdapter? = null
    private var socketClient: RelaySocketIoEventClient? = null
    private var source: LiveSource? = null
    private var sourceEvent: RelayEvent? = null
    private var socketTrack: RelayTrackDisplay? = null
    private var lastIcyText: String? = null
    private var displaySession: DisplaySession? = null
    private val displayWaits = DisplayWaits()
    private var displayTimer: Runnable? = null
    private var lostLivePosition = false
    private var stationObserver: Job? = null
    private var languageObserver: Job? = null
    private var stationReload: Any? = null
    // The live item of the service start. Its master playlist is read at the first Play.
    private var unresolvedLive: String? = null
    private var sourceRead: Any? = null
    private var client: RelayEventStreamClient? = null
    private var serial: ExecutorService? = null
    /** The station of the running relay. */
    private var relayStation: List<String?>? = null
    /** The reads of the master playlists, off the main thread (Rainbrook ADR 0006 is the example). */
    private val resolver: ExecutorService = Executors.newSingleThreadExecutor()
    private val liveValueExecutor: ExecutorService = Executors.newCachedThreadPool()
    private val liveValues = LiveValueSource(liveValueExecutor)
    // The live value order of the current station. It stays when the service connects to the next value.
    private var liveOrder: LiveValueOrder? = null
    private var liveOrderStation: List<String?>? = null
    private var liveValueRestart: Runnable? = null
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            updateAudioItems()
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
            if (!playWhenReady) {
                cancelNoAudioWait()
                if (demandPositionActive) {
                    demand(OnDemandEvent.Played(engine.currentPosition / 1000.0))
                    demand(OnDemandEvent.Pause)
                }
                saveResume()
            } else if (!playedPhase && engine.playbackState != Player.STATE_IDLE) {
                startSourceOrder()
            }
        }

        // Media3 keeps playWhenReady during a short loss of the audio focus, for example a call.
        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                cancelNoAudioWait()
            } else if (engine.playWhenReady && !playedPhase && engine.playbackState != Player.STATE_IDLE) {
                startSourceOrder()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateAudioItems()
            if (isPlaying && sourceRead == null) {
                playedPhase = true
                // The order stays after the first audio for the end of a recovery (R-SOURCEORDER-2 item 4).
                sourceOrder?.let { order ->
                    order.audioStarted()
                    cancelNoAudioWait()
                }
                if (dropping) {
                    dropping = false
                    driver.dropEnd()
                }
            }
            playTick.playingChanged(isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && engine.playbackState == Player.STATE_READY) {
                nextTrackPreload.releaseUsed()
                updateNextTrack()
            }
            if (playbackState == Player.STATE_BUFFERING && engine.playWhenReady && playedPhase) {
                dropping = true
                driver.dropStart()
            }
            if (playbackState == Player.STATE_BUFFERING && !playedPhase) startSourceOrder()
            if (playbackState == Player.STATE_IDLE) {
                val fromLimit = driverAction || limitStopPending
                limitStopPending = false
                if (engine.playbackState == Player.STATE_IDLE) {
                    earlyPreloadFailure = null
                    nextTrackPreload.clear()
                    updateAudioItems(newPlay = engine.playerError == null)
                    playedPhase = false
                    dropping = false
                    if (!fromLimit && engine.playerError == null) {
                        driver.stop()
                        clearLimitsExtras()
                        if (engine.currentMediaItem == null) endSourceOrder()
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
            if (playbackState == Player.STATE_ENDED && engine.playbackState == Player.STATE_ENDED) {
                PlaybackCenter.log("Item end")
                if (loadedQueueId != null) {
                    demand(OnDemandEvent.Leave(true))
                    advanceQueue()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.audioFileChanged()) {
                engine.prepare()
                return
            }
            if (sourceRead != null) return
            val recovered = recoverLivePosition(engine, error.errorCode, playedPhase) {
                lostLivePosition = true
                displayWaits.positionLost()
                boost.positionLost()
                if (source == LiveSource.SOCKET_IO) socketTrigger.newSession()
            }
            if (recovered) return
            if (!playedPhase && nextSource(sourceFailure(error), error.errorCodeName)) return
            endSourceOrder()
            playedPhase = false
            dropping = false
            driver.stop()
            boost.sessionEnded()
            PlaybackCenter.log("Item failed: ${error.errorCodeName}")
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (oldPosition.mediaItem?.mediaId != newPosition.mediaItem?.mediaId) {
                if (!sources.playsVersion && oldPosition.mediaItem?.mediaId == "queue:" + PlaybackCenter.queue.value.current?.id) {
                    PlaybackCenter.queue(QueueEvent.SetResumeSeconds(oldPosition.positionMs / 1000.0))
                }
            }
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                uncheckedResume = null
                driver.seek()
                val seconds = newPosition.positionMs / 1000.0
                val current = PlaybackCenter.plays.view().current
                val mediaId = current?.let { "queue:" + it.itemId }
                if (mediaId != null && newPosition.mediaItem?.mediaId == mediaId) {
                    if (demandPositionActive && oldPosition.mediaItem?.mediaId == mediaId) {
                        demand(OnDemandEvent.Played(oldPosition.positionMs / 1000.0))
                    }
                    demand(OnDemandEvent.Seek(seconds))
                }
                if (transportSource(engine) == TransportSource.HLS_STATION) {
                    if (!lostLivePosition) {
                        displayWaits.seek(newPosition.positionMs - oldPosition.positionMs)
                        boost.positionJumped()
                        if (source == LiveSource.SOCKET_IO) socketTrigger.newSession()
                    }
                    armBoostWait()
                    hlsWindow(engine, targetDuration())?.use { window ->
                        PlaybackCenter.log(String.format(Locale.US, "Seek: %.1f s behind live", window.distanceBehind(seconds)))
                    }
                }
                lostLivePosition = false
                saveResume()
                if (earlyPreloadFailure != null) updateNextTrack()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem.isSourceSwitch()) return
            earlyPreloadFailure = null
            if (!nextTrackPreload.isUsed(mediaItem)) nextTrackPreload.clear()
            updateAudioItems()
            itemChanged = true
            endSourceOrder()
            demandPositionActive = false
            stationReload = null
            if (mediaItem?.mediaId != unresolvedLive ||
                mediaItem?.localConfiguration?.tag is PlayingSources.PreparedStation) {
                unresolvedLive = null
            }
            updatePlayingSources(mediaItem)
            if (mediaItem?.mediaId != limitsMediaId || reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                lostLivePosition = false
                displayWaits.newItem()
                limitsMediaId = mediaItem?.mediaId
                playedPhase = engine.isPlaying
                dropping = false
                driver.sourceChange()
                clearLimitsExtras()
            }
            val nextId = mediaItem?.mediaId?.takeIf { it.startsWith("queue:") }
            if (nextId != null) boost.selectedTrack(null, false)
            if (nextId != loadedQueueId || reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                loadedQueueId = nextId
                if (nextId == null) {
                    demand(OnDemandEvent.Pause)
                } else {
                    demand(OnDemandEvent.Leave(false))
                    if (engine.isPlaying) startDemand()
                }
            }
            boost.playingSource(playingShowSource(mediaItem))
            PlaybackCenter.log("New item: ${mediaItem?.mediaId.orEmpty()}")
            if (engine.playWhenReady) saveLastSource(mediaItem)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            checkQueueResume()
            publishTargetDuration()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_TRACKS_CHANGED) && player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) {
                audioSources.cacheUrl(player.currentMediaItem)?.let(audioCache::refuse)
            }
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_TRACKS_CHANGED)) {
                moodbars.setItem(player.currentMediaItem,
                    player.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO })
            }
            updateMediaButtons()
            updateEpisodeSong()
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                syncLoadedStation(player, StationsModel.shared.views.value.rows, false) { stationReload = null }
                    ?.let { boost.playingSource(playingShowSource(it)) }
            }
            libraryPlayTime.update(player.currentMediaItem, player.isPlaying, player.duration,
                itemChanged = itemChanged)
            itemChanged = false
            // Player.stop() keeps the play request and the media item, and sets STATE_IDLE.
            // Rainbrook ADR 0011 and ADR 0035: a pause keeps the player state, so it also keeps the ICY session.
            updateChime()
            val active = relayActive(player)
            val station = player.currentMediaItem?.takeIf(::isStationItem)
            // A new station starts a new relay and a new ICY session (Rainbrook ADR 0017 and ADR 0011).
            if (station?.let(::stationKey) != relayStation) stopRelay()
            if (active && station != null) {
                startRelay(player, station)
            } else {
                if (station != null && displaySession != null) showTrack(player, null)
                stopRelay()
            }
            displayWaits.playback(active && player.playWhenReady, player.isPlaying, playedPhase)
            if (!active && player.playbackState == Player.STATE_IDLE) displayWaits.newItem()
            armDisplayWait()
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
                LiveSource.RELAY -> boost.icyText(
                    text.text, display.view(streamFallbackTitle(player.currentMediaItem)).relayTrack,
                )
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
        val connectivity = getSystemService(ConnectivityManager::class.java)
        networkPathSatisfied = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        connectivity.registerDefaultNetworkCallback(networkCallback, handler)
        driver = LimitsDriver(
            now = { SystemClock.elapsedRealtime() / 1000.0 },
            post = { task, delay -> handler.postDelayed(task, delay) },
            remove = { handler.removeCallbacks(it) },
            release = { stopAtLimit(LimitsAction.RELEASE_AT_PAUSE_LIMIT) },
            fail = { if (!recoverySource()) stopAtLimit(it) },
            pathSatisfied = { networkPathSatisfied },
            onChimeAllowed = { chimeAllowed = it; updateChime() },
        )
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMsForStreaming(STREAM_BUFFER_MS, STREAM_BUFFER_MS,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
            .build()
        audioSources = AudioSourceFactory(this, audioCache).setLoadErrorHandlingPolicy(DropRetryPolicy { playedPhase })
        val player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(audioSources)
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
        nextTrackPreload = NextTrackPreload(this, loadControl, engine.playbackLooper, handler, TAG,
            factory = { AudioSourceFactory(this, audioCache).setLoadErrorHandlingPolicy(it) },
            onFailure = { item ->
                earlyPreloadFailure = item.takeIf { remainingTrackMs()?.let { it > PRELOAD_REMAINING_MS } == true }
                updateAudioItems()
            }) { playedPhase }
        audioCache.onCurrentComplete = { url ->
            handler.post {
                if (session != null && audioSources.cacheUrl(engine.currentMediaItem) == url) updateNextTrack()
            }
        }
        val activity = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        queuePlayer = QueuePlayer(player, ::nextQueue, ::previousQueue, ::beforePlay, ::reloadStationOnPlay,
            cancelStationReload = { stationReload = null }, targetDuration = ::targetDuration,
            awaitsLiveResolution = { unresolvedLive != null && engine.currentMediaItem?.mediaId == unresolvedLive })
        session = MediaLibrarySession.Builder(this, queuePlayer, callback)
            .setBitmapLoader(CoverBitmapLoader(this))
            .setSessionActivity(activity).build()
        player.addListener(listener)
        PlaybackCenter.sourceSelectionHandler = ::chooseSource
        PlaybackCenter.qualitySelectionHandler = ::chooseQuality
        PlaybackCenter.explicitItemsPlaying = {
            // An item that waits for data also plays.
            engine.currentMediaItem?.mediaId?.startsWith("queue:") == true && engine.playWhenReady &&
                (engine.playbackState == Player.STATE_READY || engine.playbackState == Player.STATE_BUFFERING)
        }
        PlaybackCenter.explicitItemsHandler = ::applyExplicitItems
        // The stored last source decides what the mini player shows. Playback does not start (Rainbrook ADR 0034 §Persistence).
        val saved = PlaybackCenter.queue.value
        val stations = StationsModel.shared.views.value.rows
        val rows = LiveModel.knownLiveRows()
        val shown = launchShownFor(PlaybackCenter.lastSource, stations, rows, saved.current != null)
        when (shown) {
            is LaunchShown.Station -> stations.find { it.id == shown.id }?.let { player.setMediaItem(launchStationItem(it, language)) }
            is LaunchShown.LiveItem -> shown.mediaItem(rows, language)?.let {
                unresolvedLive = it.mediaId
                player.setMediaItem(it)
            }
            LaunchShown.QueueItem, LaunchShown.WaitForLive -> saved.current?.let {
                setQueueItem(it, (saved.resumeSeconds * 1000).toLong())
            }
            LaunchShown.Nothing -> Unit
        }
        PlaybackCenter.waitsForLive = shown == LaunchShown.WaitForLive
        stationObserver = CoroutineScope(Dispatchers.Main.immediate).launch {
            var selected = StationsModel.shared.views.value.selected
            StationsModel.shared.views.collect { view ->
                val removedSelected = selected?.let { id -> view.rows.none { it.id == id } } == true
                selected = view.selected
                syncLoadedStation(engine, view.rows, removedSelected) { stationReload = null }
                    ?.let { boost.playingSource(playingShowSource(it)) }
                if (nextTrackPreload.hasPending) updateNextTrack(inputsChangedOnly = true)
            }
        }
        // The observer runs after the service applies the queue result.
        queueObserver = CoroutineScope(Dispatchers.Main).launch {
            var previousExplicit = PlaybackCenter.showExplicit.value
            combine(PlaybackCenter.queue, PlaybackCenter.endAction, PlaybackCenter.showExplicit) { _, _, show -> show }
                .collect { show ->
                    val settingChanged = show != previousExplicit
                    previousExplicit = show
                    if (settingChanged || nextTrackPreload.hasPending) updateNextTrack(inputsChangedOnly = true)
                }
        }
        languageObserver = CoroutineScope(Dispatchers.Main.immediate).launch {
            // The song texts of the screens have the language of the shown labels.
            (application as RainbrookApplication).labelLanguage.tag.collect { updateEpisodeSong() }
        }
        seekBarObserver = CoroutineScope(Dispatchers.Main.immediate).launch {
            PlaybackCenter.seekBarStyle.collect { moodbars.setEnabled(it == SeekBarStyle.COLORS) }
        }
        libraryObserver = CoroutineScope(Dispatchers.Main.immediate).launch {
            (application as RainbrookApplication).libraryContent.views.collect {
                queuePlayer.refreshCommands()
                updateMediaButtons()
            }
        }
    }

    private fun updateMediaButtons() {
        val current = mediaButtons(this, queuePlayer.source())
        if (current == buttonPreferences) return
        buttonPreferences = current
        session?.setMediaButtonPreferences(current)
    }

    private fun reloadStationOnPlay(stopped: Boolean): Boolean {
        if (!stopped && engine.playWhenReady && relayActive(engine)) return false
        val item = engine.currentMediaItem?.takeIf(::isStationItem) ?: return false
        val settings = queueSettings.streamPlaySettings()
        val settingsChanged = (stopped || !engine.playWhenReady) && settings != streamPlaySettings
        if (item.mediaId == unresolvedLive || (item.mediaId.startsWith("live:") && settingsChanged)) {
            val request = Any()
            stationReload = request
            loadStream(item, request, settings) { resolved ->
                if (engine.currentMediaItem?.mediaId == item.mediaId) {
                    unresolvedLive = null
                    engine.setMediaItem(resolved)
                    engine.prepare()
                    engine.play()
                }
            }
            return true
        }
        val row = loadedStation(item, StationsModel.shared.views.value.rows) ?: return false
        val candidates = playableCandidates(row.candidates)
        val current = sources.state.value
        if (!settingsChanged && !stationNeedsReload(item, row, current?.currentUrl, stopped, current?.qualityFailed == true)) return false
        if (firstSource(candidates) == null) return false
        val request = Any()
        stationReload = request
        val reload: (StationPlay) -> Unit = { play ->
            loadStation(play, row.name, request, settings) { next ->
                val latest = loadedStation(engine.currentMediaItem, StationsModel.shared.views.value.rows)
                if (latest?.id != row.id) return@loadStation
                if (playableCandidates(latest.candidates) != itemCandidates(next)) {
                    if (!reloadStationOnPlay(stopped)) {
                        engine.prepare()
                        engine.play()
                    }
                    return@loadStation
                }
                endSourceOrder()
                playedPhase = false
                dropping = false
                driver.sourceChange()
                displayWaits.newItem()
                engine.setMediaItem(refreshStationItem(next, latest))
                engine.prepare()
                engine.play()
            }
        }
        if (row.kind == StationKind.Typed) {
            StationsModel.shared.play(row.id, reload)
        } else {
            reload(StationPlay(id = row.id, candidates = row.candidates, versions = row.versions,
                liveValues = row.liveValues, trackInfo = row.trackInfo, selectedBandwidth = null))
        }
        return true
    }

    private fun beforePlay() {
        driver.time()
        seekAfterLimitRelease(engine, limitAction == LimitsAction.RELEASE_AT_PAUSE_LIMIT)
    }

    private fun playbackSuppressed() = engine.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE

    private fun updateChime() {
        val shouldPlay = chimeShouldPlay(playbackState(engine), queueSettings.chimeWhileConnecting(),
            if (playedPhase) chimeAllowed else null, playbackSuppressed())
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
        if (isPlaying) {
            startDemand()
        } else if (!switchingSource) {
            if (engine.currentMediaItem?.mediaId?.startsWith("queue:") == true) {
                demand(OnDemandEvent.Played(engine.currentPosition / 1000.0))
            }
            if (!engine.playWhenReady || engine.playbackState != Player.STATE_BUFFERING) demand(OnDemandEvent.Pause)
            saveResume()
        }
    }

    private fun targetDuration(): Double =
        (engine.currentManifest as? HlsManifest)?.mediaPlaylist?.targetDurationUs?.div(1_000_000.0) ?: 0.0

    private val language: String get() = (application as RainbrookApplication).labelLanguage.tag.value

    private fun publishTargetDuration() = publishSessionExtras()

    private fun publishSessionExtras() {
        session?.setSessionExtras(Bundle().apply {
            putDouble(TARGET_DURATION, targetDuration())
            putBoolean(WAITING_FOR_NETWORK, waitingForNetwork(dropping, networkPathSatisfied))
            limitAction?.let { putString(LIMIT_ACTION, it.name) }
            val error = if (engine.currentMediaItem?.isUnplayableQueueItem() == true) {
                engine.currentMediaItem?.queuePlayBlock()?.name ?: LOAD_ERROR_UNPLAYABLE_ITEM
            } else loadError
            error?.let { putString(LOAD_ERROR, it) }
        })
    }

    private fun clearLimitsExtras() {
        limitAction = null
        loadError = null
        publishSessionExtras()
    }

    private fun stopAtLimit(action: LimitsAction) {
        cancelNoAudioWait()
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
        limitAction = action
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
        if (changingItem || sources.playsVersion) return
        if (engine.currentMediaItem?.mediaId == "queue:" + PlaybackCenter.queue.value.current?.id) {
            PlaybackCenter.queue(QueueEvent.SetResumeSeconds(engine.currentPosition / 1000.0))
        }
    }

    private fun demand(event: OnDemandEvent) {
        if (event is OnDemandEvent.Leave) sources.trackPlay(null)
        if (event is OnDemandEvent.Leave || event == OnDemandEvent.Pause) demandPositionActive = false
        val previous = PlaybackCenter.plays.view().current
        val results = PlaybackCenter.plays.update(event)
        val view = PlaybackCenter.plays.view()
        val current = view.current?.takeIf { engine.currentMediaItem?.mediaId == "queue:" + it.itemId }
        boost.currentPlay(current, view.currentSong.takeIf { current != null })
        for (result in results) {
            when (result) {
                is OnDemandResult.SongLeft -> previous?.let {
                    boost.onSongMoment(it.playId, result.split, result.moment)
                }
                is OnDemandResult.Left -> {
                    boost.onDemandMoment(result.moment)
                    PlaybackCenter.log(String.format(Locale.US, "Play end: played %.1f s of %.1f s",
                        result.moment.playedSeconds, result.moment.durationSeconds ?: 0.0))
                }
                OnDemandResult.BoostMoment -> Unit
            }
        }
        val position = when (event) {
            is OnDemandEvent.Played -> event.position
            is OnDemandEvent.Seek -> event.position
            is OnDemandEvent.Start -> event.position
            else -> null
        }
        if (current != null && position != null) boost.onDemandPosition(current.playId, position)
    }

    private fun startDemand() {
        val item = PlaybackCenter.queue.value.current ?: return
        if (engine.currentMediaItem?.mediaId != "queue:" + item.id) return
        val position = engine.currentPosition / 1000.0
        if (demandPositionActive) {
            demand(OnDemandEvent.Seek(position))
            return
        }
        demand(OnDemandEvent.Start(item.id, UUID.randomUUID().toString(),
            engine.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0) ?: item.durationSeconds,
            position))
        demandPositionActive = true
        PlaybackCenter.plays.view().current?.let {
            sources.trackPlay(it.playId)
            boost.startOnDemandPlay(it.playId, item, position) { songs ->
                val current = PlaybackCenter.plays.view().current
                if (current?.playId == it.playId && current.itemId == item.id) {
                    val event = OnDemandEvent.Songs(item.id, songs.ranges)
                    if (session != null) demand(event) else PlaybackCenter.plays.update(event)
                    holdEpisodeSongs(item.id, songs)
                }
            }
        }
    }

    internal fun holdEpisodeSongs(itemId: String, songs: EpisodePlayerSongs) {
        if (session == null) return
        val old = episodeSongs?.second
        episodeSongs = itemId to songs
        if (old !== songs) {
            songs.hold(::updateEpisodeSong)
            old?.release()
        }
        updateEpisodeSong()
    }

    private fun releaseEpisodeSongs() {
        PlaybackCenter.showEpisodeSongs(EpisodeSongList())
        val songs = episodeSongs?.second ?: return
        episodeSongs = null
        songs.release()
    }

    /** Shows the song at the position. Only a different current queue item removes the songs. */
    private fun updateEpisodeSong() {
        val (itemId, songs) = episodeSongs ?: return
        val item = PlaybackCenter.queue.value.current
        if (item?.id != itemId) return releaseEpisodeSongs()
        val shown = engine.currentMediaItem
            ?.takeIf { it.mediaId == "queue:" + itemId && !it.isUnplayableQueueItem() }
            ?: return PlaybackCenter.showEpisodeSongs(EpisodeSongList())
        val duration = engine.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0)
        val position = engine.currentPosition / 1000.0
        val song = songs.shownSong(position)
        PlaybackCenter.showEpisodeSongs(songs.songList(position, duration, language).copy(showingSong = song != null))
        val next = shown.withEpisodeSong(item, songs.ranges.isNotEmpty(), song) ?: return
        engine.replaceMediaItem(engine.currentMediaItemIndex, next)
    }

    private fun nextQueue() {
        when (transportPreviousNext(transportSource(engine))) {
            PreviousNext.QUEUE_TRACKS -> advanceQueue()
            PreviousNext.EPISODE_SONGS -> {
                val duration = engine.duration.takeIf { it != C.TIME_UNSET }?.div(1000.0)
                val start = episodeSongs?.second?.next(engine.currentPosition / 1000.0, duration)
                if (start != null) engine.seekTo((start * 1000).toLong()) else advanceQueue()
            }
            else -> Unit
        }
    }

    private fun advanceQueue() {
        applyQueue(PlaybackCenter.queue(PlaybackCenter.nextEvent()))
    }

    private fun updateAudioItems(newPlay: Boolean = false) {
        val current = audioSources.cacheUrl(engine.currentMediaItem)
        val next = audioSources.cacheUrl(nextTrackPreload.pendingItem)
        audioCache.setItems(current, next, engine.isPlaying, newPlay, promoteNext = !newPlay)
    }

    private fun remainingTrackMs(): Long? =
        engine.duration.takeUnless { it == C.TIME_UNSET }?.minus(engine.currentPosition)

    private fun updateNextTrack(inputsChangedOnly: Boolean = false) {
        val queue = PlaybackCenter.queue.value
        val current = queue.current
        if (current == null || engine.currentMediaItem?.mediaId != "queue:" + current.id) {
            earlyPreloadFailure = null
            nextTrackPreload.clear()
            updateAudioItems()
            return
        }
        val playingItem = engine.currentMediaItem ?: return
        val cachedUrl = audioSources.cacheUrl(playingItem)
        val fullyLoaded = when {
            cachedUrl != null && audioCache.usesCacheForCurrent(cachedUrl) -> audioCache.isComplete(cachedUrl)
            playingItem.localConfiguration?.uri?.scheme == "file" -> true
            else -> engine.bufferedPosition >= engine.duration
        }
        val state = engine.playbackState
        val remaining = remainingTrackMs()
        val inPreloadWindow = remaining != null && remaining <= PRELOAD_REMAINING_MS
        // A fully loaded item does not need the network, so the preload also starts while the engine buffers.
        val canPreload = remaining != null && when {
            fullyLoaded -> state == Player.STATE_READY || state == Player.STATE_BUFFERING
            else -> state == Player.STATE_READY && inPreloadWindow
        }
        if (!canPreload && !nextTrackPreload.hasPending) return
        val inputs = NextTrackInputs(queue.copy(contextTitle = null, resumeSeconds = 0.0),
            PlaybackCenter.endAction.value, StationsModel.shared.selected?.id, PlaybackCenter.showExplicit.value)
        if (inputs != nextTrackInputs) {
            nextTrackInputs = inputs
            nextTrack = PlaybackCenter.nextItem()
            earlyPreloadFailure = null
            nextTrackPreload.resetFailure()
        } else if (inputsChangedOnly) return

        val item = nextTrack?.let { queueMediaItem(it, DownloadCenter.get(this).source(it)) }
            ?.takeUnless { it.isUnplayableQueueItem() }
        if (earlyPreloadFailure != item) earlyPreloadFailure = null
        if (canPreload) {
            if (earlyPreloadFailure != null && inPreloadWindow && networkPathSatisfied) {
                earlyPreloadFailure = null
                nextTrackPreload.retryFailure()
            }
            nextTrackPreload.update(item) { next ->
                audioCache.setItems(audioSources.cacheUrl(playingItem), audioSources.cacheUrl(next),
                    engine.isPlaying, newNext = true)
            }
        } else nextTrackPreload.discardUnless(item)
        updateAudioItems()
    }

    private fun previousQueue() {
        when (transportPreviousNext(transportSource(engine))) {
            PreviousNext.QUEUE_TRACKS ->
                applyQueue(PlaybackCenter.queue(QueueEvent.Previous(engine.currentPosition / 1000.0)))
            PreviousNext.EPISODE_SONGS -> episodeSongs?.second?.let {
                engine.seekTo((it.previous(engine.currentPosition / 1000.0) * 1000).toLong())
            }
            else -> Unit
        }
    }

    private fun applyExplicitItems(result: QueueResult) {
        val current = engine.currentMediaItem ?: return
        if (!current.mediaId.startsWith("queue:")) return
        when (result) {
            is QueueResult.Play, is QueueResult.Cue, QueueResult.EndOfQueue -> applyQueue(result)
            QueueResult.None -> if (current.queuePlayBlock() != null && PlaybackCenter.showExplicit.value) {
                val queue = PlaybackCenter.queue.value
                queue.current?.let { setQueueItem(it, (queue.resumeSeconds * 1000).toLong(), pause = true) }
            }
            is QueueResult.NotPlayable, is QueueResult.Removed, is QueueResult.Copied, is QueueResult.RunBatch,
            QueueResult.Restart, QueueResult.PlayStation -> Unit
        }
    }

    private fun applyQueue(result: QueueResult) {
        when (result) {
            is QueueResult.Play -> {
                demand(OnDemandEvent.Leave(false))
                setQueueItem(result.item, (PlaybackCenter.queue.value.resumeSeconds * 1000).toLong())
                queuePlayer.prepare()
                if (engine.currentMediaItem?.isUnplayableQueueItem() != true) engine.play()
            }
            is QueueResult.Cue -> {
                demand(OnDemandEvent.Leave(false))
                endSourceOrder()
                limitsMediaId = null
                setQueueItem(result.item, 0, pause = true)
                if (engine.currentMediaItem?.isUnplayableQueueItem() != true) startSourceOrder()
                queuePlayer.prepare()
            }
            QueueResult.Restart -> engine.seekTo(0)
            QueueResult.PlayStation -> {
                saveResume()
                demand(OnDemandEvent.Pause)
                playStation()
            }
            QueueResult.EndOfQueue -> {
                demand(OnDemandEvent.Leave(false))
                saveResume()
                engine.stop()
                val queue = PlaybackCenter.queue.value
                if (sources.selected != null || queue.currentBlock != null) {
                    queue.current?.let {
                        setQueueItem(it, (queue.resumeSeconds * 1000).toLong(), pause = queue.currentBlock != null)
                    }
                }
            }
            is QueueResult.NotPlayable, is QueueResult.Removed, is QueueResult.Copied, is QueueResult.RunBatch,
            QueueResult.None -> Unit
        }
    }

    private fun setQueueItem(item: QueueItem, positionMs: Long, pause: Boolean = false) {
        val mediaItem = queueMediaItem(item, DownloadCenter.get(this).source(item))
        uncheckedResume = if (item.durationSeconds == null && positionMs > 0) mediaItem.mediaId to positionMs else null
        changingItem = true
        try {
            if (pause) engine.pause()
            val preload = if (positionMs == 0L && !pause && !mediaItem.isUnplayableQueueItem()) {
                nextTrackPreload.take(mediaItem)
            } else null
            audioCache.setItems(audioSources.cacheUrl(mediaItem), null, playing = false, newPlay = true,
                promoteNext = preload != null)
            if (preload != null) engine.setMediaSource(preload, 0)
            else queuePlayer.setMediaItem(mediaItem, positionMs)
        } finally {
            changingItem = false
        }
    }

    private fun checkQueueResume() {
        val (mediaId, positionMs) = uncheckedResume ?: return
        if (engine.currentMediaItem?.mediaId != mediaId) {
            uncheckedResume = null
            return
        }
        val durationMs = engine.duration
        if (durationMs == C.TIME_UNSET) return
        uncheckedResume = null
        if (positionMs >= durationMs) engine.seekTo(0)
    }

    private fun playStation() {
        val selected = StationsModel.shared.selected ?: return
        val request = Any()
        stationReload = request
        val settings = queueSettings.streamPlaySettings()
        StationsModel.shared.play(selected.id, { play ->
            val name = StationsModel.shared.views.value.rows.find { it.id == play.id }?.name.orEmpty()
            loadStation(play, name, request, settings) { item ->
                engine.setMediaItem(item)
                engine.prepare()
                engine.play()
            }
        })
    }

    private fun loadStation(play: StationPlay, name: String, request: Any, settings: StreamPlaySettings,
        onReady: (MediaItem) -> Unit) {
        loadStream(stationMediaItem(play, name, language), request, settings, onReady)
    }

    private fun loadStream(item: MediaItem, request: Any, settings: StreamPlaySettings, onReady: (MediaItem) -> Unit) {
        if (stationReload !== request) return
        val url = item.requestMetadata.mediaUri.toString()
        resolver.execute {
            val masterText = MasterPlaylistReader.read(url)
            handler.post {
                if (stationReload !== request) return@post
                stationReload = null
                onReady(resolveStation(item, url, masterText, settings))
            }
        }
    }

    private fun selectionItem(item: MediaItem): SelectionItem = when {
        !isStationItem(item) -> SelectionItem.TRACK
        item.mediaId.startsWith("live:") -> SelectionItem.LIVE_ITEM
        loadedStation(item, StationsModel.shared.views.value.rows)?.kind is StationKind.Feed -> SelectionItem.FEED_STATION
        else -> SelectionItem.TYPED_STATION
    }

    private fun resolveStation(item: MediaItem, url: String, masterText: String?, settings: StreamPlaySettings): MediaItem {
        val quality = newQuality(selectionItem(item), item.stationBandwidth(), settings.quality.maximumBandwidth)
        val stream = StreamResolver.resolve(url, masterText, quality, settings.quality)
        val menu = quality?.let { QualityMenu(it, stream.variants) }
        val prepared = PlayingSources.PreparedStation(item.mediaId, stream, menu, settings)
        Log.i(TAG, "Stream of ${item.mediaId}: ${stream.url}, maximum ${stream.maximumBitrate}")
        return streamMediaItem(item, stream, settings.hlsBufferSeconds).buildUpon().setTag(prepared).build()
    }

    private fun setStreamLimits(stream: PlaybackStream?) {
        val maximum = stream?.maximumBitrate ?: Int.MAX_VALUE
        val selected = stream?.selectedVariant
        engine.trackSelectionParameters = engine.trackSelectionParameters.buildUpon()
            .setMaxAudioBitrate(maximum)
            .setMaxVideoBitrate(maximum)
            // Media3 compares the picture size and the codec before the bitrate. The equal minimum and maximum bitrate
            // name the selected variant. If the phone cannot play it, the player takes the best variant within the
            // maximum bitrate and the maximum height.
            .setMinVideoBitrate(if (selected != null) maximum else 0)
            .setForceHighestSupportedBitrate(selected != null)
            .setMaxVideoSize(Int.MAX_VALUE, selected?.height?.toInt() ?: Int.MAX_VALUE)
            // Media3 also refuses a picture that is larger than the display. A selected quality removes that limit.
            .apply {
                if (selected != null) clearViewportSizeConstraints()
                else setViewportSizeToPhysicalDisplaySize(/* viewportOrientationMayChange = */ true)
            }
            .build()
    }

    private fun updatePlayingSources(item: MediaItem?) {
        val prepared = item?.localConfiguration?.tag as? PlayingSources.PreparedStation
        streamPlaySettings = prepared?.settings
        setStreamLimits(prepared?.stream)
        if (item == null) {
            sources.clear()
            return
        }
        val queueItem = PlaybackCenter.queue.value.current?.takeIf { item.mediaId == "queue:" + it.id }
        val downloaded = (item.localConfiguration?.uri ?: item.requestMetadata.mediaUri)?.scheme == "file"
        if (queueItem != null) {
            sources.start(item.mediaId, queueItem, downloaded)
        } else {
            sources.start(item.mediaId, selectionItem(item), storedCandidates(item), storedVersions(item), downloaded,
                prepared)
        }
    }

    private fun chooseSource(play: Any, entry: SourceEntry) {
        val current = sources.state.value ?: return
        val item = engine.currentMediaItem ?: return
        if (current.play !== play || current.mediaId != item.mediaId) return
        val typedStation = current.item == SelectionItem.TYPED_STATION
        // The entry that plays after a failure can also become the stored stream (musicindex ADR 0165 R-SELECT-6).
        if (typedStation) StationsModel.shared.send(StationEvent.SelectStream(item.mediaId, entry.candidate))
        val candidates = sources.select(play, entry, language) ?: return
        sources.qualitySourceChanged()
        endSourceOrder()
        if (typedStation) engine.replaceMediaItem(engine.currentMediaItemIndex, item.withCandidates(candidates))
        val order = SourceOrder(item.mediaId, candidates)
        sourceOrder = order
        val action = order.first as? SourceAction.Try ?: return
        saveResume()
        resetSourceRecovery()
        playSource(order, action, sourceStartMs(entry.group))
    }

    private fun chooseQuality(play: Any, entry: QualityEntry) {
        val current = sources.state.value ?: return
        val item = engine.currentMediaItem ?: return
        if (current.mediaId != item.mediaId || !sources.selectQuality(play, entry, language)) return
        if (current.item == SelectionItem.TYPED_STATION) {
            StationsModel.shared.send(StationEvent.SelectQuality(item.mediaId, entry.variant?.bandwidth))
        }
        val order = sourceOrder ?: SourceOrder(item.mediaId, currentCandidates(item), current.currentUrl)
            .also { sourceOrder = it }
        val action = order.trySameSource() as? SourceAction.Try ?: return
        resetSourceRecovery()
        playSource(order, action)
    }

    private fun sourceStartMs(group: SourceGroup): Long? =
        sources.startPosition(group, engine.currentPosition / 1000.0)?.let { (it * 1000).toLong() }

    private fun currentCandidates(item: MediaItem): List<MediaCandidate> {
        val selected = sources.selected ?: return itemCandidates(item)
        return selectedCandidates(playableCandidates(sources.state.value?.candidates.orEmpty()), selected.candidate)
    }

    /** Checks the sources of the current item. The wait for audio starts when the listener starts playback. */
    private fun startSourceOrder() {
        val item = engine.currentMediaItem ?: return
        if (sourceOrder?.mediaId != item.mediaId) {
            endSourceOrder()
            val selected = sources.selected
            val order = SourceOrder(item.mediaId, currentCandidates(item))
            sourceOrder = order
            val first = order.first
            // The item starts at the first source of the crate. A different address changes to that source.
            if (first is SourceAction.Try) {
                val currentUrl = sources.state.value?.currentUrl
                val playingUrl = if (selected == null) item.requestMetadata.mediaUri?.toString() else currentUrl
                if (first.url != item.localConfiguration?.uri?.toString() && first.url != playingUrl) {
                    val start = if (selected?.group == SourceGroup.VERSION && !sources.playsVersion && !isStationItem(item)) {
                        sourceStartMs(SourceGroup.VERSION)
                    } else null
                    playSource(order, first, start)
                    return
                }
                sources.trying(first)
            }
        }
        waitForAudio(sourceOrder ?: return)
    }

    private fun cancelNoAudioWait() {
        noAudioWait?.let(handler::removeCallbacks)
        noAudioWait = null
    }

    private fun endSourceOrder() {
        cancelNoAudioWait()
        sourceRead = null
        sourceOrder?.close()
        sourceOrder = null
    }

    private fun audioWaitNeeded() =
        audioWaitNeeded(engine.playWhenReady, engine.isPlaying, playedPhase, playbackSuppressed())

    private fun waitForAudio(order: SourceOrder) {
        if (sourceRead != null || noAudioWait != null || !audioWaitNeeded()) return
        val wait = Runnable {
            noAudioWait = null
            if (sourceOrder !== order || !audioWaitNeeded()) return@Runnable
            if (!nextSource(SourceFailure.NoAudio, "no audio")) {
                PlaybackCenter.log("Item failed: no audio in ${noAudioSeconds()} s")
                engine.stop()
                loadError = LOAD_ERROR_NO_AUDIO
                publishSessionExtras()
            }
        }
        noAudioWait = wait
        handler.postDelayed(wait, noAudioSeconds().toLong() * 1000)
    }

    /**
     * Gives [failure] to the source order (musicindex ADR 0150 R-SOURCEORDER-2). Returns true when the player changed
     * to the next source, and false when the item shows its load error.
     */
    private fun nextSource(failure: SourceFailure?, name: String): Boolean {
        val order = sourceOrder ?: return false
        if (failure == null) { endSourceOrder(); return false }
        cancelNoAudioWait()
        val action = when {
            sources.qualityFailed() -> order.trySameSource()
            order.hasAudio -> order.recoveryEnded()
            else -> order.failed(failure)
        }
        return when (action) {
            is SourceAction.Try -> {
                PlaybackCenter.log("Source failed: $name, next source ${action.url}")
                playSource(order, action)
                true
            }
            else -> { endSourceOrder(); false }
        }
    }

    /**
     * The recovery of the player ended with no playback after the first audio (musicindex ADR 0150 R-SOURCEORDER-2
     * item 4). Returns true when the player changed to the next source. After the last source, the limit stops the
     * player with its message.
     */
    private fun recoverySource(): Boolean {
        val order = sourceOrder ?: return false
        if (sourceRead != null) return true
        val action = if (sources.qualityFailed()) order.trySameSource() else order.recoveryEnded()
        if (action !is SourceAction.Try) {
            endSourceOrder()
            return false
        }
        PlaybackCenter.log("Recovery ended, next source ${action.url}")
        resetSourceRecovery()
        playSource(order, action)
        return true
    }

    private fun resetSourceRecovery() {
        playedPhase = false
        dropping = false
        driver.sourceChange()
        if (engine.playWhenReady) driver.play()
        clearLimitsExtras()
    }

    private fun playSource(order: SourceOrder, action: SourceAction.Try, startMs: Long? = null) {
        val item = engine.currentMediaItem ?: return
        cancelNoAudioWait()
        val wasVersion = sources.playsVersion
        sources.trying(action)
        val replace = { next: MediaItem ->
            if (sourceOrder === order && engine.currentMediaItem?.mediaId == order.mediaId) {
                val position = if (isStationItem(next)) null else
                    startMs ?: (if (wasVersion && !sources.playsVersion) sourceStartMs(SourceGroup.FORMAT) else null)
                        ?: engine.currentPosition
                val play = PlaybackCenter.plays.view().current
                if (position != null && play != null && item.mediaId == "queue:" + play.itemId) {
                    if (demandPositionActive && engine.isPlaying) {
                        demand(OnDemandEvent.Played(engine.currentPosition / 1000.0))
                    }
                    demand(OnDemandEvent.Seek(position / 1000.0))
                }
                uncheckedResume = null
                changingItem = true
                switchingSource = true
                try {
                    audioCache.setItems(audioSources.cacheUrl(next),
                        audioSources.cacheUrl(nextTrackPreload.pendingItem), playing = false, promoteNext = false)
                    prepareTrialSource(engine, next, position)
                    updateAudioItems()
                } finally {
                    switchingSource = false
                    changingItem = false
                }
                waitForAudio(order)
            }
        }
        if (!isStationItem(item)) {
            setStreamLimits(null)
            replace(item.withTrialSource(action.url, action.mimeType))
            return
        }
        val settings = streamPlaySettings ?: queueSettings.streamPlaySettings().also { streamPlaySettings = it }
        val read = Any()
        sourceRead = read
        resolver.execute {
            val masterText = MasterPlaylistReader.read(action.url)
            handler.post {
                if (sourceRead !== read || sourceOrder !== order) return@post
                sourceRead = null
                val current = engine.currentMediaItem?.takeIf { it.mediaId == order.mediaId } ?: return@post
                val stream = StreamResolver.resolve(action.url, masterText, sources.state.value?.quality?.state, settings.quality)
                sources.variants(stream.variants)
                setStreamLimits(stream)
                replace(streamMediaItem(current, stream, settings.hlsBufferSeconds))
            }
        }
    }

    private val callback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            driver.time()
            val connection = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
            val defaults = connection.build()
            // Media3 gives the browser of System UI to this function as the notification controller of the app.
            if (session.isMediaNotificationController(controller) || controller.packageName == "com.android.systemui") {
                return defaults
            }
            val commands = defaults.availableSessionCommands.buildUpon()
            for (code in SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT..
                SessionCommand.COMMAND_CODE_LIBRARY_GET_SEARCH_RESULT) {
                commands.remove(code)
            }
            return connection.setAvailableSessionCommands(commands.build()).build()
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val item = engine.currentMediaItem
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException())
            val recent = item.buildUpon().setMediaMetadata(
                item.mediaMetadata.buildUpon().setIsBrowsable(false).setIsPlayable(true).build(),
            ).build()
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(listOf(recent), 0, engine.currentPosition))
        }

        // The controller sends the station ID as the media ID. The service resolves the stream of the station.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val result = SettableFuture.create<MutableList<MediaItem>>()
            stationReload = null
            val settings = queueSettings.streamPlaySettings()
            val urls = mediaItems.map { item ->
                if (isStationItem(item)) (item.localConfiguration?.uri ?: item.requestMetadata.mediaUri)?.toString()
                else null
            }
            resolver.execute {
                val playlists = urls.map { it?.let(MasterPlaylistReader::read) }
                handler.post {
                    if (result.isCancelled) return@post
                    result.set(mediaItems.mapIndexed { index, item ->
                        val url = urls[index]
                        if (url != null) resolveStation(item, url, playlists[index], settings)
                        else item.requestMetadata.mediaUri?.let { item.buildUpon().setUri(it).build() } ?: item
                    }.toMutableList())
                }
            }
            return result
        }
    }

    private fun startRelay(player: Player, station: MediaItem) {
        if (displaySession != null) return
        val key = stationKey(station)
        val values = stationLiveValues(station)
        val order = liveOrder.takeIf { liveOrderStation == key }
            ?: values.takeIf { it.isNotEmpty() }?.let(::LiveValueOrder)
        liveOrder = order
        liveOrderStation = key
        val plan = order?.current()
        val event = when {
            values.isEmpty() -> stationRelayEvent(station)
            plan is LiveValuePlan.Event -> plan.event.event
            else -> null
        }
        val display = DisplaySession(event)
        displaySession = display
        relayStation = key
        sourceEvent = event
        if (plan !is LiveValuePlan.Document) stationIdentity.selectEvent(event)
        showTrack(player, display.view(streamFallbackTitle(station)))
        when (plan) {
            is LiveValuePlan.Document -> readDocument(player, display, plan.url)
            is LiveValuePlan.Event -> selectSource(player, display, plan.event.event, plan.event.source)
            null -> if (event != null) selectSource(player, display, event, null)
        }
    }

    /** Reads the `musicindex` document of the current live value (musicindex ADR 0150 R-LIVEORDER-1). */
    private fun readDocument(player: Player, display: DisplaySession, url: String) {
        liveValues.executor.execute {
            val document = liveValues.load(url)
            handler.post {
                if (displaySession !== display) return@post
                when (document) {
                    is LiveDocumentResult.Event -> {
                        sourceEvent = document.event.event
                        stationIdentity.selectEvent(sourceEvent)
                        updateDisplay(player, display, DisplayEvent.EventChanged(document.event.event))
                        selectSource(player, display, document.event.event, document.event.source)
                    }
                    LiveDocumentResult.NoEvent -> nextLiveValue(player, display, liveOrder?.ended())
                    LiveDocumentResult.Failed -> {
                        val step = liveOrder?.documentFailed() ?: return@post
                        if (step.next == LiveValueOrder.Next.CHANGE) nextLiveValue(player, display, step)
                        else handler.postDelayed({
                            if (displaySession === display) readDocument(player, display, url)
                        }, step.waitMs)
                    }
                }
            }
        }
    }

    /** Gives one client status to the live value order, and connects to the next value when the order changes. */
    private fun liveValueStatus(player: Player, display: DisplaySession, status: RelayStatus) {
        if (liveValueRestart == null) nextLiveValue(player, display, liveOrder?.status(status))
    }

    /** Connects to the current value of the order after the wait of [step]. A new relay session cancels the wait. */
    private fun nextLiveValue(player: Player, display: DisplaySession, step: LiveValueOrder.Step?) {
        if (step?.next != LiveValueOrder.Next.CHANGE || liveValueRestart != null) return
        val restart = Runnable {
            if (displaySession !== display) return@Runnable
            val station = player.currentMediaItem ?: return@Runnable
            stopRelay()
            startRelay(player, station)
        }
        if (step.waitMs == 0L) {
            restart.run()
        } else {
            liveValueRestart = restart
            adapter?.stop()
            socketAdapter?.stop()
            handler.postDelayed(restart, step.waitMs)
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
        if (selected == LiveSource.RELAY) pendingBoostText?.let {
            boost.icyText(it, display.view(streamFallbackTitle(player.currentMediaItem)).relayTrack)
        }
        pendingBoostText = null
        if (selected == LiveSource.SOCKET_IO) {
            showTrack(player, display.view(streamFallbackTitle(player.currentMediaItem)))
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
                                val action = socketTrigger.key(track) {
                                    val settings = BoostSettingsStore(this@PlaybackService)
                                    relaySongKey(track, relayBlockType(body) ?: RelayBlockType.OTHER,
                                        RelayBlockSelection(settings.music, settings.chapter, settings.podcast, settings.other))
                                }
                                boost.socketKey(action, track)
                            }
                            val payload = decodeBoostValue(update)
                            payload?.let {
                                stationIdentity.accept(it)
                                boost.payload(it)
                            }
                            if (track != null) {
                                // The dead block gives a station identity for the display.
                                socketTrack = track.takeUnless { payload?.isDeadBlock == true }
                                boost.selectedTrack(track, false)
                            }
                            if (track != null || payload != null) {
                                showTrack(player, display.view(streamFallbackTitle(player.currentMediaItem)))
                            }
                        }
                        is RelayUpdate.Status -> {
                            socketTrigger.status(update.value)
                            Log.i(TAG, "Socket.IO client: ${update.value}")
                            liveValueStatus(player, display, update.value)
                        }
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
                if (update is RelayUpdate.Status) {
                    liveValueStatus(player, display, update.value)
                    if (displaySession !== display) return@post
                }
                logRelayState(update)
                updateDisplay(player, display, DisplayEvent.Relay(update, player.totalBufferedDuration / 1000.0))
            }
        }, serial = queue).also { it.start() }
    }

    private fun updateDisplay(player: Player, display: DisplaySession, event: DisplayEvent) {
        val result = display.update(event)
        result.waits.forEach { displayWaits.add(it.id, it.milliseconds.toLong()) }
        armDisplayWait()
        val view = display.view(streamFallbackTitle(player.currentMediaItem))
        if (source != LiveSource.SOCKET_IO) boost.selectedTrack(view.relayTrack, view.valueEnded)
        showTrack(player, view)
    }

    private fun armDisplayWait() {
        displayTimer?.let(handler::removeCallbacks)
        displayTimer = null
        val display = displaySession ?: return
        val delay = displayWaits.nextDelay() ?: return
        val timer = Runnable {
            displayTimer = null
            val player = session?.player ?: return@Runnable
            for (id in displayWaits.due()) {
                if (displaySession !== display) break
                updateDisplay(player, display, DisplayEvent.Fire(id))
            }
            armDisplayWait()
        }
        displayTimer = timer
        handler.postDelayed(timer, delay)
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
                    stationIdentity.accept(payload)
                    showTrack(player, display.view(streamFallbackTitle(player.currentMediaItem)))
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
        liveValueRestart?.let(handler::removeCallbacks)
        liveValueRestart = null
        boost.sessionEnded()
        boostWait?.let(handler::removeCallbacks)
        boostWait = null
        pendingBoostText = null
        socketTrigger.reset()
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
        displayTimer?.let(handler::removeCallbacks)
        displayTimer = null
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

    // The extras store the title of a live item or the name of a station in STATION_NAME.
    private fun streamFallbackTitle(item: MediaItem?): String =
        item?.mediaMetadata?.extras?.getString(STATION_NAME)?.takeIf { it.isNotEmpty() }
            ?: getString(R.string.app_name)

    private fun showTrack(player: Player, view: DisplayView?) {
        val item = player.currentMediaItem?.takeIf(::isStationItem) ?: return
        val current = item.mediaMetadata
        val extras = current.extras ?: return
        val fallbackTitle = streamFallbackTitle(item)
        val track = if (view != null && source == LiveSource.SOCKET_IO) {
            val icy = lastIcyText?.takeIf { view.hasIcy }?.let(::icyTitleParse)
            trackLinesSelect(socketTrack, icy, fallbackTitle)
        } else {
            view?.lines
        }
        val identity = stationIdentity.identity.takeIf { sourceEvent == stationIdentity.event }
        val metadata = streamDisplayMetadata(
            fallbackTitle, item.liveDisplayRow(),
            track, view?.valueEnded == true, identity, sourceEvent, extras, language,
        )
        if (metadata == current && extras.getBoolean(EXTRA_SHOWN_TRACK) &&
            metadata.displayAlbum() == current.displayAlbum() && metadata.displayArtist() == current.displayArtist() &&
            metadata.coverSource() == current.coverSource()) return
        Log.i(TAG, "Show: ${metadata.displayArtist()} - ${metadata.title}")
        player.replaceMediaItem(
            player.currentMediaItemIndex,
            item.buildUpon().setMediaMetadata(metadata).build(),
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        destroying = true
        stationObserver?.cancel()
        queueObserver?.cancel()
        libraryObserver?.cancel()
        seekBarObserver?.cancel()
        languageObserver?.cancel()
        endSourceOrder()
        releaseEpisodeSongs()
        libraryPlayTime.stop()
        preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        stopChime()
        driver.close()
        playTick.playingChanged(false)
        playTick.stop()
        saveResume()
        demand(OnDemandEvent.Pause)
        PlaybackCenter.sourceSelectionHandler = null
        PlaybackCenter.qualitySelectionHandler = null
        PlaybackCenter.explicitItemsPlaying = null
        PlaybackCenter.explicitItemsHandler = null
        stationReload = null
        sources.clear()
        boost.currentPlay(null)
        boost.clock.playing(false)
        engine.removeListener(listener)
        moodbars.setItem(null)
        nextTrackPreload.release()
        audioCache.onCurrentComplete = null
        audioCache.setItems(null, null, false)
        stopRelay()
        socketTrigger.close()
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

internal fun mediaButtons(context: Context, source: TransportSource): List<CommandButton> =
    transportLockCommands(source).mapNotNull { command ->
        when (command) {
            LockCommand.SKIP_BACKWARD -> CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
                .setPlayerCommand(Player.COMMAND_SEEK_BACK)
                .setSlots(CommandButton.SLOT_BACK)
                .setDisplayName(context.getString(R.string.back_15_seconds))
                .build()
            LockCommand.SKIP_FORWARD -> CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
                .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
                .setSlots(CommandButton.SLOT_FORWARD)
                .setDisplayName(context.getString(R.string.forward_30_seconds))
                .build()
            else -> null
        }
    }

internal fun waitingForNetwork(dropping: Boolean, pathSatisfied: Boolean): Boolean = dropping && !pathSatisfied

internal class SocketTrigger : AutoCloseable {
    private val socketKeys = SocketIoSongKeys()
    private var lastSocketTrack: RelayTrackDisplay? = null

    fun key(track: RelayTrackDisplay, key: () -> String): RelaySongKeyAction {
        if (track == lastSocketTrack) {
            socketKeys.repeatedState()
            return RelaySongKeyAction.None
        }
        lastSocketTrack = track
        return socketKeys.key(key())
    }

    fun status(status: RelayStatus) = socketKeys.status(status)

    fun newSession() {
        lastSocketTrack = null
        socketKeys.newSession()
    }

    fun reset() {
        lastSocketTrack = null
        socketKeys.reset()
    }

    override fun close() = socketKeys.close()
}

internal fun recoverLivePosition(player: Player, errorCode: Int, played: Boolean, positionLost: () -> Unit): Boolean {
    if (!played || errorCode != PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) return false
    positionLost()
    player.seekToDefaultPosition()
    player.prepare()
    return true
}

internal fun seekAfterLimitRelease(player: Player, released: Boolean) {
    if (!released) return
    val item = player.currentMediaItem ?: return
    if (item.mediaId.startsWith("live:") || transportSource(player) == TransportSource.HLS_STATION ||
        (isStationItem(item) && item.localConfiguration?.mimeType == androidx.media3.common.MimeTypes.APPLICATION_M3U8)) {
        player.seekToDefaultPosition()
    }
}
