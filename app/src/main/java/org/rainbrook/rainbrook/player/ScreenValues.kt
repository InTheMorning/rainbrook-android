package org.rainbrook.rainbrook.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import uniffi.musicindex_ffi.HlsWindow
import uniffi.musicindex_ffi.TransportSource

fun transportSource(player: Player): TransportSource = when {
    player.currentMediaItem?.mediaId?.startsWith("queue:") == true -> TransportSource.TRACK
    player.isCurrentMediaItemLive && player.isCurrentMediaItemSeekable -> TransportSource.HLS_STATION
    else -> TransportSource.ICECAST_STATION
}

fun hlsWindow(player: Player, targetDuration: Double): HlsWindow? {
    if (transportSource(player) != TransportSource.HLS_STATION || player.currentTimeline.isEmpty) return null
    val window = player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
    if (window.durationMs == C.TIME_UNSET) return null
    return runCatching { HlsWindow(0.0, window.durationMs / 1000.0, targetDuration, 30.0) }.getOrNull()
}
