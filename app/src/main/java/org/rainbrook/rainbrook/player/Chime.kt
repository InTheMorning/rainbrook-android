package org.rainbrook.rainbrook.player

import uniffi.musicindex_ffi.PlaybackState

fun chimeShouldPlay(state: PlaybackState, enabled: Boolean, dropChime: Boolean?): Boolean =
    enabled && state == PlaybackState.Connecting && (dropChime ?: true)
