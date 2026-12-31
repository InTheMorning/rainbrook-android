package org.rainbrook.rainbrook.boost

import android.util.Log
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.*
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import org.rainbrook.rainbrook.BuildValues
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.player.AudioClock
import org.rainbrook.rainbrook.player.firstSource
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.NodeOptionsOwner
import uniffi.musicindex_ffi.*

data class TrackRead(val value: BoostTrackValue?, val media: TrackMedia? = null)

data class ManualBoostOutcome(val text: BoostText?, val entryId: String?)

/**
 * The record inputs of an on-demand play at the moment that the boost sheet opened (Rainbrook ADR 0047 §The payment).
 * A source that starts while the sheet is open does not change them. [position] is null for a song of an episode.
 */
data class OnDemandBoostRecord(val show: BoostShow?, val position: Double?, val feedTitle: String?)

data class EpisodeBoostSheetState(
    val target: ManualBoostTarget? = null,
    val loading: Boolean = false,
    val record: OnDemandBoostRecord? = null,
)

class EpisodeBoostSheet internal constructor(
    internal val playId: String,
    private val episode: QueueItem,
    internal val position: Double,
    val overrideTargets: List<Pair<BoostOverrideTarget, String>>,
    private val release: (EpisodeBoostSheet) -> Unit,
) {
    private val mutableState = MutableStateFlow(EpisodeBoostSheetState())
    val state = mutableState.asStateFlow()
    private var note: ((String) -> String?)? = null
    internal var resolved = false
        private set
    internal val hasNote get() = note != null

    internal fun update(result: EpisodeBoost, note: ((String) -> String?)?) {
        if (resolved) return
        resolved = result is EpisodeBoost.Ready
        this.note = note
        mutableState.value = when (result) {
            is EpisodeBoost.Ready -> EpisodeBoostSheetState(result.target,
                record = OnDemandBoostRecord(result.show, position.takeUnless { isSong(result.target) },
                    (result.target as? ManualBoostTarget.OnDemand)?.payload?.podcastName))
            EpisodeBoost.Reading -> EpisodeBoostSheetState(loading = true)
            EpisodeBoost.Failed -> EpisodeBoostSheetState()
        }
    }

    private fun isSong(target: ManualBoostTarget?) =
        target is ManualBoostTarget.OnDemand && !target.payload.isOfItem(episode)

    fun note(language: String): String? = note?.invoke(language)

    fun close() {
        note = null
        release(this)
    }
}

data class AutoBoostHeartState(
    val enabled: Boolean,
    val amount: AutoBoostAmount,
    val hasValue: Boolean?,
    val playedSeconds: Double,
    val thresholdSeconds: Double,
    val reduceMotion: Boolean,
    val usesSongCount: Boolean = false,
) {
    fun heart(language: String): AutoBoostHeart =
        autoBoostHeart(enabled, amount, hasValue, playedSeconds, thresholdSeconds, reduceMotion, language)

    fun songLine(language: String): String? = if (usesSongCount) {
        autoBoostLineBefore(enabled, amount, hasValue, playedSeconds, thresholdSeconds, language)
    } else null
}

/**
 * The inputs of the player info menu that the play gives (Rainbrook ADR 0048 items 49 to 51). The lib selects the
 * groups and the entries from them (musicindex ADR 0117 R-CORE-1).
 */
data class PlayInfo(
    val song: TrackSong?,
    val feedGuid: String?,
    val feed: PlayFeed?,
    val supportLinks: List<RelaySupportLink>,
    val group: MediumGroup = song?.group ?: MediumGroup.MUSIC,
    val songFeed: PlayerSongFeed? = null,
    val songFeedAnswer: PlayFeed? = null,
    val isLiveStream: Boolean = false,
    val trackGuid: String? = null,
) {
    fun menu(trackTitle: String, station: InfoMenuStation?, language: String): InfoMenuState =
        infoMenuState(InfoMenuInput(group, song, trackTitle, feedGuid, feed, supportLinks, station), language)

    fun lines(title: String, artist: String?, showingEpisodeSong: Boolean = false): PlayerLines {
        val lines = playerLines(PlayerLinesInput(songFeed, title, artist.orEmpty(), isLiveStream, songFeedAnswer, trackGuid))
        return if (showingEpisodeSong) lines.copy(title = null, titleAccent = false, artist = null, artistAccent = false)
        else lines
    }

    fun albumText(streamAlbum: String?): String? {
        val text = if (isLiveStream) streamAlbum else songFeed
            ?.takeIf { it.group == MediumGroup.MUSIC && !isPrivateKey(it.feedGuid) }
            ?.let { song -> songFeedAnswer?.takeIf { it.feedGuid == song.feedGuid }?.title }
        return text?.takeIf { it.isNotBlank() }
    }

    /** The Library item of the player Library state control: the same song as the menu (ADR 0048 item 51). */
    val libraryItem: LibraryItem.Track?
        get() = song?.let { LibraryItem.Track(it.feedGuid, it.itemGuid, it.group) }

    companion object {
        val NONE = PlayInfo(null, null, null, emptyList())
    }
}

/** A song of an episode has its own feed GUID and item GUID, not those of the episode. */
private fun RelayValuePayload.isOfItem(item: QueueItem) = feedGuid == item.feedGuid && itemGuid == item.trackGuid

/** The station of the info menu, with the first stream source of the row as the lib reads it. */
fun infoMenuStation(row: StationRow) = InfoMenuStation(row.name, row.kind, firstSource(row.candidates))

