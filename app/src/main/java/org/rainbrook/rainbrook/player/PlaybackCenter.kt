package org.rainbrook.rainbrook.player

import kotlinx.coroutines.flow.StateFlow
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.*
import org.rainbrook.rainbrook.station.StationsModel
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.library.AtomicFiles
import org.rainbrook.rainbrook.page.readFeedTitle
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.*

/** The activity and the service use this object on the main thread. */
object PlaybackCenter {
    private lateinit var files: AtomicFiles
    private lateinit var model: PlaybackQueue
    private lateinit var playbackLog: PlaybackLog
    private lateinit var settings: QueueSettingsStore
    lateinit var plays: OnDemandPlays
        private set
    lateinit var autoBoost: AutoBoostModel
        private set
    private var application: RainbrookApplication? = null

    internal fun libraryTracks(): List<LibraryTrack> = application?.libraryContent?.views?.value?.allTracks.orEmpty()
    internal fun libraryTrack(feedGuid: String, trackGuid: String): LibraryTrack? =
        libraryTracks().firstOrNull { it.feedGuid == feedGuid && it.trackGuid == trackGuid }
    private val serial = Executors.newSingleThreadExecutor()
    private val queueState = MutableStateFlow(QueueView(emptyList(), null, null, emptyList(), emptyList(), null, null, 0.0))
    val queue = queueState.asStateFlow()
    private val songsState = MutableStateFlow(EpisodeSongList())
    /** The songs of the queue item that plays. The service writes them, and an equal value gives no new state. */
    val episodeSongs = songsState.asStateFlow()

    fun showEpisodeSongs(songs: EpisodeSongList) {
        checkMainThread()
        songsState.value = songs
    }

    internal val sources = PlayingSources()
    val playingSources = sources.state
    internal var sourceSelectionHandler: ((Any, SourceEntry) -> Unit)? = null
    internal var qualitySelectionHandler: ((Any, QualityEntry) -> Unit)? = null

    fun selectSource(play: Any, entry: SourceEntry) {
        checkMainThread()
        sourceSelectionHandler?.invoke(play, entry)
    }

    fun selectQuality(play: Any, entry: QualityEntry) {
        checkMainThread()
        qualitySelectionHandler?.invoke(play, entry)
    }

    private val logState = MutableStateFlow<List<LogEntry>>(emptyList())
    val log = logState.asStateFlow()
    private val actionState = MutableStateFlow(QueueEndAction.STOP)
    val endAction = actionState.asStateFlow()
    /** The source that the listener started last, from `last-source.json` (Rainbrook ADR 0034 §Persistence). */
    var lastSource: LastSource = LastSource.Queue
        private set
    /** The service found a stored live item at its start. The activity decides when the Live tab has read its items. */
    var waitsForLive = false

    fun initialize(context: Context) {
        checkMainThread()
        application = context.applicationContext as? RainbrookApplication
        if (::model.isInitialized) return
        files = AtomicFiles(context.applicationContext.filesDir)
        model = read("queue.json")?.let { PlaybackQueue.read(it) } ?: PlaybackQueue()
        playbackLog = read("playback-log.json")?.let(::playbackLogRead) ?: PlaybackLog()
        plays = OnDemandPlays()
        val client = okhttp3.OkHttpClient()
        val payer = BoostPayerRunner(BoostHttp(client)::fetch, org.rainbrook.rainbrook.wallet.NwcSessionDriver(client))
        val wallet = org.rainbrook.rainbrook.wallet.WalletSecretStore(context.applicationContext)
        val node = application?.node
        val indexBase = { node?.index ?: defaultNode() }
        val language = application?.labelLanguage?.tag ?: MutableStateFlow(context.getString(R.string.language_tag))
        autoBoost = AutoBoostModel(AudioClock(), BoostSettingsStore(context), BoostOverrideStore(context),
            SpendingLimitStore(context), DailySongRecordStore(context.applicationContext.filesDir),
            logger = ::log,
            walletText = { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { wallet.read().uri } },
            pay = { boost, uri -> payer.run(boost, uri) }, stationName = { StationsModel.shared.selected?.name },
            readFeedTitle = feedTitleReader(indexBase, language),
            episodeLanguage = language,
            episodeHttp = listHttp(HttpUrlConnectionTransport()),
            episodeClock = SystemClock::elapsedRealtime,
            indexBase = indexBase,
            fetchPlayFeed = ::fetchPlayFeed,
            readTrack = { url, playId -> withContext(Dispatchers.IO) { readPlayingTrack(url, playId, ::fetchPlayFeed) } },
            onTrackMedia = sources::trackMedia,
            libraryTrack = ::libraryTrack,
            history = BoostHistoryStore(context.applicationContext.noBackupFilesDir))
        settings = QueueSettingsStore(context.applicationContext)
        lastSource = lastSourceRead(read("last-source.json"))
        queueState.value = model.view()
        logState.value = playbackLog.view()
        actionState.value = settings.read()
    }

