package org.rainbrook.rainbrook

import android.os.Bundle
import androidx.media3.common.Player
import uniffi.musicindex_ffi.PlaybackState

fun playbackState(player: Player, extras: Bundle? = null): PlaybackState = when {
    extras?.getString(PlaybackService.LIMIT_MESSAGE) != null ->
        PlaybackState.Failed(extras.getString(PlaybackService.LIMIT_MESSAGE)!!)
    player.playbackState == Player.STATE_IDLE && extras?.getBoolean(PlaybackService.LIMIT_RELEASED) == true ->
        PlaybackState.Released
    player.playerError != null -> PlaybackState.Failed(player.playerError!!.errorCodeName)
    player.playbackState == Player.STATE_IDLE && extras?.getString(PlaybackService.LOAD_ERROR) != null ->
        PlaybackState.Failed(extras.getString(PlaybackService.LOAD_ERROR)!!)
    player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED -> PlaybackState.Stopped
    !player.playWhenReady -> PlaybackState.Paused
    player.playbackState == Player.STATE_BUFFERING -> PlaybackState.Connecting
    else -> PlaybackState.Playing
}

internal fun relayActive(player: Player): Boolean =
    player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
