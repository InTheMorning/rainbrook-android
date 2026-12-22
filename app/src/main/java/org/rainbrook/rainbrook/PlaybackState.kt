package org.rainbrook.rainbrook

import android.os.Bundle
import androidx.media3.common.Player
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.playbackStatusText

fun playbackState(player: Player, extras: Bundle? = null): PlaybackState = when {
    extras?.getString(PlaybackService.LIMIT_MESSAGE) != null ->
        PlaybackState.Failed(extras.getString(PlaybackService.LIMIT_MESSAGE)!!)
    player.playbackState == Player.STATE_IDLE && extras?.getBoolean(PlaybackService.LIMIT_RELEASED) == true ->
        PlaybackState.Released
    player.playerError != null -> PlaybackState.Failed(playbackFailureText())
    player.playbackState == Player.STATE_IDLE && extras?.getString(PlaybackService.LOAD_ERROR) != null ->
        PlaybackState.Failed(extras.getString(PlaybackService.LOAD_ERROR)!!
            .let { if (it == PlaybackService.LOAD_ERROR_NO_AUDIO) playbackFailureText() else it })
    player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED -> PlaybackState.Stopped
    !player.playWhenReady -> PlaybackState.Paused
    player.playbackState == Player.STATE_BUFFERING -> PlaybackState.Connecting
    else -> PlaybackState.Playing
}

/**
 * The text of a player failure. It is the status text of the lib for a failed state, so the screen never shows a Media3
 * error code name. The playback log keeps the code name.
 */
internal fun playbackFailureText(): String = playbackStatusText(PlaybackState.Failed(""))!!

internal fun relayActive(player: Player): Boolean =
    player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
