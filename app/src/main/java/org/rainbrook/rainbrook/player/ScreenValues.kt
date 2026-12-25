package org.rainbrook.rainbrook.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import uniffi.musicindex_ffi.HlsWindow
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.isPrivateKey
import uniffi.musicindex_ffi.transportOnDemandSource

fun transportSource(
    player: Player,
    libraryTrack: (String, String) -> LibraryTrack? = PlaybackCenter::libraryTrack,
): TransportSource {
    val item = player.currentMediaItem
    if (item?.mediaId?.startsWith("queue:") == true) {
        val feedGuid = item.queueFeedGuid() ?: return TransportSource.TRACK
        val medium = if (isPrivateKey(feedGuid)) {
            item.queueTrackGuid()?.let { libraryTrack(feedGuid, it)?.medium }
        } else null
        return transportOnDemandSource(feedGuid, item.queueGroup(), medium, true.takeIf { item.hasEpisodeSongs() })
    }
    return if (player.isCurrentMediaItemLive && player.isCurrentMediaItemSeekable) {
        TransportSource.HLS_STATION
    } else TransportSource.ICECAST_STATION
}

fun hlsWindow(player: Player, targetDuration: Double): HlsWindow? =
    hlsWindowDuration(player)?.let { hlsWindow(it, targetDuration) }

internal fun hlsWindow(duration: Double, targetDuration: Double): HlsWindow? =
    runCatching { HlsWindow(0.0, duration, targetDuration, 30.0) }.getOrNull()

internal fun hlsWindowDuration(player: Player): Double? {
    if (transportSource(player) != TransportSource.HLS_STATION || player.currentTimeline.isEmpty) return null
    val window = player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
    if (window.durationMs == C.TIME_UNSET) return null
    return window.durationMs / 1000.0
}
