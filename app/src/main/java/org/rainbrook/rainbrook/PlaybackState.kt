package org.rainbrook.rainbrook

import android.os.Bundle
import androidx.annotation.StringRes
import androidx.media3.common.Player
import uniffi.musicindex_ffi.LimitsAction
import uniffi.musicindex_ffi.PlaybackState

fun playbackState(player: Player, extras: Bundle? = null): PlaybackState {
    when (extras?.getString(PlaybackService.LIMIT_ACTION)) {
        LimitsAction.STOP_AT_DROP_LIMIT.name -> return PlaybackState.FailedAtDropLimit
        LimitsAction.FAIL_AT_STALL_BUDGET.name -> return PlaybackState.FailedAtStallBudget
        LimitsAction.RELEASE_AT_PAUSE_LIMIT.name -> if (player.playbackState == Player.STATE_IDLE) {
            return PlaybackState.Released
        }
    }
    return when {
        player.playerError != null -> PlaybackState.Failed("")
        player.playbackState == Player.STATE_IDLE && extras?.getString(PlaybackService.LOAD_ERROR) != null ->
            PlaybackState.Failed("")
        player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED -> PlaybackState.Stopped
        !player.playWhenReady -> PlaybackState.Paused
        player.playbackState == Player.STATE_BUFFERING -> PlaybackState.Connecting
        else -> PlaybackState.Playing
    }
}

@StringRes
internal fun playbackErrorResource(playerFailed: Boolean, loadError: String?): Int? = when {
    playerFailed -> R.string.stream_could_not_play
    loadError == PlaybackService.LOAD_ERROR_UNPLAYABLE_ITEM -> R.string.unplayable_queue_item
    else -> null
}

internal fun relayActive(player: Player): Boolean =
    player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
