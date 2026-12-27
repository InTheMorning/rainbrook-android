package org.rainbrook.rainbrook.player

import androidx.media3.common.MediaItem
import uniffi.musicindex_ffi.LastSource
import uniffi.musicindex_ffi.LaunchShown
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabView
import uniffi.musicindex_ffi.StationRow
import uniffi.musicindex_ffi.launchShown

/** Gives the source of a media item of this app, or null for no item. */
fun lastSourceOf(mediaId: String?, isStation: Boolean): LastSource? = when {
    mediaId == null -> null
    mediaId.startsWith("queue:") -> LastSource.Queue
    mediaId.startsWith("live:") -> LastSource.LiveItem(mediaId.removePrefix("live:"))
    isStation -> LastSource.Station(mediaId)
    else -> null
}

/**
 * Calls the crate rule for the start state (Rainbrook ADR 0034 §Persistence, musicindex ADR 0117 R-CORE-1 item 4).
 * The app can make a player item only from a station with a stream and a live row with a stream URL, so only those
 * rows go to the crate. [liveNow] is null until the Live tab has read its items.
 */
fun launchShownFor(stored: LastSource, stations: List<StationRow>, liveNow: List<LiveTabRow>?, queueHasCurrent: Boolean): LaunchShown =
    launchShown(stored, stations.filter { it.candidates.isNotEmpty() }.map { it.id },
        liveNow?.filter { it.streamUrl != null }?.map { it.id }, queueHasCurrent)

internal fun hasLaunchItem(shown: LaunchShown, queueCanPlay: Boolean): Boolean = when (shown) {
    LaunchShown.Nothing -> false
    LaunchShown.WaitForLive, LaunchShown.QueueItem -> queueCanPlay
    is LaunchShown.Station, is LaunchShown.LiveItem -> true
}

internal fun LaunchShown.LiveItem.mediaItem(rows: List<LiveTabRow>?, language: String): MediaItem? =
    rows?.firstOrNull { it.id == id && it.streamUrl != null }?.let { liveRowMediaItem(it, language) }

/** The live items of both segments, or null until each segment has a completed read or a failure. */
fun liveNowRows(view: LiveTabView): List<LiveTabRow>? {
    val segments = listOf(view.music, view.podcasts)
    if (segments.any { it.readAtMs == null && it.state !is ListState.Failed }) return null
    return segments.flatMap { it.liveNow }
}

/** The rows of [liveNowRows]. When one segment is not read, a stored live item in the other segment is sufficient. */
internal fun knownLiveRows(view: LiveTabView, stored: LastSource): List<LiveTabRow>? =
    liveNowRows(view) ?: (view.music.liveNow + view.podcasts.liveNow)
        .takeIf { rows -> rows.any { stored == LastSource.LiveItem(it.id) } }
