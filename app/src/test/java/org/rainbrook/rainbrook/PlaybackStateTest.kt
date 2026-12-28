package org.rainbrook.rainbrook

import android.os.Bundle
import androidx.media3.session.CommandButton
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.ui.playingStationId
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.rainbrook.rainbrook.push.objects
import org.rainbrook.rainbrook.push.readPushCases
import uniffi.musicindex_ffi.LimitsAction
import uniffi.musicindex_ffi.playbackCanStop
import uniffi.musicindex_ffi.playbackStatusText
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.StreamStartError
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.streamStartErrorMessage

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackStateTest {
    private fun player(state: Int, ready: Boolean, error: PlaybackException? = null,
        suppression: Int = Player.PLAYBACK_SUPPRESSION_REASON_NONE): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader, arrayOf(Player::class.java),
    ) { _, method, _ -> when (method.name) {
        "getPlaybackState" -> state
        "getPlayWhenReady" -> ready
        "getPlaybackSuppressionReason" -> suppression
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

    @Test fun theReleaseCodeRequiresAnIdlePlayer() {
        val extras = Bundle().apply { putString(PlaybackService.LIMIT_ACTION, LimitsAction.RELEASE_AT_PAUSE_LIMIT.name) }
        assertEquals(PlaybackState.Released, playbackState(player(Player.STATE_IDLE, false), extras))
        assertEquals(PlaybackState.Paused, playbackState(player(Player.STATE_READY, false), extras))
    }

    @Test fun sessionLimitCodesGiveTheirPlaybackStates() {
        val idle = player(Player.STATE_IDLE, false)
        val states = mapOf(
            LimitsAction.RELEASE_AT_PAUSE_LIMIT to PlaybackState.Released,
            LimitsAction.STOP_AT_DROP_LIMIT to PlaybackState.FailedAtDropLimit,
            LimitsAction.FAIL_AT_STALL_BUDGET to PlaybackState.FailedAtStallBudget,
        )
        for ((action, state) in states) {
            val extras = Bundle().apply { putString(PlaybackService.LIMIT_ACTION, action.name) }
            assertEquals(state, playbackState(idle, extras))
        }
    }

    @Test fun aPlayRequestConnectsOrPlays() {
        assertEquals(PlaybackState.Connecting, playbackState(player(Player.STATE_BUFFERING, true)))
        assertEquals(PlaybackState.Playing, playbackState(player(Player.STATE_READY, true)))
    }

    @Test fun aPlayerErrorAndALoadErrorGiveTheReadableTextAndNotTheCodeName() {
        val error = PlaybackException("No audio", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        val failed = playbackState(player(Player.STATE_IDLE, true, error)) as PlaybackState.Failed
        assertEquals("", failed.message)
        val text = requireNotNull(playbackStatusText(failed, "en"))
        assertEquals("Cannot play the stream", text)
        assertFalse(text.contains(error.errorCodeName))
        val extras = Bundle().apply { putString(PlaybackService.LOAD_ERROR, PlaybackService.LOAD_ERROR_NO_AUDIO) }
        val loadFailure = playbackState(player(Player.STATE_IDLE, true), extras)
        assertEquals(failed, loadFailure)
        assertEquals("Cannot play the stream", playbackStatusText(loadFailure, "en"))
        val context = RuntimeEnvironment.getApplication()
        assertNull(playbackErrorText(context, PlaybackService.LOAD_ERROR_NO_AUDIO, "en"))
    }

    @Test fun streamStartErrorCases() {
        val context = RuntimeEnvironment.getApplication()
        for (case in readPushCases("musicindex.streamStartErrorCases").getJSONArray("cases").objects()) {
            val error = case.getJSONObject("error")
            val language = case.getString("language")
            val text = when (error.getString("type")) {
                "could_not_play" -> playbackErrorText(context, PLAYBACK_ERROR_COULD_NOT_PLAY, language)
                "no_response" -> streamStartErrorMessage(StreamStartError.NoResponse(error.getInt("seconds").toUInt()),
                    language)
                "ended" -> streamStartErrorMessage(StreamStartError.Ended, language)
                else -> error("Unknown stream start error.")
            }
            assertEquals(case.getString("name"), case.getString("expected"), text)
        }
    }

    @Test fun theInfoMenuHasTheStationOnlyWhileItPlays() {
        fun station(state: PlaybackState, id: String = "station") =
            playingStationId(id, stationSource = true, sourcePlays = playbackCanStop(state))
        for (state in listOf(PlaybackState.Connecting, PlaybackState.Playing, PlaybackState.Paused)) {
            assertEquals("station", station(state))
        }
        for (state in listOf(PlaybackState.Failed(""), PlaybackState.FailedAtDropLimit, PlaybackState.Stopped)) {
            assertNull("ADR 0012 R-LOOK-5 item 15: no station group after $state", station(state))
        }
        assertNull(station(PlaybackState.Playing, "live:item"))
    }

    @Test fun aSuppressedPlayerGivesNoSound() {
        val suppressed = player(Player.STATE_READY, true, suppression = Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
        assertEquals(PlaybackState.Playing, playbackState(suppressed))
        assertFalse(playbackHasSound(suppressed))
        assertTrue(playbackHasSound(player(Player.STATE_READY, true)))
    }

    @Test fun onlyPlayingShowsThePlayingStation() {
        fun station(player: Player, id: String = "station", stationSource: Boolean = true) =
            playingStationId(id, stationSource, playbackHasSound(player))

        val playing = player(Player.STATE_READY, true)
        assertEquals("station", station(playing))
        assertNull(station(playing, id = "live:item"))
        assertNull(station(playing, id = "track", stationSource = false))
        assertNull(station(player(Player.STATE_BUFFERING, true)))
        assertNull(station(player(Player.STATE_READY, false)))
        assertNull(station(player(Player.STATE_IDLE, true)))
        val error = PlaybackException("No audio", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        assertNull(station(player(Player.STATE_READY, true, error)))
        val extras = Bundle().apply { putString(PlaybackService.LIMIT_ACTION, LimitsAction.STOP_AT_DROP_LIMIT.name) }
        assertFalse(playbackHasSound(playing, playbackState(playing, extras)))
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
