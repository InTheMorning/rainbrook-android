package org.rainbrook.rainbrook.player

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.PlaybackState

class ChimeTest {
    @Test fun onlyConnectingPlaysWithTheSettingOn() {
        val states = listOf(PlaybackState.Stopped, PlaybackState.Paused, PlaybackState.Playing,
            PlaybackState.Released, PlaybackState.Failed("error"), PlaybackState.Connecting)
        states.forEach { state ->
            assertEquals(state == PlaybackState.Connecting, chimeShouldPlay(state, true, null, false))
            listOf(null, false, true).forEach { drop ->
                assertFalse(chimeShouldPlay(state, false, drop, false))
                assertEquals(state == PlaybackState.Connecting && drop != false,
                    chimeShouldPlay(state, true, drop, false))
                assertFalse(chimeShouldPlay(state, true, drop, true))
                assertFalse(chimeShouldPlay(state, false, drop, true))
            }
        }
    }
}
