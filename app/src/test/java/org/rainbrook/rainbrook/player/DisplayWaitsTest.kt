package org.rainbrook.rainbrook.player

import org.junit.Assert.*
import org.junit.Test

class DisplayWaitsTest {
    @Test fun aPauseKeepsTheRemainingWaitUntilAudioResumes() {
        var now = 0L
        val waits = DisplayWaits { now }
        waits.playback(true, true, true)
        waits.add(1u, 2000)
        now = 750
        waits.playback(false, false, true)
        now = 10_000
        assertNull(waits.nextDelay())
        assertTrue(waits.due().isEmpty())
        waits.playback(true, false, true)
        assertNull(waits.nextDelay())
        waits.playback(true, true, true)
        assertEquals(1250L, waits.nextDelay())
        now += 1250
        assertEquals(listOf(1uL), waits.due())
    }

    @Test fun waitsRunBeforeTheFirstAudioAndHlsSeeksMoveTheirDeadlines() {
        var now = 0L
        val waits = DisplayWaits { now }
        waits.playback(true, false, false)
        waits.add(1u, 2000)
        now = 500
        waits.seek(-1000)
        assertEquals(2500L, waits.nextDelay())
        waits.seek(2500)
        assertEquals(listOf(1uL), waits.due())
    }

    @Test fun aPauseBeforeTheFirstAudioWaitsForAudioToResume() {
        var now = 0L
        val waits = DisplayWaits { now }
        waits.playback(true, false, false)
        waits.add(1u, 2000)
        now = 500
        waits.playback(false, false, false)
        now = 5000
        waits.playback(true, false, false)
        assertNull(waits.nextDelay())
        waits.playback(true, true, true)
        assertEquals(1500L, waits.nextDelay())
    }

    @Test fun aLostPositionRestoresTheDeadlineOfTheOriginalArrival() {
        var now = 0L
        val waits = DisplayWaits { now }
        waits.playback(true, true, true)
        waits.add(1u, 5000)
        waits.seek(-2000)
        now = 2000
        waits.positionLost()
        assertEquals(3000L, waits.nextDelay())
        now = 5000
        assertEquals(listOf(1uL), waits.due())
    }
}
