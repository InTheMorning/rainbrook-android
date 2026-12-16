package org.rainbrook.rainbrook

import android.os.Bundle
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.PlaybackState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackStateTest {
    private fun player(state: Int, ready: Boolean): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader, arrayOf(Player::class.java),
    ) { _, method, _ -> when (method.name) {
        "getPlaybackState" -> state
        "getPlayWhenReady" -> ready
        "getPlayerError" -> null
        else -> error(method.name)
    } } as Player

    @Test fun readyAndBufferingWithoutAPlayRequestArePaused() {
        assertEquals(PlaybackState.Paused, playbackState(player(Player.STATE_READY, false)))
        assertEquals(PlaybackState.Paused, playbackState(player(Player.STATE_BUFFERING, false)))
    }

    @Test fun idleAndEndedAreStoppedWithEitherPlayRequest() {
        for (state in listOf(Player.STATE_IDLE, Player.STATE_ENDED)) {
            for (ready in listOf(true, false)) assertEquals(PlaybackState.Stopped, playbackState(player(state, ready)))
        }
    }

    @Test fun sessionExtrasGiveReleasedAndTheBindingFailure() {
        val extras = Bundle().apply { putBoolean(PlaybackService.LIMIT_RELEASED, true) }
        assertEquals(PlaybackState.Released, playbackState(player(Player.STATE_IDLE, false), extras))
        assertEquals(PlaybackState.Paused, playbackState(player(Player.STATE_READY, false), extras))
        extras.putString(PlaybackService.LIMIT_MESSAGE, "binding message")
        assertEquals(PlaybackState.Failed("binding message"), playbackState(player(Player.STATE_IDLE, true), extras))
    }

    @Test fun aPlayRequestConnectsOrPlays() {
        assertEquals(PlaybackState.Connecting, playbackState(player(Player.STATE_BUFFERING, true)))
        assertEquals(PlaybackState.Playing, playbackState(player(Player.STATE_READY, true)))
    }
}
