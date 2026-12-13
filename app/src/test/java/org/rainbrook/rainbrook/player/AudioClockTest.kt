package org.rainbrook.rainbrook.player

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioClockTest {
    @Test fun pauseStopsTimeAndPlayContinues() {
        var now = 1000L
        val clock = AudioClock { now }
        now += 1000
        assertEquals(0.0, clock.seconds(), 0.0)
        clock.playing(true)
        now += 5000
        clock.playing(true)
        assertEquals(5.0, clock.seconds(), 0.0)
        clock.playing(false)
        now += 9000
        assertEquals(5.0, clock.seconds(), 0.0)
        clock.playing(true)
        now += 2000
        assertEquals(7.0, clock.seconds(), 0.0)
    }
}
