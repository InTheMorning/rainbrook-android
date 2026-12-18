package org.rainbrook.rainbrook.boost

import android.util.Log
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.rainbrook.rainbrook.player.AudioClock
import uniffi.musicindex_ffi.*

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

    suspend fun sendManualBoost(target: ManualBoostTarget?, amountSats: Long, message: String): String {
        val decision = boostDecideManual(amountSats, target, pairing)
        if (decision is BoostDecision.Skip) return boostSkipText(decision.reason) ?: "No boost. No V4V track plays."
        decision as BoostDecision.Pay
        reservedSats += amountSats
        logger("Manual boost started: $amountSats sats, ${decision.parts.size} parts")
        try {
            val uri = walletText()
            val text = if (uri == null) boostNoWalletText() else {
                mutablePulseCount.value += 1
                val sender = BoostSender(message.ifEmpty { null }, settings.senderName.ifEmpty { null }, boostDefaultAppName())
                val context = context(BoostAction.BOOST, decision.payload)
                val parts = pay(BoostPayer.pay(decision.parts, decision.payload, amountSats, sender, context), uri)
                val counts = boostResultSummary(parts)
                boostSpentSats(counts).takeIf { it > 0 }?.let { limits.record(it) }
                boostStatusText(counts)
            }
            mutableStatus.value = text
            return text
        } finally {
            reservedSats -= amountSats
            logger("Manual boost done")
            refresh()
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
                    try {
                        val uri = walletText()
                        if (uri == null) {
                            mutableStatus.value = boostNoWalletText()
                            heartMark.record(true, playId, trigger.running()?.id)
                            logger("Boost not paid: no wallet")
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
                        }
                    } finally {
                        reservedSats -= amount.sats
                        refresh()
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
