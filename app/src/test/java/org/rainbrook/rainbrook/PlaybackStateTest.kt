package org.rainbrook.rainbrook

import android.os.Bundle
import androidx.media3.session.CommandButton
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.TransportSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackStateTest {
    private fun player(state: Int, ready: Boolean, error: PlaybackException? = null): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader, arrayOf(Player::class.java),
    ) { _, method, _ -> when (method.name) {
        "getPlaybackState" -> state
        "getPlayWhenReady" -> ready
        "getPlayerError" -> error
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

    @Test fun aPlayerErrorAndALoadErrorGiveTheReadableTextAndNotTheCodeName() {
        val error = PlaybackException("No audio", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        val failed = playbackState(player(Player.STATE_IDLE, true, error)) as PlaybackState.Failed
        assertEquals("Cannot play the stream", failed.message)
        assertFalse(failed.message.contains(error.errorCodeName))
        val extras = Bundle().apply { putString(PlaybackService.LOAD_ERROR, PlaybackService.LOAD_ERROR_NO_AUDIO) }
        assertEquals(PlaybackState.Failed("Cannot play the stream"), playbackState(player(Player.STATE_IDLE, true), extras))
    }

    @Test fun theMediaButtonsUseTheSlotsOfTheSource() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(emptyList<CommandButton>(), mediaButtons(context, TransportSource.TRACK))
        val episode = mediaButtons(context, TransportSource.EPISODE)
        assertEquals(2, episode.size)
        val back = episode.single { it.playerCommand == Player.COMMAND_SEEK_BACK }
        val forward = episode.single { it.playerCommand == Player.COMMAND_SEEK_FORWARD }
        assertEquals(CommandButton.ICON_SKIP_BACK_15, back.icon)
        assertEquals(CommandButton.ICON_SKIP_FORWARD_30, forward.icon)
        assertEquals(CommandButton.SLOT_BACK, back.slots.get(0))
        assertEquals(CommandButton.SLOT_FORWARD, forward.slots.get(0))
        assertEquals("Back 15 seconds", back.displayName)
        assertEquals("Forward 30 seconds", forward.displayName)
        assertEquals(listOf(back), mediaButtons(context, TransportSource.HLS_STATION))
    }
}
