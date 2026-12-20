package org.rainbrook.rainbrook.boost

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.boostTrackValueUrl

/**
 * musicindex ADR 0149 R-PODSEARCH-5 item 4: the track value URL is in the group of the queue item. The app has no
 * track value read yet. When it gets one, it gives `item.group` as this test does.
 */
class BoostTrackValueUrlTest {
    private fun queueItem(group: MediumGroup) =
        FeedPageItem(group, "s", "e", "Episode", null, null, "https://audio.example/e", emptyList(), null)

    @Test fun podcastQueueItemGivesThePodcastValueUrl() {
        val item = queueItem(MediumGroup.PODCAST)
        assertEquals("https://api.musicindex.org/podcast/v1/feeds/s/tracks/e?include=payment_routes",
            boostTrackValueUrl("https://api.musicindex.org", item.feedGuid, item.trackGuid, item.group))
    }

    @Test fun musicQueueItemGivesTheMusicValueUrl() {
        val item = queueItem(MediumGroup.MUSIC)
        assertEquals("https://api.musicindex.org/v1/feeds/s/tracks/e?include=payment_routes",
            boostTrackValueUrl("https://api.musicindex.org", item.feedGuid, item.trackGuid, item.group))
    }
}
