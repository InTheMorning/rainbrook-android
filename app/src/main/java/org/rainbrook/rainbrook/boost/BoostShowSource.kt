package org.rainbrook.rainbrook.boost

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.RelayPayloadKind
import uniffi.musicindex_ffi.RelayValuePayload
import uniffi.musicindex_ffi.relayPayloadKind
import uniffi.musicindex_ffi.trackSongSelect

/**
 * The source that plays now (musicindex ADR 0146 R-BOOSTSONG-2 item 1). [liveItemTitle] is the `feed_title` of the
 * live item that plays. [stationId] and [stationName] are the ID and the name of the station that plays. The station
 * override target also comes from [stationId] (operator choice of 2026-12-18, `docs/tasks/boost-task-001.md`). A
 * station that is only selected in the station list does not play, so it is never here. [liveFeedGuid] and
 * [liveGroup] come from the lib Live row, for the feed read of the Info menu (musicindex ADR 0149 R-PODSEARCH-5
 * item 4).
 */
data class PlayingShowSource(
    val liveItemTitle: String? = null,
    val stationId: String? = null,
    val stationName: String? = null,
    val liveFeedGuid: String? = null,
    val liveGroup: MediumGroup? = null,
)

/**
 * Keeps the index feed title of each song feed GUID (musicindex ADR 0146 R-BOOSTSONG-3 item 2). The model reads the
 * title when a song payload with no `podcastName` arrives, so a boost does not wait for a request. Each feed GUID
 * gets one request. After a failed read, the next payload of that feed sends a request again. The read uses the group
 * of the payload that `trackSongSelect` gives (musicindex ADR 0149 R-PODSEARCH-5 item 5).
 */
class SongFeedTitles(private val read: suspend (String, MediumGroup) -> String?, private val scope: CoroutineScope) {
    private val titles = mutableMapOf<String, String>()
    private val reading = mutableSetOf<String>()

    fun title(feedGuid: String?): String? = feedGuid?.let(titles::get)

    /** The model calls this on the main thread for each payload. */
    fun payload(payload: RelayValuePayload) {
        if (!payload.podcastName.isNullOrEmpty() || relayPayloadKind(payload) != RelayPayloadKind.SONG) return
        val guid = payload.feedGuid?.takeIf { it.isNotEmpty() } ?: return
        if (guid in titles || !reading.add(guid)) return
        val group = trackSongSelect(null, payload.title, payload)?.group ?: MediumGroup.MUSIC
        scope.launch {
            try {
                val title = try { read(guid, group) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                title?.takeIf { it.isNotBlank() }?.let { titles[guid] = it }
            } finally {
                reading.remove(guid)
            }
        }
    }
}
