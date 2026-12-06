package org.rainbrook.rainbrook

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackStateTest {
    @Test
    fun anErrorGivesFailed() {
        assertEquals(PlaybackState.Failed, PlaybackState.of(Player.STATE_IDLE, true, failed = true))
    }

    @Test
    fun noPlayRequestGivesStopped() {
        assertEquals(PlaybackState.Stopped, PlaybackState.of(Player.STATE_READY, false, failed = false))
    }

    @Test
    fun aReadyPlayerWithAPlayRequestGivesPlaying() {
        assertEquals(PlaybackState.Playing, PlaybackState.of(Player.STATE_READY, true, failed = false))
    }

    @Test
    fun anIdlePlayerWithAPlayRequestGivesStopped() {
        // Player.stop() keeps the play request and sets STATE_IDLE.
        assertEquals(PlaybackState.Stopped, PlaybackState.of(Player.STATE_IDLE, true, failed = false))
    }

    @Test
    fun aBufferingPlayerGivesConnecting() {
        assertEquals(PlaybackState.Connecting, PlaybackState.of(Player.STATE_BUFFERING, true, failed = false))
    }
}
