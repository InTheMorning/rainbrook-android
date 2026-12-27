package org.rainbrook.rainbrook.boost

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.BoostFeed
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlayFeed
import uniffi.musicindex_ffi.RelayValuePayload
import uniffi.musicindex_ffi.isPrivateKey
import uniffi.musicindex_ffi.relayPayloadGroup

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
 * Keeps the index feed read of each feed GUID. The read gives the song feed title and the feed URL of a boost record
 * (musicindex ADR 0146 R-BOOSTSONG-3 item 2). The model reads a feed when its payload arrives, so a boost does not wait
 * for a request. Each feed GUID gets one request. After a failed read, the next payload of that feed sends a request
 * again. The read uses the group of the payload that `relayPayloadGroup` gives (musicindex ADR 0149 R-PODSEARCH-5
 * item 5).
 * The model calls this on the main thread.
 */
class BoostFeeds(
    private val read: suspend (String, MediumGroup) -> PlayFeed?,
    private val scope: CoroutineScope,
    private val index: () -> String = { "" },
    private val onPayloadFeed: () -> Unit = {},
) {
    private val feeds = mutableMapOf<String, PlayFeed>()
    private val reading = mutableSetOf<String>()
    private var feedsIndex = index()

    /** An answer is correct only for its index, because a different index can have no page of the feed. */
    private fun useCurrentIndex(): String {
        val current = index()
        if (current != feedsIndex) {
            feeds.clear()
            reading.clear()
            feedsIndex = current
        }
        return current
    }

    fun answer(feedGuid: String?): PlayFeed? {
        useCurrentIndex()
        return feedGuid?.let(feeds::get)
    }

    fun title(feedGuid: String?): String? = answer(feedGuid)?.title?.takeIf { it.isNotBlank() }

    /** Gives no feed for a private key, because its URL is a secret (musicindex ADR 0124 R-PRIVATE-3 item 2). */
    fun feed(feedGuid: String?): BoostFeed? {
        val guid = feedGuid?.takeUnless(::isPrivateKey) ?: return null
        return answer(guid)?.feedUrl?.takeIf { it.isNotBlank() }?.let { BoostFeed(guid, it) }
    }

    /** Keeps a feed that the model read for a different purpose. */
    fun keep(feedGuid: String, feed: PlayFeed?) {
        if (feed != null) feeds[feedGuid] = feed
    }

    fun payload(payload: RelayValuePayload) {
        val guid = payload.feedGuid?.takeIf { it.isNotEmpty() } ?: return
        val start = useCurrentIndex()
        if (guid in feeds || !reading.add(guid)) return
        val group = relayPayloadGroup(payload)
        scope.launch {
            try {
                val feed = try {
                    read(guid, group)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (feed != null && useCurrentIndex() == start) {
                    keep(guid, feed)
                    onPayloadFeed()
                }
            } finally {
                if (feedsIndex == start) reading.remove(guid)
            }
        }
    }
}
