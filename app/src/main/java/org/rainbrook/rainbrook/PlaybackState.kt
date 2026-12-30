package org.rainbrook.rainbrook

import android.content.Context
import android.os.Bundle
import androidx.media3.common.Player
import uniffi.musicindex_ffi.LimitsAction
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.playBlockText
import uniffi.musicindex_ffi.StreamStartError
import uniffi.musicindex_ffi.streamStartErrorMessage

internal const val PLAYBACK_ERROR_COULD_NOT_PLAY = "COULD_NOT_PLAY"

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

internal fun playbackHasSound(player: Player, state: PlaybackState = playbackState(player)): Boolean =
    state == PlaybackState.Playing && player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE

internal fun playbackErrorText(context: Context, code: String?, language: String): String? = when (code) {
    PLAYBACK_ERROR_COULD_NOT_PLAY -> streamStartErrorMessage(StreamStartError.CouldNotPlay, language)
    PlaybackService.LOAD_ERROR_UNPLAYABLE_ITEM -> context.getString(R.string.unplayable_queue_item)
    else -> PlayBlock.entries.find { it.name == code }?.let { playBlockText(it, language) }
}

internal fun relayActive(player: Player): Boolean =
    player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