    fun queue(event: QueueEvent): QueueResult {
        checkMainThread()
        val result = model.update(event)
        queueState.value = model.view()
        save("queue.json", model.toJson())
        return result
    }

    fun queueRows(): List<QueueRow> {
        checkMainThread()
        return model.rows()
    }

    fun queueSelection(rows: List<QueueSelectedRow>, language: String): QueueSelection {
        checkMainThread()
        return model.selection(rows, language)
    }

    fun setLastSource(source: LastSource) {
        checkMainThread()
        if (source == lastSource) return
        lastSource = source
        save("last-source.json", lastSourceJson(source))
    }

    fun log(text: String) {
        checkMainThread()
        playbackLog.update(LogEvent.Add(LogEntry(System.currentTimeMillis() / 1000.0 - 978307200.0,
            logTextWithoutSecrets(text))))
        logState.value = playbackLog.view()
        save("playback-log.json", playbackLog.toJson())
    }

    fun logText(): String {
        checkMainThread()
        return playbackLog.text()
    }

    fun clearLog() {
        checkMainThread()
        playbackLog.update(LogEvent.Clear)
        logState.value = playbackLog.view()
        save("playback-log.json", playbackLog.toJson())
    }

    fun setEndAction(action: QueueEndAction) {
        checkMainThread()
        settings.set(action)
        actionState.value = action
    }

    fun newItems(items: List<FeedPageItem>): List<QueueItem> {
        checkMainThread()
        return items.map { queueItem(it, UUID.randomUUID().toString()) }
    }

    /** Reads the index feed title of a song feed through the release page model (musicindex ADR 0146). */
    private fun feedTitleReader(indexBase: () -> String, language: StateFlow<String>): suspend (String, MediumGroup) -> String? {
        val http = listHttp(HttpUrlConnectionTransport())
        val scope = CoroutineScope(SupervisorJob())
        val events = Dispatchers.Default.limitedParallelism(1)
        return { guid, group -> readFeedTitle(guid, group, http, SystemClock::elapsedRealtime, scope, events, Dispatchers.IO, indexBase(), language) }
    }

    /** Gets the answer of the feed read of a queue play. The model gives the body to the lib decode. */
    private suspend fun fetchPlayFeed(url: String): HttpResult? = withContext(Dispatchers.IO) {
        try {
            HttpUrlConnectionTransport().get(url, "application/json", 30.0, Abort())
        } catch (_: IOException) {
            null
        }
    }

    private fun read(name: String): ByteArray? = runCatching { files.read(name) }.getOrNull()
    private fun save(name: String, bytes: ByteArray) {
        serial.execute {
            runCatching { files.write(name, bytes) }.onFailure { Log.e("Rainbrook", "Cannot save $name", it) }
        }
    }
    private fun checkMainThread() = check(Looper.myLooper() == Looper.getMainLooper())
}


internal suspend fun readPlayingTrack(url: String, playId: String, fetch: suspend (String) -> HttpResult?): TrackRead? {
    val answer = fetch(url)?.takeIf { it.status == 200 } ?: return null
    return TrackRead(boostReadTrackValue(answer.body, playId), readTrackMedia(answer.body))
}

internal class LibraryPlayTime(
    private val clock: AudioClock = AudioClock(),
    private val send: (LibraryEvent.Played) -> Unit,
) {
    private var mediaId: String? = null
    private var trackGuid: String? = null
    private var durationMs: Long? = null
    private var sentMs = 0L

    fun update(item: MediaItem?, playing: Boolean, duration: Long, itemChanged: Boolean = false) {
        if (itemChanged || item?.mediaId != mediaId) {
            stop()
            mediaId = item?.mediaId
            trackGuid = item?.queueTrackGuid()
        }
        if (trackGuid == null) return
        if (duration > 0) durationMs = duration
        clock.playing(playing)
        val now = clock.milliseconds()
        if (!playing || now - sentMs >= 10_000L) sendTime(now)
    }

    fun stop() {
        clock.playing(false)
        sendTime(clock.milliseconds())
        mediaId = null
        trackGuid = null
        durationMs = null
    }

    private fun sendTime(now: Long) {
        val guid = trackGuid ?: return
        val elapsed = now - sentMs
        if (elapsed <= 0) return
        sentMs = now
        send(LibraryEvent.Played(guid, elapsed.toULong(), durationMs?.toULong()))
    }
}