/** The activity and the service use this model on the main thread. */
class AutoBoostModel(
    val clock: AudioClock,
    private val settings: BoostSettingsStorage,
    private val overrides: BoostOverrideStorage,
    private val limits: SpendingLimitStorage,
    private val recordStore: DailySongRecordStore,
    private val logger: (String) -> Unit = { Log.i("Rainbrook", it); Unit },
    private val walletText: suspend () -> String? = { null },
    private val pay: suspend (BoostPayer, String) -> List<BoostPartResult> = { _, _ -> emptyList() },
    /** The name of the selected station, for the override rows. A boost record never uses it (musicindex ADR 0146). */
    private val stationName: () -> String? = { null },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    /**
     * Gets the answer of a feed read at the URL from the lib: the feed of a queue play, of a live item or of a payload.
     * Null means that the request failed.
     */
    private val fetchPlayFeed: suspend (url: String) -> HttpResult? = { null },
    /** The lib selection of the support links of the Info menu (musicindex ADR 0117 R-CORE-1). */
    private val supportLinks: (queuePlay: Boolean, track: RelayTrackDisplay?, valueEnded: Boolean) -> List<RelaySupportLink> =
        ::infoMenuSupportLinks,
    private val readTrack: suspend (url: String, playId: String) -> TrackRead? = { _, _ -> null },
    private val onTrackMedia: (playId: String, TrackMedia) -> Unit = { _, _ -> },
    private val libraryTrack: (feedGuid: String, trackGuid: String) -> LibraryTrack? = { _, _ -> null },
    history: BoostHistoryStorage = object : BoostHistoryStorage {
        override suspend fun read(): List<BoostHistoryEntry> = emptyList()
        override fun write(entries: List<BoostHistoryEntry>) = Unit
    },
    private val retryDelaysMs: List<Long> = listOf(60_000, 600_000),
    private val now: () -> Long = { Instant.now().epochSecond },
    private val indexBase: () -> String = ::defaultNode,
    private val episodeLanguage: StateFlow<String> = MutableStateFlow("en"),
    private val episodeHttp: ListHttp = { _, _, _ -> HttpResult(0, ByteArray(0)) },
    private val episodeIo: CoroutineDispatcher = Dispatchers.IO,
    private val episodeClock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val appVersion: String? = BuildValues.current.version,
    private val nodeOptions: NodeOptionsOwner? = null,
) {
    /** The value read of a play. The lib object [playValues] keeps the value (ADR 0047). */
    private class PlayRecord(val source: PlaySource) {
        var read: Job? = null
        var position = 0.0
        var hasSongRanges = false
        var ended = false
    }

    private data class SongSettings(
        val enabled: Boolean,
        val amount: AutoBoostAmount,
        val defaultAmount: Long,
        val minimumPlaySeconds: Long,
        val oncePerDay: Boolean,
        val day: String,
        val sender: BoostSender,
    )

    private val episodes = mutableMapOf<String, EpisodePlaySongs<SongSettings>>()
    private var episodeSheet: EpisodeBoostSheet? = null
    private var currentSong: CurrentSong? = null
    private val playRecords = mutableMapOf<String, PlayRecord>()
    /** The value of each on-demand play from its start to its boost moment (musicindex api task 061, ADR 0047). */
    private val playValues = BoostPlayValues()
    /**
     * The queue item, its feed read and its answer on songs. They stay after the boost decision, until the play ends.
     * [privateTrack] is the Library track at the start of a private play.
     */
    private class PlaySource(val item: QueueItem, val privateTrack: LibraryTrack?) {
        var feed: PlayFeed? = null
        /** The lib gives `null` when the answer does not tell whether an episode has songs. */
        var hasSongs: Boolean? = privateTrack?.hasSongs
    }
    private val playSources = mutableMapOf<String, PlaySource>()
    /**
     * The plays of private feeds. A private feed can have the GUID of a public feed, so a boost of these plays takes no
     * feed URL. The set stays after the play, because a sheet can send after the end.
     */
    private val privatePlays = mutableSetOf<String>()
    private val mutablePlayInfo = MutableStateFlow(PlayInfo.NONE)
    val playInfo = mutablePlayInfo.asStateFlow()
    private var currentPlay: CurrentPlay? = null
    private var lastDemandPlayId: String? = null
    private var resultLine: BoostText? = null
    private val mutableAutoBoostLine = MutableStateFlow<BoostText?>(null)
    val autoBoostLine = mutableAutoBoostLine.asStateFlow()

    private var playing = PlayingShowSource()
    private var liveFeed: PlayFeed? = null
    private var liveFeedRead: Job? = null
    private var keptShowTitle: String? = null
    private val boostFeeds = BoostFeeds(::playFeed, scope, { indexBase() }) { mutablePlayInfo.value = playInfo(currentPlay) }
    /** The visit to a song that got its feed read. */
    private var songFeedVisit: String? = null
    private val heartMark = AutoBoostHeartMark()
    private var shownPlayId: String? = null
    var reservedSats = 0L
        private set
    private val mutableStatus = MutableStateFlow<BoostText?>(null)
    val status = mutableStatus.asStateFlow()
    private val mutablePulseCount = MutableStateFlow(0L)
    val pulseCount = mutablePulseCount.asStateFlow()
    private val mutableMark = MutableStateFlow(false)
    val mark = mutableMark.asStateFlow()
    private val trigger = BoostTrigger()
    private val pairing = BoostPairing()
    private val paidBlocks = mutableSetOf<String>()
    private val songRecord = recordStore.read().also(recordStore::write)
    private var currentTrack: RelayTrackDisplay? = null
    private var currentValueEnded = false
    private var reduceMotion = false
    var newestDecision: BoostDecision? = null
        private set
    private val mutableManualTarget = MutableStateFlow<ManualBoostTarget?>(null)
    val manualTarget = mutableManualTarget.asStateFlow()
    private val mutableCanOpenManual = MutableStateFlow(false)
    val canOpenManual = mutableCanOpenManual.asStateFlow()
    private val historyStore = history
    private val mutableHistory = MutableStateFlow(emptyList<BoostHistoryEntry>())
    private var historyLoaded = false
    val history = mutableHistory.asStateFlow()
    private val mutableRetrying = MutableStateFlow(emptySet<String>())
    val retrying = mutableRetrying.asStateFlow()

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val stored = historyStore.read()
            val session = mutableHistory.value
            val merged = boostHistoryMerge(session, stored)
            historyLoaded = true
            mutableHistory.value = merged
            if (session.isNotEmpty()) historyStore.write(merged)
        }
    }

    fun manualPreview(target: ManualBoostTarget?, amountSats: Long): ManualBoostPreview =
        when (val decision = boostDecideManual(amountSats, target, pairing)) {
            is BoostDecision.Pay -> boostManualPreview(amountSats, decision.payload.destinations, decision.payload.episodePart)
            is BoostDecision.Skip -> boostManualPreview(0, emptyList())
        }

    /** The override rows of the boost sheet, each with the name that the override sheet shows. */
    fun manualOverrideTargets(target: ManualBoostTarget): List<Pair<BoostOverrideTarget, String>> {
        if (target is ManualBoostTarget.OnDemand) {
            val value = currentPlay?.let { playValues.value(it.playId) } ?: return emptyList()
            return if (target == manualTarget.value) listOf(value.release to value.releaseName) else emptyList()
        }
        target as ManualBoostTarget.Station
        val decision = boostDecideManual(settings.amountSats, target, pairing)
        val title = target.track.title
        val album = target.track.album
        return listOfNotNull(
            (decision as? BoostDecision.Pay)?.payload?.feedGuid?.let { BoostOverrideTarget.Release(it) to (album ?: title) },
            playing.stationId?.let { BoostOverrideTarget.Station(it) to (stationName() ?: title) },
        )
    }

    /**
     * The payment target of a boost sheet. A station target becomes an on-demand target with the payload of this
     * moment, so a payload that leaves the pairing cache while the sheet is open does not change Send into a skip.
     */
    fun pinnedManualTarget(target: ManualBoostTarget): ManualBoostTarget = when (target) {
        is ManualBoostTarget.Station -> pairing.payload(target.track)
            ?.let { ManualBoostTarget.OnDemand(target.track.title, target.track.artist, it) } ?: target
        is ManualBoostTarget.OnDemand -> target
    }

    /**
     * The record inputs of the track or the episode that plays now, for a sheet that opens with [target]. Null for a
     * station and a live item. The player gives a newer position than the last tick, for its current item only.
     */
    fun onDemandRecord(target: ManualBoostTarget, mediaId: String?, positionSeconds: Double?): OnDemandBoostRecord? {
        val play = currentPlay ?: return null
        // The event GUID of an on-demand payload is the play identity.
        if ((target as? ManualBoostTarget.OnDemand)?.payload?.eventGuid != play.playId) return null
        val position = positionSeconds?.takeIf { mediaId == "queue:" + play.itemId && it.isFinite() }
            ?: playRecords[play.playId]?.position
        return OnDemandBoostRecord(null, position, playValues.value(play.playId)?.releaseName)
    }

    /** Runs a manual send in the scope of this model, so that a closed activity does not stop a payment. */
    fun launchManual(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    suspend fun sendManualBoost(
        target: ManualBoostTarget?, amountSats: Long, message: String, senderName: String,
        onDemand: OnDemandBoostRecord? = null,
    ): ManualBoostOutcome {
        val decision = boostDecideManual(amountSats, target, pairing)
        if (decision is BoostDecision.Skip) {
            val text = BoostText.Skip(decision.reason).takeIf { it.text("en") != null }
            return ManualBoostOutcome(text, null)
        }
        decision as BoostDecision.Pay
        val sender = sender(message, senderName)
        reservedSats += amountSats
        logger("Manual boost started: $amountSats sats, ${decision.parts.size} parts")
        val (parts, text) = try {
            val uri = walletText()
            if (uri == null) {
                val text = BoostText.NoWallet
                mutableStatus.value = text
                return ManualBoostOutcome(text, null)
            }
            mutablePulseCount.value += 1
            val context = if (onDemand == null) context(BoostAction.BOOST, decision.payload, position = null)
                else context(BoostAction.BOOST, decision.payload, onDemand.position, onDemand.show, onDemand.feedTitle)
            val parts = pay(BoostPayer.pay(decision.parts, decision.payload, amountSats, sender, context), uri)
            val counts = boostResultSummary(parts)
            boostSpentSats(counts).takeIf { it > 0 }?.let { limits.record(it) }
            val text = BoostText.Status(counts)
            mutableStatus.value = text
            parts to text
        } finally {
            reservedSats -= amountSats
            logger("Manual boost done")
            refresh()
        }
        val (title, artist) = when (val paidTarget = checkNotNull(target)) {
            is ManualBoostTarget.Station -> paidTarget.track.title to paidTarget.track.artist
            is ManualBoostTarget.OnDemand -> paidTarget.title to paidTarget.artist
        }
        val id = addHistoryEntry(BoostEntryKind.MANUAL, title, artist, amountSats, sender.message, parts)
        return ManualBoostOutcome(text, id)
    }

    private fun addHistoryEntry(
        kind: BoostEntryKind,
        title: String,
        artist: String?,
        amountSats: Long,
        message: String?,
        parts: List<BoostPartResult>,
    ): String {
        val entry = BoostHistoryEntry(UUID.randomUUID().toString().uppercase(), now(), kind, title,
            artist?.takeIf { it.isNotEmpty() }, amountSats, message, parts)
        saveHistory(boostHistoryAdd(history.value, entry))
        if (boostEntryHasRetryableParts(entry)) {
            scope.launch {
                for ((index, waitMs) in retryDelaysMs.withIndex()) {
                    delay(waitMs)
                    if (!retryEntry(entry.id, index + 1)) break
                }
            }
        }
        return entry.id
    }

    private fun saveHistory(entries: List<BoostHistoryEntry>) {
        mutableHistory.value = entries
        if (historyLoaded) historyStore.write(entries)
    }

    suspend fun retry(entryId: String) {
        retryEntry(entryId, automaticAttempt = null)
    }

    fun launchRetry(entryId: String) {
        scope.launch { retry(entryId) }
    }

    private suspend fun retryEntry(id: String, automaticAttempt: Int?): Boolean {
        val entry = history.value.firstOrNull { it.id == id } ?: return false
        if (!boostEntryHasRetryableParts(entry)) return false
        val attempt = automaticAttempt?.let { "automatic $it" } ?: "manual"
        if (id in retrying.value) {
            logger("Boost retry skipped ($attempt). A retry is in progress.")
            return true
        }
        mutableRetrying.value += id
        try {
            val amount = boostEntryRetryableSats(entry)
            if (automaticAttempt != null && entry.kind == BoostEntryKind.AUTO) {
                val day = limits.today()
                val limit = spendingLimitRecording(limits.limit(day), reservedSats, day)
                if (!spendingLimitPermits(limit, amount, day)) {
                    spendingLimitRemaining(limit, day)?.let { remaining ->
                        mutableStatus.value = BoostText.Skip(BoostSkipReason.OverDailyLimit(remaining))
                        logger("Boost retry stopped ($attempt). The amount exceeds the daily limit.")
                        return false
                    }
                }
            }
            reservedSats += amount
            try {
                val uri = walletText()
                if (uri == null) {
                    mutableStatus.value = BoostText.NoWallet
                    logger("Boost retry stopped ($attempt). There is no wallet.")
                    return false
                }
                logger("Boost retry started ($attempt) for ${boostEntryRetryableCount(entry)} parts and $amount sats.")
                val newParts = pay(BoostPayer.retry(entry.parts), uri)
                boostRetrySpentSats(entry.parts, newParts).takeIf { it > 0 }?.let { limits.record(it) }
                val updated = entry.copy(parts = newParts)
                saveHistory(boostHistoryUpdate(history.value, updated))
                val result = boostResultSummary(newParts)
                mutableStatus.value = BoostText.Retry(result)
                if (entry.kind == BoostEntryKind.AUTO) {
                    heartMark.record(boostResultFailed(result), null, shownPlayId)
                    refresh()
                }
                return boostEntryHasRetryableParts(updated)
            } finally {
                reservedSats -= amount
            }
        } finally {
            mutableRetrying.value -= id
        }
    }

    private fun emptyHeart() = AutoBoostHeartState(false, AutoBoostAmount.NotPermitted, null, 0.0, 0.0, reduceMotion)
    private val mutableHeart = MutableStateFlow(emptyHeart())
    val heart = mutableHeart.asStateFlow()

    fun icyText(text: String, track: RelayTrackDisplay?) {
        trigger.setStationsAndLiveItems(settings.stationsAndLiveItems)
        val candidateId = trigger.running()?.id
        trigger.receiveText(text, track, clock.seconds())?.let { decide(it, candidateId) }
        refresh()
    }

    fun socketKey(action: RelaySongKeyAction, track: RelayTrackDisplay) {
        when (action) {
            is RelaySongKeyAction.Give -> icyText(action.value, track)
            is RelaySongKeyAction.Restart -> { streamChanged(); icyText(action.value, track) }
            RelaySongKeyAction.None -> Unit
        }
    }

    fun selectedTrack(track: RelayTrackDisplay?, valueEnded: Boolean) {
        trigger.setStationsAndLiveItems(settings.stationsAndLiveItems)
        val candidateId = trigger.running()?.id
        trigger.selectedTrack(track, clock.seconds())?.let { decide(it, candidateId) }
        currentTrack = track
        currentValueEnded = valueEnded
        refresh()
    }

    fun payload(payload: RelayValuePayload, audioAt: Double? = null, liveAt: Double? = null) {
        keptShowTitle = boostKeptShowTitle(keptShowTitle, payload)
        boostFeeds.payload(payload)
        pairing.receive(payload, audioAt, liveAt)
        refresh()
    }

    fun hearPayloads(now: Double) { pairing.hear(now); refresh() }
    fun nextAudioTime(): Double? = pairing.nextAudioTime()
    fun positionJumped() { trigger.endSession(); pairing.positionJumped(); refresh() }
    fun positionLost() { trigger.endSession(); pairing.positionLost(); refresh() }
    fun streamChanged() { trigger.endSession(); refresh() }
    /**
     * The service gives the source of each new media item. A different source is a new stream, so the model removes
     * the kept show payload title (musicindex ADR 0146 R-BOOSTSONG-2 item 4).
     */
    fun playingSource(source: PlayingShowSource) {
        val sourceChanged = source != playing
        if (sourceChanged) keptShowTitle = null
        val liveChanged = source.liveFeedGuid != playing.liveFeedGuid || source.liveGroup != playing.liveGroup
        playing = source
        if (!liveChanged) {
            if (sourceChanged) mutablePlayInfo.value = playInfo(currentPlay)
            return
        }
        liveFeedRead?.cancel()
        liveFeed = null
        val guid = source.liveFeedGuid
        val group = source.liveGroup
        // The iPhone TrackInfoModel.updateInfoFeed reads the feed of a live item as for a queue play.
        if (guid != null && group != null) liveFeedRead = scope.launch {
            val read = playFeed(guid, group)
            boostFeeds.keep(guid, read)
            if (playing.liveFeedGuid == guid && playing.liveGroup == group) {
                liveFeed = read
                refresh()
            }
        }
        refresh()
    }

    // musicindex ADR 0149 R-PODSEARCH-5 item 4: the lib gives the feed URL in the group of the item.
    private suspend fun playFeed(feedGuid: String, group: MediumGroup): PlayFeed? {
        val index = indexBase()
        // musicindex ADR 0117 R-CORE-1: only an answer with the status 200 goes to the lib decode.
        return playFeedUrl(index, feedGuid, group)?.let { fetchPlayFeed(it) }
            ?.takeIf { it.status == 200 }?.let { readPlayFeed(it.body) }
    }

    /** The show comes from the source that plays, never from the selected station (musicindex ADR 0146 R-BOOSTSONG-2). */
    private fun context(
        action: BoostAction,
        payload: RelayValuePayload,
        position: Double?,
        show: BoostShow? = boostShow(playing.liveItemTitle, keptShowTitle, playing.stationName),
        feedTitle: String? = boostFeeds.title(payload.feedGuid),
    ) = BoostContext(action, UUID.randomUUID().toString(), show, feedTitle,
        // The event GUID of an on-demand payload is the play identity.
        boostFeeds.feed(payload.feedGuid).takeUnless { payload.eventGuid in privatePlays }, position)

    fun sessionEnded() {
        keptShowTitle = null
        trigger.endSession()
        pairing.clear()
        paidBlocks.clear()
        currentTrack = null
        currentValueEnded = false
        refresh()
    }

    private fun amount(track: RelayTrackDisplay?, inScope: Boolean): AutoBoostAmount = boostOverrideAmount(
        overrides.read(), inScope,
        track?.let { pairing.payload(it)?.feedGuid }?.let { BoostOverrideTarget.Release(it) },
        // Operator choice of 2026-12-18: the station target is the station that plays, never the selected station.
        playing.stationId?.let { BoostOverrideTarget.Station(it) }, settings.amountSats,
    )

    fun startOnDemandPlay(
        playId: String, item: QueueItem, position: Double = 0.0, onSongs: (EpisodePlayerSongs) -> Unit = {},
    ) {
        // The read can always start here, so the start comes first. Only the first start of a play gives true.
        if (!playValues.start(playId)) {
            // A new player of the same play needs the songs also.
            episodes[playId]?.let(onSongs)
            return
        }
        // The Library is empty here after the activity ends, so the play keeps the track of its start.
        val privateTrack = if (isPrivateKey(item.feedGuid)) libraryTrack(item.feedGuid, item.trackGuid) else null
        val source = PlaySource(item, privateTrack)
        val record = PlayRecord(source).apply { this.position = position }
        playRecords[playId] = record
        playSources[playId] = source
        if (isPrivateKey(item.feedGuid)) {
            privatePlays.add(playId)
            val payload = try {
                privateTrack?.let { privateValuePayload(it, playId) }
            } catch (_: LibraryBindingException) {
                null
            }
            playValues.readLibrary(playId, item.feedGuid, item.title, privateTrack?.releaseTitle, payload)
            refresh()
            return
        }
        // The service gives `currentPlay` before this start, so the info of the play is ready only now.
        refresh()
        val index = indexBase()
        record.read = scope.launch {
            val feed = async {
                playFeed(item.feedGuid, item.group).also {
                    source.feed = it
                    boostFeeds.keep(item.feedGuid, it)
                    mutablePlayInfo.value = playInfo(currentPlay)
                }
            }
            val value = boostTrackValueUrl(index, item.feedGuid, item.trackGuid, item.group)
                ?.let { readTrack(it, playId) }
                ?.also { answer -> answer.media?.let { onTrackMedia(playId, it) } }
                ?.value
            source.hasSongs = value?.hasSongs
            if (value != null && value.splits.isNotEmpty()) {
                val events = scope.coroutineContext[ContinuationInterceptor] as? CoroutineDispatcher ?: Dispatchers.Main.immediate
                val songs = EpisodePlaySongs.create<SongSettings>(index, value, playId, scope, events, episodeLanguage,
                    episodeHttp, episodeIo, episodeClock,
                    nodeOptions?.viewsFor(index) ?: flowOf(null),
                    nodeOptions?.processStarted ?: MutableStateFlow(false))
                if (songs != null) {
                    record.hasSongRanges = songs.ranges.isNotEmpty()
                    if (record.ended) songs.close()
                    else {
                        episodes[playId] = songs
                        songs.move(record.position)
                        onSongs(songs)
                        songs.start { episodeUpdated(playId) }
                        refresh()
                    }
                }
            }
            playValues.readFeed(playId, item.feedGuid, item.title, feed.await(), value?.payload)
            refresh()
        }
    }

    fun onDemandPosition(playId: String, position: Double) {
        if (!position.isFinite()) return
        val record = playRecords[playId] ?: return
        if (record.position == position) return
        record.position = position
        episodes[playId]?.move(position)
        if (currentPlay?.playId == playId) refresh()
    }

    fun openEpisodeBoost(mediaId: String? = null, positionSeconds: Double? = null): EpisodeBoostSheet? {
        val play = currentPlay ?: return null
        val record = playRecords[play.playId] ?: return null
        val songs = episodes[play.playId] ?: return null
        if (mediaId == "queue:" + play.itemId && positionSeconds != null) {
            onDemandPosition(play.playId, positionSeconds)
        }
        val position = record.position
        when (val result = songs.manual(position, episodeLanguage.value)) {
            EpisodeBoost.Reading -> return null
            is EpisodeBoost.Ready -> if (result.target == null) return null
            EpisodeBoost.Failed -> Unit
        }
        episodeSheet?.close()
        val targets = playValues.value(play.playId)?.let { listOf(it.release to it.releaseName) }.orEmpty()
        val sheet = EpisodeBoostSheet(play.playId, record.source.item, position, targets, ::closeEpisodeSheet)
        episodeSheet = sheet
        songs.sheetOpened(position)
        updateEpisodeSheet(sheet, songs)
        refresh()
        return sheet
    }

    private fun closeEpisodeSheet(sheet: EpisodeBoostSheet) {
        if (episodeSheet !== sheet) return
        episodeSheet = null
        removeEpisodeIfDone(sheet.playId)
    }

    private fun updateEpisodeSheet(sheet: EpisodeBoostSheet, songs: EpisodePlaySongs<SongSettings>) {
        if (sheet.resolved) return
        val result = songs.manual(sheet.position, episodeLanguage.value)
        val note: ((String) -> String?)? = if (result is EpisodeBoost.Ready && result.note != null) {
            { language -> (songs.manual(sheet.position, language) as? EpisodeBoost.Ready)?.note }
        } else null
        sheet.update(result, note)
    }

    private fun episodeUpdated(playId: String) {
        val songs = episodes[playId] ?: return
        episodeSheet?.takeIf { it.playId == playId }?.let { updateEpisodeSheet(it, songs) }
        readSongFeed()
        payEpisodeVisits(playId, songs)
        refresh()
    }

    /**
     * Reads the feed of the song that plays, before its boost. The model gets each position, so it sends one read for
     * each visit to a song, also after a failed read.
     */
    private fun readSongFeed() {
        val song = currentSong ?: return
        if (song.playId == songFeedVisit) return
        val payload = currentPlay?.let { episodes[it.playId] }?.songPayload(song) ?: return
        songFeedVisit = song.playId
        boostFeeds.payload(payload)
    }

    private fun removeEpisodeIfDone(playId: String) {
        val songs = episodes[playId] ?: return
        if (!songs.canRemove) return
        val sheet = episodeSheet?.takeIf { it.playId == playId }
        // The sheet needs the binding to give the note in the current language.
        if (sheet != null && (sheet.state.value.target == null || sheet.hasNote)) return
        episodes.remove(playId)?.close()
    }

    fun currentPlay(play: CurrentPlay?, song: CurrentSong? = null) {
        currentSong = song
        if (play != null && play.playId != lastDemandPlayId) {
            resultLine = null
        }
        if (play != null) lastDemandPlayId = play.playId
        currentPlay = play
        playSources.keys.retainAll { it == play?.playId || it in playRecords }
        readSongFeed()
        refresh()
    }

    fun onSongMoment(playId: String, split: UInt, moment: PlayMoment) {
        val songs = episodes[playId] ?: return
        val record = playRecords[playId] ?: return
        val amount = onDemandAmount(playValues.value(playId), record.source, isKnownSong = true)
        songs.songLeft(split, moment, SongSettings(settings.isEnabled, amount, settings.amountSats,
            settings.minimumPlaySeconds, settings.oncePerSongEachDay, limits.today(), autoSender()))
        payEpisodeVisits(playId, songs)
    }

    private fun payEpisodeVisits(playId: String, songs: EpisodePlaySongs<SongSettings>) {
        for (payment in songs.takePayments()) {
            val kept = payment.context
            if (kept.day != limits.today()) continue
            val decision = boostDecideOnDemand(kept.enabled, kept.amount, payment.payload, paidBlocks.toList(),
                spendingLimitRecording(limits.limit(kept.day), reservedSats, kept.day), kept.day, payment.moment,
                kept.minimumPlaySeconds, if (kept.oncePerDay) songRecord else null)
            completeAutoBoost(decision, (kept.amount as? AutoBoostAmount.Amount)?.sats ?: kept.defaultAmount,
                kept.day, payment.payload.title, payment.artist, payment.moment.playId, position = null, onDemand = true,
                feedTitle = payment.payload.podcastName, show = payment.show, sender = kept.sender,
                oncePerDay = kept.oncePerDay, enabled = kept.enabled)
        }
        removeEpisodeIfDone(playId)
    }

    fun onDemandMoment(moment: PlayMoment) {
        if (!playValues.moment(moment.playId)) return
        val record = playRecords[moment.playId] ?: return
        record.ended = true
        // The position of the boost moment, not of the end of the value read.
        val position = record.position
        episodes[moment.playId]?.let {
            it.end()
            payEpisodeVisits(moment.playId, it)
        }
        scope.launch {
            record.read?.join()
            val value = playValues.end(moment.playId)
            if (!record.hasSongRanges) {
                val amount = onDemandAmount(value, record.source)
                val day = limits.today()
                val decision = boostDecideOnDemand(settings.isEnabled, amount, value?.payload, paidBlocks.toList(),
                    spendingLimitRecording(limits.limit(day), reservedSats, day), day, moment,
                    settings.minimumPlaySeconds, if (settings.oncePerSongEachDay) songRecord else null)
                completeAutoBoost(decision, (amount as? AutoBoostAmount.Amount)?.sats ?: settings.amountSats,
                    day, record.source.item.title, record.source.item.artist, moment.playId, position, onDemand = true,
                    feedTitle = value?.releaseName)
            }
            playRecords.remove(moment.playId)
            refresh()
        }
    }

    /** The lib decides on the permission before an override applies (Rainbrook ADR 0047 §Where auto-boost applies). */
    private fun onDemandAmount(value: BoostPlayValue?, source: PlaySource?, isKnownSong: Boolean = false): AutoBoostAmount {
        if (source == null) return AutoBoostAmount.NotPermitted
        val permitted = boostOnDemandPermitted(source.item.feedGuid, source.item.group,
            source.privateTrack?.medium, source.hasSongs, settings.episodesWithoutSongs, isKnownSong)
        val release = value?.release ?: source.item.feedGuid.takeIf { isKnownSong }?.let(::boostOnDemandTarget)
        return boostOverrideAmount(overrides.read(), permitted, release, null, settings.amountSats)
    }

    private fun sender(message: String, name: String) =
        BoostSender(message.ifEmpty { null }, name.ifEmpty { null }, boostDefaultAppName(), appVersion)

    private fun autoSender() = sender(settings.message, settings.senderName)

    private fun decide(completed: BoostCompleted, candidateId: String?) {
        // ADR 0047 §The limits: the disabled check comes first, so an override gives no text while auto-boost is off.
        val amount = when (val value = amount(completed.track, completed.inScope)) {
            is AutoBoostAmount.Amount -> value
            is AutoBoostAmount.Never -> {
                skipped(BoostSkipReason.Never(value.target))
                return
            }
            AutoBoostAmount.NotPermitted -> {
                skipped(BoostSkipReason.OutOfScope)
                return
            }
        }
        val day = limits.today()
        val decision = boostDecide(settings.isEnabled, amount.sats, completed.track, pairing, paidBlocks.toList(),
            spendingLimitRecording(limits.limit(day), reservedSats, day), day, completed.playedSeconds,
            settings.minimumPlaySeconds, completed.inScope, if (settings.oncePerSongEachDay) songRecord else null)
        completeAutoBoost(decision, amount.sats, day, completed.track?.title, completed.track?.artist, candidateId,
            position = null)
    }

    private fun completeAutoBoost(
        decision: BoostDecision,
        sats: Long,
        day: String,
        title: String?,
        artist: String?,
        playId: String?,
        position: Double?,
        onDemand: Boolean = false,
        feedTitle: String? = null,
        show: BoostShow? = null,
        sender: BoostSender = autoSender(),
        oncePerDay: Boolean = settings.oncePerSongEachDay,
        enabled: Boolean = settings.isEnabled,
    ) {
        newestDecision = decision
        when (decision) {
            is BoostDecision.Skip -> {
                val text = skipped(decision.reason, enabled)
                if (onDemand && title != null && text != null) resultLine = BoostText.Titled(title, text)
            }
            is BoostDecision.Pay -> {
                reservedSats += sats
                val context = if (onDemand) {
                    context(BoostAction.AUTO, decision.payload, position, show = show, feedTitle = feedTitle)
                } else context(BoostAction.AUTO, decision.payload, position)
                scope.launch {
                    val paidParts = try {
                        val uri = walletText()
                        if (uri == null) {
                            val text = BoostText.NoWallet
                            mutableStatus.value = text
                            if (onDemand && title != null) resultLine = BoostText.Titled(title, text)
                            heartMark.record(true, playId, currentHeartPlayId())
                            logger("Boost not paid: no wallet")
                            null
                        } else if (!startsRecord(decision.payload, day, oncePerDay)) {
                            logger("Boost skipped: an auto-boost of the same song started before")
                            null
                        } else {
                            logger("Boost started: $sats sats, ${decision.parts.size} parts")
                            mutablePulseCount.value += 1
                            val parts = pay(BoostPayer.pay(decision.parts, decision.payload, sats, sender, context), uri)
                            val result = boostResultSummary(parts)
                            // ADR 0047 §The limits: the lib gives the paid and unknown sats, rounded up.
                            boostSpentSats(result).takeIf { it > 0 }?.let { limits.record(it) }
                            mutableStatus.value = BoostText.Status(result)
                            if (onDemand && title != null) {
                                val recipients = decision.payload.destinations.mapNotNull { it.name }
                                resultLine = BoostText.After(title, sats, recipients, result)
                            }
                            heartMark.record(boostResultFailed(result), playId, currentHeartPlayId())
                            logger("Boost done: ${result.paidParts} paid, ${result.unknownParts} unknown, ${result.totalParts} total parts")
                            val addresses = parts.filter { it.kind == BoostPartKind.LIGHTNING_ADDRESS }
                            logger("Boost lightning address paths: ${addresses.count { it.path == BoostPaymentPath.KEYSEND }} keysend, ${addresses.count { it.path == BoostPaymentPath.INVOICE }} invoice")
                            parts
                        }
                    } finally {
                        reservedSats -= sats
                        refresh()
                    }
                    if (title != null && paidParts != null) {
                        addHistoryEntry(BoostEntryKind.AUTO, title, artist, sats, sender.message, paidParts)
                    }
                }
            }
        }
    }

    /**
     * Checks and adds the block and the song in one step, before the first part (Rainbrook ADR 0047 §The limits). The
     * record stays when a part fails. The wallet read comes first, because an auto-boost with no wallet did not start.
     * Returns false when a second auto-boost with the same key started during the wallet read.
     */
    private fun startsRecord(payload: RelayValuePayload, day: String, oncePerDay: Boolean): Boolean {
        val song = dailySongIdentity(payload)
        if (payload.blockGuid in paidBlocks) return false
        if (oncePerDay && song != null && songRecord.contains(song, day)) return false
        paidBlocks.add(payload.blockGuid)
        song?.let { songRecord.insert(it, day); recordStore.write(songRecord) }
        return true
    }

    private fun skipped(reason: BoostSkipReason, enabled: Boolean = settings.isEnabled): BoostText.Skip? {
        val skip = BoostText.Skip(reason)
        logger("Boost skipped: ${boostSkipLogName(reason)}")
        if (skip.text("en") == null) return null
        if (enabled) mutableStatus.value = skip
        return skip
    }

    private fun currentHeartPlayId(): String? {
        val play = currentPlay ?: return trigger.running()?.id
        return if (episodes[play.playId]?.ranges?.isNotEmpty() == true) currentSong?.playId else play.playId
    }

    fun refresh() {
        val play = currentPlay
        val record = play?.let { playRecords[it.playId] }
        val value = play?.let { playValues.value(it.playId) }
        val running = trigger.running()
        val songs = play?.let { episodes[it.playId] }
        val usesSongHeart = songs != null && songs.ranges.isNotEmpty()
        val enabled: Boolean
        val amount: AutoBoostAmount
        val hasValue: Boolean?
        val playedSeconds: Double
        val thresholdSeconds: Double
        if (play != null) {
            enabled = settings.isEnabled
            if (songs != null && usesSongHeart) {
                hasValue = songs.heartValue(currentSong)
                amount = if (hasValue == true) onDemandAmount(value, playSources[play.playId], isKnownSong = true)
                    else AutoBoostAmount.NotPermitted
                playedSeconds = currentSong?.playedSeconds ?: 0.0
                thresholdSeconds = boostThresholdSeconds(currentSong?.durationSeconds, settings.minimumPlaySeconds)
            } else {
                amount = onDemandAmount(value, playSources[play.playId])
                hasValue = playValues.hasValue(play.playId)
                playedSeconds = play.playedSeconds
                thresholdSeconds = boostThresholdSeconds(play.durationSeconds, settings.minimumPlaySeconds)
            }
            if (songs != null && record != null) {
                val manual = songs.manual(record.position, episodeLanguage.value)
                val target = (manual as? EpisodeBoost.Ready)?.target
                mutableManualTarget.value = target
                mutableCanOpenManual.value = target != null || manual == EpisodeBoost.Failed
            } else {
                mutableManualTarget.value = record?.let { playValues.manualTarget(play.playId, it.source.item.title, it.source.item.artist) }
                mutableCanOpenManual.value = mutableManualTarget.value != null
            }
        } else {
            enabled = running != null && settings.isEnabled
            amount = running?.let { amount(it.track, it.inScope) } ?: AutoBoostAmount.NotPermitted
            hasValue = running?.let { it.track?.let(pairing::payload) != null }
            playedSeconds = running?.let { boostRunningPlayedSeconds(it, clock.seconds()) } ?: 0.0
            thresholdSeconds = settings.minimumPlaySeconds.toDouble()
            mutableManualTarget.value = currentTrack?.takeIf { pairing.manualPayload(it, currentValueEnded) != null }
                ?.let { ManualBoostTarget.Station(it) }
            mutableCanOpenManual.value = mutableManualTarget.value != null
        }
        mutablePlayInfo.value = playInfo(play)
        val id = currentHeartPlayId()
        if (id != null && id != shownPlayId) {
            heartMark.playStarted(id)
            if (play == null) resultLine = null
        }
        shownPlayId = id
        mutableMark.value = heartMark.isShown()
        val hasPlay = play != null || running != null
        mutableHeart.value = if (hasPlay) {
            AutoBoostHeartState(enabled, amount, hasValue, playedSeconds, thresholdSeconds, reduceMotion, usesSongHeart)
        } else emptyHeart()
        val before = if (hasPlay) {
            BoostText.Before(enabled, amount, hasValue, playedSeconds, thresholdSeconds)
                .takeIf { it.text("en") != null }
        } else null
        mutableAutoBoostLine.value = if (play == null && running != null) before else resultLine ?: before
    }
    fun setReduceMotion(value: Boolean) { reduceMotion = value; refresh() }

    /**
     * A queue play gives its item and its feed read. A live stream gives the relay track and its song payload.
     * A live item also gives its feed read.
     */
    private fun playInfo(play: CurrentPlay?): PlayInfo {
        val links = supportLinks(play != null, currentTrack, currentValueEnded)
        if (play != null) {
            val source = playSources[play.playId] ?: return PlayInfo.NONE
            return PlayInfo(trackSongSelect(source.item, source.item.title, null), source.item.feedGuid, source.feed,
                links, source.item.group, playerSongFeed(source.item, null), source.feed,
                trackGuid = playerSongTrack(source.item, null))
        }
        val liveGuid = playing.liveFeedGuid
        val liveGroup = playing.liveGroup ?: MediumGroup.MUSIC
        val track = currentTrack
        val payload = track?.let { pairing.songPayload(it, currentValueEnded) }
        val song = track?.let { trackSongSelect(null, it.title, payload) }
        val songFeed = playerSongFeed(null, payload)
        val isLiveStream = track != null || playing != PlayingShowSource()
        if (track == null && liveGuid == null && !isLiveStream) return PlayInfo.NONE
        return PlayInfo(song, liveGuid, liveFeed, links, song?.group ?: liveGroup,
            songFeed, boostFeeds.answer(songFeed?.feedGuid), isLiveStream, playerSongTrack(null, payload))
    }
}
