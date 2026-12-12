package org.rainbrook.rainbrook.player

import org.json.JSONObject
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabView
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.StationRow

/** The source that the listener started last. The app keeps it in `last-source.json` (Rainbrook ADR 0034 §Persistence). */
sealed interface LastSource {
    data class Station(val id: String) : LastSource
    data class Live(val id: String) : LastSource
    data object Queue : LastSource

    fun toJson(): ByteArray = when (this) {
        is Station -> JSONObject().put("kind", "station").put("id", id)
        is Live -> JSONObject().put("kind", "live").put("id", id)
        Queue -> JSONObject().put("kind", "queue")
    }.toString().toByteArray()

    companion object {
        /** A bad file gives null, the same result as a missing file. */
        fun read(bytes: ByteArray?): LastSource? = bytes?.let { data ->
            runCatching {
                val json = JSONObject(String(data))
                when (json.getString("kind")) {
                    "station" -> Station(json.getString("id"))
                    "live" -> Live(json.getString("id"))
                    "queue" -> Queue
                    else -> null
                }
            }.getOrNull()
        }

        /** Gives the source of a media ID, or null for no item. */
        fun of(mediaId: String?, isStation: Boolean): LastSource? = when {
            mediaId == null -> null
            mediaId.startsWith("queue:") -> Queue
            mediaId.startsWith("live:") -> Live(mediaId.removePrefix("live:"))
            isStation -> Station(mediaId)
            else -> null
        }
    }
}

/** What the mini player shows after a start of the app. Playback does not start by itself. */
sealed interface LaunchSource {
    data class Station(val row: StationRow) : LaunchSource
    data class Live(val row: LiveTabRow) : LaunchSource
    /** The current queue item. */
    data object Queue : LaunchSource
    /** No mini player. */
    data object Empty : LaunchSource
    /** The stored live item waits for the first read of the Live tab. */
    data object WaitForLive : LaunchSource
}

/**
 * Gives the start state from the stored last source (Rainbrook ADR 0034 §Persistence).
 * [liveNow] is null until the Live tab has read its items. A missing or bad file, a deleted station and a live item
 * that is not live now give the current queue item, or no mini player when the queue is empty.
 */
fun launchSource(last: LastSource?, stations: List<StationRow>, liveNow: List<LiveTabRow>?, hasQueueItem: Boolean): LaunchSource {
    when (last) {
        is LastSource.Station -> stations.find { it.id == last.id && it.streams.isNotEmpty() }?.let { return LaunchSource.Station(it) }
        is LastSource.Live -> {
            if (liveNow == null) return LaunchSource.WaitForLive
            liveNow.find { it.id == last.id && it.streamUrl != null }?.let { return LaunchSource.Live(it) }
        }
        LastSource.Queue, null -> Unit
    }
    return if (hasQueueItem) LaunchSource.Queue else LaunchSource.Empty
}

/** The live items of both segments, or null until each segment has a completed read or a failure. */
fun liveNowRows(view: LiveTabView): List<LiveTabRow>? {
    val segments = listOf(view.music, view.podcasts)
    if (segments.any { it.readAtMs == null && it.state !is ListState.Failed }) return null
    return segments.flatMap { it.liveNow }
}
