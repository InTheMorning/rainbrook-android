package org.rainbrook.rainbrook.boost

import android.util.Log
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.rainbrook.rainbrook.player.AudioClock
import uniffi.musicindex_ffi.*

data class ManualBoostOutcome(val text: String, val entryId: String?)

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
    readFeedTitle: suspend (String) -> String? = { null },
    history: BoostHistoryStorage = object : BoostHistoryStorage {
        override fun read(): List<BoostHistoryEntry> = emptyList()
        override fun write(entries: List<BoostHistoryEntry>) = Unit
    },
    private val retryDelaysMs: List<Long> = listOf(60_000, 600_000),
    private val now: () -> Long = { Instant.now().epochSecond },
) {
    private var playing = PlayingShowSource()
    private var keptShowTitle: String? = null
    private val songFeedTitles = SongFeedTitles(readFeedTitle, scope)
    private val heartMark = AutoBoostHeartMark()
    private var shownPlayId: String? = null
    var reservedSats = 0L
        private set
    private val mutableStatus = MutableStateFlow<String?>(null)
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
    private val historyStore = history
    private val mutableHistory = MutableStateFlow(historyStore.read())
    val history = mutableHistory.asStateFlow()
    private val mutableRetrying = MutableStateFlow(emptySet<String>())
    val retrying = mutableRetrying.asStateFlow()

    fun manualPreview(target: ManualBoostTarget?, amountSats: Long): ManualBoostPreview =
        when (val decision = boostDecideManual(amountSats, target, pairing)) {
            is BoostDecision.Pay -> boostManualPreview(amountSats, decision.payload.destinations)
            is BoostDecision.Skip -> boostManualPreview(0, emptyList())
        }

    /** The override rows of the boost sheet, each with the name that the override sheet shows. */
    fun manualOverrideTargets(target: ManualBoostTarget): List<Pair<BoostOverrideTarget, String>> {
        val decision = boostDecideManual(settings.amountSats, target, pairing)
        val title = when (target) {
            is ManualBoostTarget.Station -> target.track.title
            is ManualBoostTarget.OnDemand -> target.title
        }
        val album = (target as? ManualBoostTarget.Station)?.track?.album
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

    /** Runs a manual send in the scope of this model, so that a closed activity does not stop a payment. */
    fun launchManual(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    suspend fun sendManualBoost(target: ManualBoostTarget?, amountSats: Long, message: String): ManualBoostOutcome {
        val decision = boostDecideManual(amountSats, target, pairing)
        if (decision is BoostDecision.Skip) {
            return ManualBoostOutcome(boostSkipText(decision.reason) ?: "No boost. No V4V track plays.", null)
        }
        decision as BoostDecision.Pay
        val sender = BoostSender(message.ifEmpty { null }, settings.senderName.ifEmpty { null }, boostDefaultAppName())
        reservedSats += amountSats
        logger("Manual boost started: $amountSats sats, ${decision.parts.size} parts")
        val (parts, text) = try {
            val uri = walletText()
            if (uri == null) {
                val text = boostNoWalletText()
                mutableStatus.value = text
                return ManualBoostOutcome(text, null)
            }
            mutablePulseCount.value += 1
            val context = context(BoostAction.BOOST, decision.payload)
            val parts = pay(BoostPayer.pay(decision.parts, decision.payload, amountSats, sender, context), uri)
            val counts = boostResultSummary(parts)
            boostSpentSats(counts).takeIf { it > 0 }?.let { limits.record(it) }
            val text = boostStatusText(counts)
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
        historyStore.write(entries)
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
                        mutableStatus.value = boostSkipText(BoostSkipReason.OverDailyLimit(remaining))
                        logger("Boost retry stopped ($attempt). The amount exceeds the daily limit.")
                        return false
                    }
                }
            }
            reservedSats += amount
            try {
                val uri = walletText()
                if (uri == null) {
                    mutableStatus.value = boostNoWalletText()
                    logger("Boost retry stopped ($attempt). There is no wallet.")
                    return false
                }
                logger("Boost retry started ($attempt) for ${boostEntryRetryableCount(entry)} parts and $amount sats.")
                val newParts = pay(BoostPayer.retry(entry.parts), uri)
                boostRetrySpentSats(entry.parts, newParts).takeIf { it > 0 }?.let { limits.record(it) }
                val updated = entry.copy(parts = newParts)
                saveHistory(boostHistoryUpdate(history.value, updated))
                val result = boostResultSummary(newParts)
                mutableStatus.value = boostRetryText(result)
                if (entry.kind == BoostEntryKind.AUTO) {
                    heartMark.record(boostResultFailed(result), null, trigger.running()?.id)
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

    private val mutableHeart = MutableStateFlow(stationHeart(false))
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
        songFeedTitles.payload(payload)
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
        if (source != playing) keptShowTitle = null
        playing = source
    }

    /** The show comes from the source that plays, never from the selected station (musicindex ADR 0146 R-BOOSTSONG-2). */
    private fun context(action: BoostAction, payload: RelayValuePayload) = BoostContext(action,
        UUID.randomUUID().toString(), boostShow(playing.liveItemTitle, keptShowTitle, playing.stationName),
        songFeedTitles.title(payload.feedGuid))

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

    private fun decide(completed: BoostCompleted, candidateId: String?) {
        // ADR 0047 §The limits: the disabled check comes first, so an override gives no text while auto-boost is off.
        val amount = when (val value = amount(completed.track, completed.inScope)) {
            is AutoBoostAmount.Amount -> value
            is AutoBoostAmount.Never -> return skipped(BoostSkipReason.Never(value.target))
            AutoBoostAmount.NotPermitted -> return skipped(BoostSkipReason.OutOfScope)
        }
        val day = limits.today()
        val decision = boostDecide(settings.isEnabled, amount.sats, completed.track, pairing, paidBlocks.toList(),
            spendingLimitRecording(limits.limit(day), reservedSats, day), day, completed.playedSeconds,
            settings.minimumPlaySeconds, completed.inScope, if (settings.oncePerSongEachDay) songRecord else null)
        newestDecision = decision
        when (decision) {
            is BoostDecision.Skip -> skipped(decision.reason)
            is BoostDecision.Pay -> {
                paidBlocks.add(decision.payload.blockGuid)
                dailySongIdentity(decision.payload)?.let { songRecord.insert(it, day); recordStore.write(songRecord) }
                reservedSats += amount.sats
                logger("Boost started: ${amount.sats} sats, ${decision.parts.size} parts")
                val playId = candidateId
                val sender = BoostSender(settings.message.ifEmpty { null }, settings.senderName.ifEmpty { null }, boostDefaultAppName())
                val context = context(BoostAction.AUTO, decision.payload)
                scope.launch {
                    val paidParts = try {
                        val uri = walletText()
                        if (uri == null) {
                            mutableStatus.value = boostNoWalletText()
                            heartMark.record(true, playId, trigger.running()?.id)
                            logger("Boost not paid: no wallet")
                            null
                        } else {
                            mutablePulseCount.value += 1
                            val parts = pay(BoostPayer.pay(decision.parts, decision.payload, amount.sats, sender, context), uri)
                            val result = boostResultSummary(parts)
                            // ADR 0047 §The limits: the lib gives the paid and unknown sats, rounded up.
                            boostSpentSats(result).takeIf { it > 0 }?.let { limits.record(it) }
                            mutableStatus.value = boostStatusText(result)
                            heartMark.record(boostResultFailed(result), playId, trigger.running()?.id)
                            logger("Boost done: ${result.paidParts} paid, ${result.unknownParts} unknown, ${result.totalParts} total parts")
                            val addresses = parts.filter { it.kind == BoostPartKind.LIGHTNING_ADDRESS }
                            logger("Boost lightning address paths: ${addresses.count { it.path == BoostPaymentPath.KEYSEND }} keysend, ${addresses.count { it.path == BoostPaymentPath.INVOICE }} invoice")
                            parts
                        }
                    } finally {
                        reservedSats -= amount.sats
                        refresh()
                    }
                    val track = completed.track
                    if (track != null && paidParts != null) {
                        addHistoryEntry(BoostEntryKind.AUTO, track.title, track.artist, amount.sats, sender.message, paidParts)
                    }
                }
            }
        }
    }

    private fun skipped(reason: BoostSkipReason) {
        logger("Boost skipped: $reason: ${boostSkipText(reason).orEmpty()}")
        if (settings.isEnabled) boostSkipText(reason)?.let { mutableStatus.value = it }
    }

    fun stationHeart(reduceMotion: Boolean): AutoBoostHeart {
        val running = trigger.running() ?: return autoBoostHeart(false, AutoBoostAmount.NotPermitted, null, 0.0, 0.0, reduceMotion)
        return autoBoostHeart(settings.isEnabled, amount(running.track, running.inScope),
            running.track?.let { pairing.payload(it) != null } ?: false,
            boostRunningPlayedSeconds(running, clock.seconds()), settings.minimumPlaySeconds.toDouble(), reduceMotion)
    }

    fun refresh() {
        mutableManualTarget.value = currentTrack?.takeIf { pairing.manualPayload(it, currentValueEnded) != null }
            ?.let { ManualBoostTarget.Station(it) }
        val id = trigger.running()?.id
        if (id != null && id != shownPlayId) heartMark.playStarted(id)
        shownPlayId = id
        mutableMark.value = heartMark.isShown()
        mutableHeart.value = stationHeart(reduceMotion)
    }
    fun setReduceMotion(value: Boolean) { reduceMotion = value; refresh() }
}
