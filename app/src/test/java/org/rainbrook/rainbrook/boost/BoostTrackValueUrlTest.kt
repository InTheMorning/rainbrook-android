package org.rainbrook.rainbrook.boost

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.boostTrackValueUrl

/**
 * musicindex ADR 0149 R-PODSEARCH-5 item 4: the track value URL is in the group of the queue item. The podcast
 * group also asks for the songs of the episode (Rainbrook ADR 0047 §Where auto-boost applies).
 */
class BoostTrackValueUrlTest {
    private fun queueItem(group: MediumGroup) =
        FeedPageItem(group = group, feedGuid = "s", trackGuid = "e", title = "Episode", artist = null, imageUrl = null,
            audioUrl = "https://audio.example/e", candidates = emptyList(), durationSecs = null, isExplicit = false,
            versions = emptyList())

    @Test fun podcastQueueItemGivesThePodcastValueUrl() {
        val item = queueItem(MediumGroup.PODCAST)
        assertEquals("https://api.musicindex.org/podcast/v1/feeds/s/tracks/e?include=payment_routes%2Cvalue_time_splits%2Clocal_value_time_splits%2Csource_enclosures",
            boostTrackValueUrl("https://api.musicindex.org", item.feedGuid, item.trackGuid, item.group))
    }

    @Test fun musicQueueItemGivesTheMusicValueUrl() {
        val item = queueItem(MediumGroup.MUSIC)
        assertEquals("https://api.musicindex.org/v1/feeds/s/tracks/e?include=payment_routes%2Csource_enclosures",
            boostTrackValueUrl("https://api.musicindex.org", item.feedGuid, item.trackGuid, item.group))
    }
}
