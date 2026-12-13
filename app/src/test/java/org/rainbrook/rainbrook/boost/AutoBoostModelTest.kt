package org.rainbrook.rainbrook.boost

import java.io.File
import java.util.concurrent.Executor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.player.AudioClock
import uniffi.musicindex_ffi.*

class AutoBoostModelTest {
    @get:Rule val folder = TemporaryFolder(File("build").apply { mkdirs() })
    private var now = 0L
    private val settings = FakeSettings().apply { isEnabled = true; minimumPlaySeconds = 10 }
    private val overrides = FakeOverrides()
    private val limits = FakeLimit()
    private val store by lazy { DailySongRecordStore(folder.root, Executor { it.run() }) }
    private fun model() = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, { "station" }, {})
    private fun track(block: String = "block") = RelayTrackDisplay("Artist", "Song", null,
        RelayValueIdentity("event", block), null, null, null, emptyList(), null)
    private fun payload(block: String = "block") = requireNotNull(decodeLiveValue(
        """{"title":"Song","eventGuid":"event","blockGuid":"$block","feedGuid":"feed","itemGuid":"item","value":{"destinations":[{"type":"lnaddress","address":"artist@merchant.io","split":100}]}}""".toByteArray()))
    private fun start(model: AutoBoostModel) { model.icyText("first", null); model.icyText("second", track()) }
    private fun complete(model: AutoBoostModel) { model.icyText("third", track("next")) }

    @Test fun firstTextIsEmptyThenThresholdFillsHeartAndBlockSelectsPayment() {
        val model = model()
        model.payload(payload())
        model.payload(payload("unrelated"))
        model.icyText("first", null)
        assertEquals(0.0, model.heart.value.fill, 0.0)
        assertNull(model.heart.value.amount)
        model.icyText("second", track())
        now += 10_000
        model.refresh()
        assertEquals(1.0, model.heart.value.fill, 0.0)
        assertEquals(settings.amountSats, model.heart.value.amount)
        complete(model)
        val decision = model.newestDecision as BoostDecision.Pay
        assertEquals("block", decision.payload.blockGuid)
        assertEquals(1, decision.parts.size)
    }

    @Test fun shortPlaySkipsAndSessionEndDropsCandidate() {
        val model = model()
        model.payload(payload())
        start(model)
        now += 9000
        complete(model)
        assertEquals(BoostSkipReason.TooShort(10), (model.newestDecision as BoostDecision.Skip).reason)
        val last = model.newestDecision
        model.sessionEnded()
        assertEquals(0.0, model.heart.value.fill, 0.0)
        model.icyText("after stop", track())
        assertSame(last, model.newestDecision)
        assertNull(model.nextAudioTime())
    }

    @Test fun waitingPayloadKeepsDeadlineUntilAudioIsHeard() {
        val model = model()
        model.payload(payload(), 20.0, 100.0)
        assertEquals(20.0, model.nextAudioTime()!!, 0.0)
        model.hearPayloads(19.0)
        assertEquals(20.0, model.nextAudioTime()!!, 0.0)
        now = 20_000
        model.hearPayloads(20.0)
        assertNull(model.nextAudioTime())
        start(model)
        now += 10_000
        complete(model)
        assertEquals("block", (model.newestDecision as BoostDecision.Pay).payload.blockGuid)
    }

    @Test fun neverStationGivesNoDecisionAndReleaseAmountTakesPrecedence() {
        overrides.values = listOf(BoostOverride(BoostOverrideTarget.Station("station"), "Station", BoostOverrideChoice.Never))
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        model.refresh()
        assertEquals(0.0, model.heart.value.fill, 0.0)
        assertNull(model.heart.value.amount)
        complete(model)
        assertNull(model.newestDecision)
        overrides.values += BoostOverride(BoostOverrideTarget.Release("feed"), "Release", BoostOverrideChoice.Amount(321))
        model.sessionEnded()
        model.payload(payload())
        start(model)
        model.refresh()
        assertEquals(321L, model.heart.value.amount)
    }

    @Test fun oncePerSongUsesStoredRecordOnlyWhenEnabledAndAddsNoRecords() {
        val record = DailySongRecord()
        record.insert("feed item", limits.today())
        store.write(record)
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertEquals(BoostSkipReason.SongPaidToday, (model.newestDecision as BoostDecision.Skip).reason)
        settings.oncePerSongEachDay = false
        model.sessionEnded()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Pay)
        assertTrue(store.read().contains("feed item", limits.today()))
        assertEquals(1, org.json.JSONObject(store.read().write().toString(Charsets.UTF_8)).getJSONArray("identities").length())
    }

    @Test fun repeatedPayDecisionsAddNeitherPaidBlocksNorSongIdentities() {
        val model = model()
        repeat(2) { i ->
            model.payload(payload())
            model.icyText("a$i", track())
            model.icyText("b$i", track())
            now += 10_000
            model.icyText("c$i", track())
            assertTrue(model.newestDecision is BoostDecision.Pay)
        }
        assertNull(store.read().day())
    }

    @Test fun socketRestartDropsCandidateAndNewKeyStartsNone() {
        val model = model()
        val keys = SocketIoSongKeys()
        fun give(key: String): RelaySongKeyAction = keys.key(key).also { model.socketKey(it, track()) }
        model.payload(payload())
        keys.status(RelayStatus.Live)
        give("first")
        assertNull(model.heart.value.amount)
        give("second")
        now += 5000
        model.refresh()
        assertEquals(0.5, model.heart.value.fill, 0.0)
        keys.status(RelayStatus.Waiting(1u))
        keys.status(RelayStatus.Live)
        assertTrue(give("third") is RelaySongKeyAction.Restart)
        assertEquals(0.0, model.heart.value.fill, 0.0)
        assertNull(model.heart.value.amount)
        assertNull(model.newestDecision)
    }

    @Test fun reduceMotionUsesQuarterStepsAndPauseStopsFill() {
        val model = model()
        model.payload(payload())
        start(model)
        now += 3600
        model.setReduceMotion(true)
        assertEquals(0.25, model.heart.value.fill, 0.0)
        model.clock.playing(false)
        now += 10_000
        model.refresh()
        assertEquals(0.25, model.heart.value.fill, 0.0)
        settings.isEnabled = false
        model.refresh()
        assertEquals(0.0, model.heart.value.fill, 0.0)
        assertNull(model.heart.value.amount)
    }

    @Test fun positionChangesDropCandidateAndKeepPayloads() {
        val model = model()
        model.payload(payload(), 20.0, 100.0)
        start(model)
        model.positionJumped()
        assertNull(model.heart.value.amount)
        assertEquals(20.0, model.nextAudioTime()!!, 0.0)
        model.positionLost()
        assertEquals(100.0, model.nextAudioTime()!!, 0.0)
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Pay)
        model.sessionEnded()
        assertNull(model.nextAudioTime())
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Skip)
    }

    @Test fun dailyLimitAndScopeUseTheStoredSettings() {
        limits.daily = DailyLimit.Sats(100)
        limits.spent = 99
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertTrue((model.newestDecision as BoostDecision.Skip).reason is BoostSkipReason.OverDailyLimit)
        val previous = model.newestDecision
        model.sessionEnded()
        settings.stationsAndLiveItems = false
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertSame(previous, model.newestDecision)
        assertNull(model.heart.value.amount)
    }

}
