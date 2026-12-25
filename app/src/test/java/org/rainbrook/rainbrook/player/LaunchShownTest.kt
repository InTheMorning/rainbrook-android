package org.rainbrook.rainbrook.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.musicindex_ffi.*

/** The app calls the crate rule for the start state (Rainbrook ADR 0034 §Persistence). The crate cases hold the rule. */
class LaunchShownTest {
    private fun station(id: String, streams: List<String>) =
        StationRow(stream = null, alternateStream = null, id = id, kind = StationKind.Typed, name = "Station", imageUrl = null, state = StationState.Unread,
            candidates = streams.map { MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = null,
            sources = listOf(it), title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null) },
            liveValues = emptyList(), trackInfo = null, canPlay = true, showsLiveDot = false, versions = emptyList())
    private fun live(id: String, streamUrl: String?) = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false, id = id,
        section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live show", feedTitle = "Feed", imageUrl = null,
            scheduledStart = null, scheduledEnd = null, streamUrl = streamUrl, candidates = emptyList(),
            liveValues = emptyList(), showsLiveDot = true, canPlay = true, versions = emptyList())

    @Test fun appCallsTheCrateWithOnlyPlayableRows() {
        val stations = listOf(station("playable", listOf("https://stream.example/live")), station("no-stream", emptyList()))
        assertEquals(LaunchShown.Station("playable"), launchShownFor(LastSource.Station("playable"), stations, null, true))
        assertEquals(LaunchShown.QueueItem, launchShownFor(LastSource.Station("no-stream"), stations, null, true))
        val rows = listOf(live("playable", "https://stream.example/show"), live("no-url", null))
        assertEquals(LaunchShown.WaitForLive, launchShownFor(LastSource.LiveItem("playable"), stations, null, true))
        assertEquals(LaunchShown.LiveItem("playable"), launchShownFor(LastSource.LiveItem("playable"), stations, rows, true))
        assertEquals(LaunchShown.Nothing, launchShownFor(LastSource.LiveItem("no-url"), stations, rows, false))
    }

    @Test fun crateReadsTheFileOfAnEarlierAndroidBuild() {
        assertEquals(LastSource.Station("station-1"), lastSourceRead("""{"kind":"station","id":"station-1"}""".toByteArray()))
        assertEquals(LastSource.LiveItem("item-1"), lastSourceRead("""{"kind":"live","id":"item-1"}""".toByteArray()))
        assertEquals(LastSource.Queue, lastSourceRead("""{"kind":"queue"}""".toByteArray()))
    }

    @Test fun mediaIdGivesTheSource() {
        assertEquals(LastSource.Queue, lastSourceOf("queue:abc", false))
        assertEquals(LastSource.LiveItem("item-1"), lastSourceOf("live:item-1", true))
        assertEquals(LastSource.Station("station-1"), lastSourceOf("station-1", true))
        assertNull(lastSourceOf(null, false))
    }
}
