package org.rainbrook.rainbrook.player

import java.io.File
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.PlayTickGate
import org.rainbrook.rainbrook.boost.*
import uniffi.musicindex_ffi.*

class PlayTickGateTest {
    @get:Rule val folder = TemporaryFolder(File("build").apply { mkdirs() })

    @Test fun onlyPlayingSchedulesTicksAndRepeatedEventsDoNotDuplicateThem() {
        var playing = false
        var ticks = 0
        val pending = mutableListOf<Runnable>()
        val changes = mutableListOf<Boolean>()
        val gate = PlayTickGate({ playing }, { pending.add(it) }, { pending.removeAll { task -> task === it } },
            { changes.add(it) }, { ticks++ })
        gate.playingChanged(false)
        assertTrue(pending.isEmpty())
        playing = true
        gate.playingChanged(true)
        gate.playingChanged(true)
        assertEquals(1, pending.size)
        pending.removeAt(0).run()
        assertEquals(1, ticks)
        assertEquals(1, pending.size)
        playing = false
        gate.playingChanged(false)
        gate.playingChanged(false)
        assertTrue(pending.isEmpty())
        gate.run()
        assertEquals(1, ticks)
        playing = true
        gate.playingChanged(true)
        assertEquals(1, pending.size)
        gate.stop()
        gate.run()
        assertTrue(pending.isEmpty())
        assertEquals(1, ticks)
        assertEquals(listOf(true, false, true), changes)
    }

    @Test fun aTickCannotRunBeforeTheEngineReportsItsStop() {
        var playing = true
        var ticks = 0
        val pending = mutableListOf<Runnable>()
        val gate = PlayTickGate({ playing }, { pending.add(it) }, { pending.clear() }, {}, { ticks++ })
        gate.playingChanged(true)
        playing = false
        pending.removeAt(0).run()
        assertEquals(0, ticks)
        assertTrue(pending.isEmpty())
        gate.playingChanged(false)
        playing = true
        gate.playingChanged(true)
        assertEquals(1, pending.size)
    }

    @Test fun pauseAndResumeKeepFinalPlayTimeHeartAndAudioDeadline() {
        var now = 0L
        var position = 0.0
        var playing = false
        val clock = AudioClock { now }
        val settings = FakeSettings().apply { isEnabled = true; minimumPlaySeconds = 10 }
        val boost = AutoBoostModel(clock, settings, FakeOverrides(), FakeLimit(),
            DailySongRecordStore(folder.root, Executor { it.run() }), {},
            scope = CoroutineScope(Dispatchers.Unconfined))
        val track = RelayTrackDisplay("Artist", "Song", null, RelayValueIdentity("event", "block"),
            null, null, null, emptyList(), null)
        val payload = requireNotNull(decodeLiveValue(
            """{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"type":"lnaddress","address":"artist@merchant.io","split":100}]}}""".toByteArray()))
        boost.payload(payload)
        boost.icyText("first", null)
        boost.icyText("second", track)
        val pending = mutableListOf<Runnable>()
        OnDemandPlays().use { plays ->
            val gate = PlayTickGate({ playing }, { pending.add(it) }, { pending.clear() }, { active ->
                clock.playing(active)
                boost.refresh()
                if (active) plays.update(OnDemandEvent.Start("item", "play", 60.0, position)) else {
                    plays.update(OnDemandEvent.Played(position))
                    plays.update(OnDemandEvent.Pause)
                }
            }, {
                plays.update(OnDemandEvent.Played(position))
                boost.refresh()
            })
            playing = true
            gate.playingChanged(true)
            now = 1000
            position = 1.0
            pending.removeAt(0).run()
            now = 2250
            position = 2.25
            playing = false
            gate.playingChanged(false)
            assertEquals(0.225, boost.heart.value.heart("en").fill, 0.000001)
            assertTrue(pending.isEmpty())
            boost.payload(payload.copy(blockGuid = "next"), 8.0, 100.0)
            now += 60_000
            assertEquals(2.25, clock.seconds(), 0.0)
            assertEquals(0.225, boost.heart.value.heart("en").fill, 0.000001)
            assertEquals(8.0, boost.nextAudioTime()!!, 0.0)
            playing = true
            gate.playingChanged(true)
            assertEquals(0.225, boost.heart.value.heart("en").fill, 0.000001)
            now += 1750
            position = 4.0
            playing = false
            gate.playingChanged(false)
            assertEquals(0.4, boost.heart.value.heart("en").fill, 0.000001)
            assertEquals(4.0, clock.seconds(), 0.0)
            assertEquals(8.0, boost.nextAudioTime()!!, 0.0)
            val result = plays.update(OnDemandEvent.Leave(false)).single() as OnDemandResult.Left
            assertEquals(4.0, result.moment.playedSeconds, 0.0)
            boost.sessionEnded()
            assertEquals(0.0, boost.heart.value.heart("en").fill, 0.0)
            assertNull(boost.nextAudioTime())
            assertTrue(pending.isEmpty())
        }
    }
}
