package org.rainbrook.rainbrook

import androidx.media3.common.Player

/** The state that the screen shows. */
enum class PlaybackState {
    Stopped,
    Connecting,
    Playing,
    Failed,
    ;

    /** `true` when the main button stops the stream. In each other state it starts the stream. */
    val stops: Boolean get() = this == Connecting || this == Playing

    companion object {
        /**
         * The state for the values of a Media3 [Player]: [playbackState] is a `Player.STATE_` value,
         * [playWhenReady] is the play request, and [failed] is `true` when the player has an error.
         */
        fun of(playbackState: Int, playWhenReady: Boolean, failed: Boolean): PlaybackState = when {
            failed -> Failed
            !playWhenReady -> Stopped
            // Player.stop() keeps playWhenReady and sets STATE_IDLE.
            playbackState == Player.STATE_IDLE -> Stopped
            playbackState == Player.STATE_READY -> Playing
            playbackState == Player.STATE_ENDED -> Stopped
            else -> Connecting
        }
    }
}
