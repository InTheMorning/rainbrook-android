package org.rainbrook.rainbrook

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.navigation.Page
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.player.*
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import org.rainbrook.rainbrook.audio.isSingleAudioFile
import org.rainbrook.rainbrook.ui.SeekRequest
import android.os.Handler
import android.os.Looper
import android.content.ComponentName
import android.os.Bundle
import org.rainbrook.rainbrook.page.PageQueue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import org.rainbrook.rainbrook.push.LocalPushPermission
import org.rainbrook.rainbrook.push.PushPermission
import org.rainbrook.rainbrook.relay.ShownTrack
import org.rainbrook.rainbrook.ui.AppFrame
import org.rainbrook.rainbrook.ui.RainbrookTheme

/** The activity controls the player of [PlaybackService] through a Media3 controller. */
class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller by mutableStateOf<MediaController?>(null)
    private var video by mutableStateOf<PlayerVideoState?>(null)
    private var state: PlaybackState by mutableStateOf(PlaybackState.Stopped)
    private var source by mutableStateOf(TransportSource.ICECAST_STATION)
    private var duration by mutableStateOf<Double?>(null)
    private var waitingForNetwork by mutableStateOf(false)
    private var position by mutableStateOf<Double?>(null)
    private var windowDuration by mutableStateOf<Double?>(null)
    private var targetDuration by mutableStateOf(0.0)
    private var loadErrorCode by mutableStateOf<String?>(null)
    private val language: String get() = (application as RainbrookApplication).labelLanguage.tag.value
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            controller?.let(::update)
            handler.postDelayed(this, 1000)
        }
    }
    private var track by mutableStateOf<ShownTrack?>(null)
    private var station by mutableStateOf("")
    private var candidateItem: MediaItem? = null
    private var playingCandidates by mutableStateOf(emptyList<MediaCandidate>())
    private var playbackIsPlaying by mutableStateOf(false)
    private var mediaId by mutableStateOf<String?>(null)
    private var singleAudioFile by mutableStateOf(false)
    private var sourceLoaded by mutableStateOf(false)
    private var stationSource by mutableStateOf(true)
    private var liveItem by mutableStateOf<LiveTabRow?>(null)
    private var liveAtOffset by mutableStateOf(false)
    private var playerRequest by mutableStateOf(false)
    private var liveRequest by mutableStateOf(false)
    private var livePushPage by mutableStateOf<Page?>(null)
    private var livePushRoute: Job? = null
    private var pushChoice: Job? = null
    private val pushPermission = PushPermission(this)
    private val radioLinks = RadioLinkRunner(
        waiting = { (application as RainbrookApplication).radioLink },
        player = { controller },
        extras = { controller?.sessionExtras },
        selected = { StationsModel.shared.selected?.id },
        mainPlay = { onMainAction(MainControl.PLAY) },
        playStation = { StationsModel.shared.play(it, ::play) },
        cancelPlay = { StationsModel.shared.cancelPlay() },
        openLive = { liveRequest = true },
    )

    companion object { const val OPEN_PLAYER = "org.rainbrook.rainbrook.OPEN_PLAYER" }

    private val controllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            if (controller === this@MainActivity.controller) update(controller, extras)
        }
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // A song of an episode changes only the metadata, so the picture stays.
            if (mediaItem?.hasEpisodeSongs() == true && mediaItem.mediaId == mediaId) return
            video = video?.clearFirstFrame()
        }

        override fun onRenderedFirstFrame() {
            controller?.let { video = videoFor(it).firstFrame() }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            update(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            video = video?.clearFirstFrame()
            controller?.let(::update)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlaybackCenter.initialize(this)
        StationsModel.initialize(this)
        LiveModel.initialize(this)
        station = StationsModel.shared.selected?.name.orEmpty()
        enableEdgeToEdge()
        // After the end of the process, the system sends the old intent again. Do not open the player again.
        if (savedInstanceState == null) readOpenIntent(intent)
        openLivePushPage()
        setContent {
            RainbrookTheme {
                val tag = stringResource(R.string.language_tag)
                val context = LocalContext.current
                val loadErrorText = remember(context, loadErrorCode, tag) {
                    playbackErrorText(context, loadErrorCode, tag)
                }
                // The position changes at each update. Only a changed screen view draws the frame again.
                val screen by remember(tag, loadErrorText) {
                    derivedStateOf(structuralEqualityPolicy()) { screenFor(tag, loadErrorText) }
                }
                CompositionLocalProvider(LocalPushPermission provides pushPermission) {
                    AppFrame(
                        station = station,
                        state = screen,
                        statusIsError = remember(state) { playbackErrorMessage(state, tag) != null },
                        sourcePlays = remember(state) { playbackCanStop(state) },
                        playbackIsPlaying = playbackIsPlaying,
                        playingCandidates = playingCandidates,
                        source = source,
                        duration = duration,
                        mediaId = mediaId,
                        onSeek = ::seek,
                        singleAudioFile = singleAudioFile,
                        onPrevious = ::previous,
                        onNext = ::next,
                        track = track,
                        sourceLoaded = sourceLoaded,
                        stationSource = stationSource,
                        playerRequest = playerRequest,
                        onPlayerRequestHandled = { playerRequest = false },
                        liveRequest = liveRequest,
                        onLiveRequestHandled = { liveRequest = false },
                        livePushPage = livePushPage,
                        onLivePushPageHandled = { livePushPage = null },
                        onStation = ::play,
                        onLiveRow = ::playLiveRow,
                        onMainAction = { onMainAction(screen.control) },
                        onPlayQueue = ::playQueue,
                        playbackState = state,
                        onPlayQueueItem = ::playQueueItem,
                        liveItem = liveItem,
                        atLiveOffset = liveAtOffset,
                        video = video,
                        videoController = controller,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readOpenIntent(intent)
        openLivePushPage()
        radioLinks.run()
    }

    private fun readOpenIntent(intent: android.content.Intent) {
        if (intent.getBooleanExtra(OPEN_PLAYER, false)) {
            playerRequest = true
            intent.removeExtra(OPEN_PLAYER)
        }
    }

    private fun openLivePushPage() {
        val app = application as RainbrookApplication
        val tap = app.livePushTap.getAndUpdate { null } ?: return
        livePushRoute?.cancel()
        livePushRoute = lifecycleScope.launch {
            livePushPage = tap.page(app.push.group(tap.feedGuid))
        }
    }

    override fun onStart() {
        super.onStart()
        val app = application as RainbrookApplication
        pushChoice = lifecycleScope.launch {
            app.push.needsDistributor.first { it }
            app.pushServices.choose(this@MainActivity) { app.push.servicesChanged() }
        }
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).setListener(controllerListener).buildAsync()
        controllerFuture = future
        future.addListener({
            if (future.isCancelled) return@addListener
            val connected = runCatching { future.get() }.getOrElse {
                state = PlaybackState.Failed(it.message.orEmpty())
                loadErrorCode = null
                windowDuration = null
                position = null
                waitingForNetwork = false
                video = PlayerVideoState()
                return@addListener
            }
            controller = connected
            connected.addListener(listener)
            update(connected)
            radioLinks.run()
            handler.post(tick)
        }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        pushChoice?.cancel()
        pushChoice = null
        handler.removeCallbacks(tick)
        controller?.let {
            it.removeListener(listener)
            it.clearVideoSurface()
        }
        controller = null
        video = null
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        super.onStop()
    }

    /**
     * A stored live item shows when the Live tab gives it as live now. Until then, and in each other case, the queue
     * item of the start stays (Rainbrook ADR 0034 §Persistence). A start of playback ends the wait.
     */
    private fun showStoredLive(player: Player) {
        if (!PlaybackCenter.waitsForLive) return
        val saved = PlaybackCenter.queue.value
        val startItem = saved.current?.let { "queue:" + it.id }
        if (!player.playWhenReady && player.currentMediaItem?.mediaId == startItem) {
            val rows = LiveModel.knownLiveRows()
            val shown = launchShownFor(PlaybackCenter.lastSource, StationsModel.shared.views.value.rows, rows, saved.current != null)
            if (shown == LaunchShown.WaitForLive) return
            if (shown is LaunchShown.LiveItem) shown.mediaItem(rows, language)?.let(player::setMediaItem)
        }
        PlaybackCenter.waitsForLive = false
    }

    private fun update(player: Player, extras: Bundle? = controller?.sessionExtras) {
        showStoredLive(player)
        val item = player.currentMediaItem
        if (candidateItem !== item) {
            candidateItem = item
            playingCandidates = item?.let(::itemCandidates).orEmpty()
            singleAudioFile = isSingleAudioFile(item)
        }
        mediaId = item?.mediaId
        liveItem = item?.liveDisplayRow()
        sourceLoaded = item != null
        stationSource = !sourceLoaded || isStationItem(item)
        item?.mediaMetadata?.extras?.getString(STATION_NAME)?.let { station = it }
        state = playbackState(player, extras)
        playbackIsPlaying = playbackHasSound(player, state)
        video = videoFor(player)
        source = transportSource(player)
        duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0)
            ?: PlaybackCenter.queue.value.current?.takeIf { transportSeekRange(source) == SeekRange.ITEM }?.durationSeconds
        waitingForNetwork = extras?.getBoolean(PlaybackService.WAITING_FOR_NETWORK) == true
        loadErrorCode = when {
            state !is PlaybackState.Failed -> null
            player.playerError != null -> PLAYBACK_ERROR_COULD_NOT_PLAY
            else -> extras?.getString(PlaybackService.LOAD_ERROR)
        }
        position = player.currentPosition.takeIf { it != C.TIME_UNSET }?.div(1000.0)
        windowDuration = hlsWindowDuration(player)
        targetDuration = extras?.getDouble(PlaybackService.TARGET_DURATION) ?: 0.0
        liveAtOffset = liveItem != null && windowDuration?.let { hlsWindow(it, targetDuration) }
            .use { atLiveOffset(isHlsItem(player), it, position) }
        val metadata = player.mediaMetadata
        track = if (metadata.extras?.getBoolean(PlaybackService.EXTRA_SHOWN_TRACK) == true) {
            metadata.shownTrack().let { if (stationSource) it.copy(artist = metadata.displayArtist()) else it }
        } else null
    }

    private fun videoFor(player: Player): PlayerVideoState {
        val hasPictureTrack = player.currentMediaItem != null && player.playerError == null &&
            player.currentTracks.isTypeSupported(C.TRACK_TYPE_VIDEO)
        return (video ?: PlayerVideoState()).source(hasPictureTrack, player.videoSize, player.isPlaying)
    }

    private fun screenFor(language: String, loadErrorText: String?): PlayerScreenView {
        val shownState = (state as? PlaybackState.Failed)?.let { failure ->
            PlaybackState.Failed(loadErrorText ?: failure.message.ifEmpty {
                playbackStatusText(failure, language).orEmpty()
            })
        } ?: state
        return windowDuration?.let { hlsWindow(it, targetDuration) }.use { window ->
            playerScreen(PlayerScreenInput(shownState, true, waitingForNetwork,
                source, window, position, duration), language)
        }
    }

    private fun onMainAction(control: MainControl) {
        val player = controller ?: return
        StationsModel.shared.cancelPlay()
        when (control) {
            MainControl.STOP -> player.stop()
            MainControl.PAUSE -> player.pause()
            MainControl.PLAY -> {
                val current = player.currentMediaItem
                val block = if (current == null) PlaybackCenter.queue.value.currentBlock else current.queuePlayBlock()
                if (block != null) {
                    PlaybackCenter.showPlayBlock(block)
                    return
                }
                if (isLaunchItem(current) && isStationItem(current)) {
                    StationsModel.shared.play(requireNotNull(current).mediaId, ::play)
                } else if (current != null) {
                    if (!isStationItem(current) &&
                        (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED)) {
                        player.prepare()
                    }
                    player.play()
                } else {
                    val saved = PlaybackCenter.queue.value
                    if (saved.current != null) {
                        player.setMediaItem(queueMediaItem(saved.current!!, org.rainbrook.rainbrook.download.DownloadCenter.get(this).source(saved.current!!)), (saved.resumeSeconds * 1000).toLong())
                        player.prepare()
                        player.play()
                    } else StationsModel.shared.selected?.let { StationsModel.shared.play(it.id, ::play) }
                }
            }
        }
    }

    private fun seek(request: SeekRequest) {
        val seconds = request.position
        val player = controller ?: return
        if (!seconds.isFinite()) return
        val position = if (transportSeekRange(source) == SeekRange.ITEM) {
            seconds.coerceIn(0.0, duration ?: seconds.coerceAtLeast(0.0))
        } else {
            hlsWindow(player, player.sessionExtras.getDouble(PlaybackService.TARGET_DURATION))
                ?.use { it.clamp(seconds) } ?: return
        }
        player.seekForMediaItem(request.mediaId, (position * 1000).toLong())
    }

    private fun previous() {
        val player = controller ?: return
        when (transportPreviousNext(source)) {
            PreviousNext.QUEUE_TRACKS, PreviousNext.EPISODE_SONGS -> player.seekToPrevious()
            PreviousNext.BACK_ONLY, PreviousNext.SKIP_BACK_FORWARD -> player.seekBack()
            PreviousNext.NONE -> Unit
        }
    }

    private fun next() {
        val player = controller ?: return
        when (transportPreviousNext(source)) {
            PreviousNext.QUEUE_TRACKS, PreviousNext.EPISODE_SONGS -> player.seekToNext()
            PreviousNext.SKIP_BACK_FORWARD -> player.seekForward()
            PreviousNext.BACK_ONLY -> hlsWindow(player, player.sessionExtras.getDouble(PlaybackService.TARGET_DURATION))
                ?.use { seek(SeekRequest(player.currentMediaItem?.mediaId, it.goLivePosition())) }
            PreviousNext.NONE -> Unit
        }
    }

    private fun playQueue(queue: PageQueue): QueueResult {
        if (controller == null) return QueueResult.None
        val result = PlaybackCenter.queue(queue.startContext(PlaybackCenter.newItems(queue.items)))
        when (result) {
            QueueResult.None, is QueueResult.Removed -> PlaybackCenter.queue.value.current?.let(::playQueueItem)
            is QueueResult.Play -> playQueueItem(result.item)
            is QueueResult.NotPlayable, is QueueResult.Cue, is QueueResult.Copied, is QueueResult.RunBatch,
            QueueResult.Restart, QueueResult.PlayStation, QueueResult.EndOfQueue -> Unit
        }
        return result
    }

    private fun playQueueItem(item: QueueItem) {
        val player = controller ?: return
        StationsModel.shared.cancelPlay()
        player.setMediaItem(queueMediaItem(item, org.rainbrook.rainbrook.download.DownloadCenter.get(this).source(item)), 0L)
        player.prepare()
        player.play()
    }

    private fun playLiveRow(row: LiveTabRow) {
        val player = controller ?: return
        StationsModel.shared.cancelPlay()
        station = row.title
        player.setMediaItem(liveRowMediaItem(row, language))
        player.prepare()
        player.play()
    }

    private fun play(play: StationPlay) {
        val player = controller ?: return
        station = StationsModel.shared.views.value.rows.find { it.id == play.id }?.name.orEmpty()
        player.setMediaItem(stationMediaItem(play, station, language))
        player.prepare()
        player.play()
    }
}

internal fun Player.seekForMediaItem(mediaId: String?, positionMs: Long) {
    if (currentMediaItem?.mediaId == mediaId && mediaId != null) seekTo(positionMs)
}
