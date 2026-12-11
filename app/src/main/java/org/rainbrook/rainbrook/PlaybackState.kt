package org.rainbrook.rainbrook

import androidx.media3.common.Player
import uniffi.musicindex_ffi.PlaybackState

fun playbackState(player: Player): PlaybackState = when {
    player.playerError != null -> PlaybackState.Failed(player.playerError!!.errorCodeName)
    player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED -> PlaybackState.Stopped
    !player.playWhenReady -> PlaybackState.Paused
    player.playbackState == Player.STATE_BUFFERING -> PlaybackState.Connecting
    else -> PlaybackState.Playing
}
