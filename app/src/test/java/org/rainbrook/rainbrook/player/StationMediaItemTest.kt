@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import android.os.Bundle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StationMediaItemTest {
    @Test fun typedStationItemGivesRelayEventAndKeepsStreamAndName() {
        val address = "https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w"
        val item = stationMediaItem(StationPlay("typed", listOf("https://stream.example/live"), emptyList(), address), "Station")
        assertTrue(isStationItem(item))
        assertEquals("https://stream.example/live", item.localConfiguration!!.uri.toString())
        assertEquals("Station", item.mediaMetadata.title)
        assertEquals(listOf("https://stream.example/live"), item.mediaMetadata.extras!!.getStringArrayList(MEDIA_SOURCES))
        assertEquals(parseRelayEvent(address), stationRelayEvent(item))
    }

    @Test fun stationItemKeepsEachStreamAndPlaysTheFirst() {
        val streams = listOf("https://stream.example/a", "https://stream.example/b")
        val item = stationMediaItem(StationPlay("feed", streams, emptyList(), null), "Feed")
        assertEquals(streams[0], item.localConfiguration!!.uri.toString())
        assertEquals(streams, item.mediaMetadata.extras!!.getStringArrayList(MEDIA_SOURCES))
    }

    @Test fun feedStationItemGivesNoRelayEventAfterMetadataChange() {
        val item = stationMediaItem(StationPlay("feed", listOf("https://stream.example/live"), emptyList(), null), "Feed")
        val extras = Bundle(item.mediaMetadata.extras).apply { putBoolean("shown", true) }
        val changed = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setTitle("Song").setExtras(extras).build()).build()
        assertTrue(isStationItem(changed))
        assertNull(stationRelayEvent(changed))
        assertEquals("Feed", changed.mediaMetadata.extras!!.getString(STATION_NAME))
    }

    @Test fun liveRowKeepsStreamAndCoverWithoutTrackInfoOrRelayEvent() {
        val row = LiveTabRow(MediumGroup.MUSIC, "live", false, "item", LiveTabSection.LIVE_NOW,
            "feed", "Live show", "Feed", "https://image.example/cover.jpg", null, null,
            "https://stream.example/live", emptyList(), true, true)
        val item = liveRowMediaItem(row)
        assertEquals("live:item", item.mediaId)
        assertEquals(row.streamUrl, item.localConfiguration!!.uri.toString())
        assertEquals(row.title, item.mediaMetadata.title)
        assertEquals(row.imageUrl, item.mediaMetadata.artworkUri.toString())
        assertTrue(isStationItem(item))
        assertFalse(item.mediaMetadata.extras!!.containsKey(TRACK_INFO))
        assertNull(stationRelayEvent(item))
        assertTrue(stationLiveValues(item).isEmpty())
        assertFalse(item.mediaMetadata.extras!!.containsKey(LIVE_VALUE_URIS))
    }

    @Test fun stationAndLiveRowKeepLiveValuesInFeedSequence() {
        val values = listOf(
            LiveValueTag("https://relay.example.org/event?event_id=abc", "socket.io"),
            LiveValueTag("https://relay.example.org/v1/liveitems/abc", "musicindex"))
        val station = stationMediaItem(StationPlay("feed", listOf("https://stream.example/live"), values, null), "Feed")
        val row = LiveTabRow(MediumGroup.MUSIC, "live", false, "item", LiveTabSection.LIVE_NOW,
            "feed", "Live show", "Feed", null, null, null, "https://stream.example/live", values, true, true)
        listOf(station, liveRowMediaItem(row)).forEach { item ->
            assertEquals(values, stationLiveValues(item))
            val changed = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setTitle("Song").build()).build()
            assertEquals(values, stationLiveValues(changed))
        }
    }

    @Test fun missingAndUnequalListsGiveNoLiveValues() {
        val item = stationMediaItem(StationPlay("feed", listOf("https://stream.example/live"), emptyList(), null), "Feed")
        assertEquals(emptyList<LiveValueTag>(), stationLiveValues(item))
        assertFalse(item.mediaMetadata.extras!!.containsKey(LIVE_VALUE_URIS))
        assertFalse(item.mediaMetadata.extras!!.containsKey(LIVE_VALUE_PROTOCOLS))
        listOf(
            Bundle().apply { putStringArrayList(LIVE_VALUE_URIS, arrayListOf("uri")) },
            Bundle().apply { putStringArrayList(LIVE_VALUE_PROTOCOLS, arrayListOf("protocol")) },
            Bundle().apply {
                putStringArrayList(LIVE_VALUE_URIS, arrayListOf("uri"))
                putStringArrayList(LIVE_VALUE_PROTOCOLS, arrayListOf("one", "two"))
            },
        ).forEach { extras ->
            val changed = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
            assertTrue(stationLiveValues(changed).isEmpty())
        }
    }

    @Test fun emptyOrRefusedAddressGivesNoRelayEvent() {
        listOf("", "not an address").forEach { address ->
            val item = stationMediaItem(StationPlay("typed", listOf("https://stream.example/live"), emptyList(), address), "Station")
            assertNull(address, stationRelayEvent(item))
        }
    }
}
