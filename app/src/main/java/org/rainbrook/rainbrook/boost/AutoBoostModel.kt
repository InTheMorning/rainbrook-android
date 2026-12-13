package org.rainbrook.rainbrook.boost

import android.util.Log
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
    recordStore: DailySongRecordStore,
    private val stationId: () -> String?,
    private val logger: (String) -> Unit = { Log.i("Rainbrook", it); Unit },
) {
    private val trigger = BoostTrigger()
    private val pairing = BoostPairing()
    private val paidBlocks = mutableSetOf<String>()
    private val songRecord = recordStore.read().also(recordStore::write)
    private var currentTrack: RelayTrackDisplay? = null
    private var currentValueEnded = false
    private var reduceMotion = false
    var newestDecision: BoostDecision? = null
        private set
    private val mutableHeart = MutableStateFlow(stationHeart(false))
    val heart = mutableHeart.asStateFlow()

    fun icyText(text: String, track: RelayTrackDisplay?) {
        trigger.setStationsAndLiveItems(settings.stationsAndLiveItems)
        trigger.receiveText(text, track, clock.seconds())?.let(::decide)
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
        trigger.selectedTrack(track, clock.seconds())?.let(::decide)
        currentTrack = track
        currentValueEnded = valueEnded
        refresh()
    }

    fun payload(payload: RelayValuePayload, audioAt: Double? = null, liveAt: Double? = null) {
        pairing.receive(payload, audioAt, liveAt)
        refresh()
    }

    fun hearPayloads(now: Double) { pairing.hear(now); refresh() }
    fun nextAudioTime(): Double? = pairing.nextAudioTime()
    fun positionJumped() { trigger.endSession(); pairing.positionJumped(); refresh() }
    fun positionLost() { trigger.endSession(); pairing.positionLost(); refresh() }
    fun streamChanged() { trigger.endSession(); refresh() }
    fun sessionEnded() {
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
        stationId()?.let { BoostOverrideTarget.Station(it) }, settings.amountSats,
    )

    private fun decide(completed: BoostCompleted) {
        val amount = amount(completed.track, completed.inScope) as? AutoBoostAmount.Amount ?: return
        val day = limits.today()
        val decision = boostDecide(settings.isEnabled, amount.sats, completed.track, pairing, paidBlocks.toList(),
            spendingLimitRecording(limits.limit(day), 0, day), day, completed.playedSeconds,
            settings.minimumPlaySeconds, completed.inScope, if (settings.oncePerSongEachDay) songRecord else null)
        newestDecision = decision
        logger(when (decision) {
            is BoostDecision.Skip -> "Boost skipped: ${decision.reason}: ${boostSkipText(decision.reason).orEmpty()}"
            is BoostDecision.Pay -> "Boost decision: ${decision.parts.size} parts"
        })
    }

    fun stationHeart(reduceMotion: Boolean): AutoBoostHeart {
        val running = trigger.running() ?: return autoBoostHeart(false, AutoBoostAmount.NotPermitted, null, 0.0, 0.0, reduceMotion)
        return autoBoostHeart(settings.isEnabled, amount(running.track, running.inScope),
            running.track?.let { pairing.payload(it) != null } ?: false,
            boostRunningPlayedSeconds(running, clock.seconds()), settings.minimumPlaySeconds.toDouble(), reduceMotion)
    }

    fun refresh() { mutableHeart.value = stationHeart(reduceMotion) }
    fun setReduceMotion(value: Boolean) { reduceMotion = value; refresh() }
}
