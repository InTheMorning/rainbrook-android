package org.rainbrook.rainbrook.player

import uniffi.musicindex_ffi.PlaybackState

/** A suppressed player, for example during a call, plays no chime. */
fun chimeShouldPlay(state: PlaybackState, enabled: Boolean, dropChime: Boolean?, suppressed: Boolean): Boolean =
    !suppressed && enabled && state == PlaybackState.Connecting && (dropChime ?: true)
