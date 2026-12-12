package org.rainbrook.rainbrook.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.musicindex_ffi.*

/** The stored last source decides the start state (Rainbrook ADR 0034 §Persistence). */
class LaunchSourceTest {
    private val station = StationRow("station-1", StationKind.Typed, "Station", null, StationState.Unread,
        listOf("https://stream.example/live"), emptyList(), null, true, false)
    private val live = LiveTabRow(MediumGroup.MUSIC, "live", false, "item-1", LiveTabSection.LIVE_NOW,
        "feed", "Live show", "Feed", null, null, null, "https://stream.example/show", emptyList(), true, true)

    @Test fun storedStationShowsTheStation() {
        assertEquals(LaunchSource.Station(station), launchSource(LastSource.Station("station-1"), listOf(station), null, true))
    }

    @Test fun deletedStationGivesTheQueueItemOrNoMiniPlayer() {
        assertEquals(LaunchSource.Queue, launchSource(LastSource.Station("deleted"), listOf(station), null, true))
        assertEquals(LaunchSource.Empty, launchSource(LastSource.Station("deleted"), listOf(station), null, false))
    }

    @Test fun storedLiveItemWaitsForTheLiveTabThenShowsWhenLiveNow() {
        assertEquals(LaunchSource.WaitForLive, launchSource(LastSource.Live("item-1"), listOf(station), null, true))
        assertEquals(LaunchSource.Live(live), launchSource(LastSource.Live("item-1"), listOf(station), listOf(live), true))
    }

    @Test fun liveItemThatIsNotLiveGivesTheQueueItemOrNoMiniPlayer() {
        assertEquals(LaunchSource.Queue, launchSource(LastSource.Live("item-1"), listOf(station), emptyList(), true))
        assertEquals(LaunchSource.Empty, launchSource(LastSource.Live("item-1"), listOf(station), emptyList(), false))
    }

    @Test fun storedQueueShowsTheQueueItemAndNotTheSelectedStation() {
        assertEquals(LaunchSource.Queue, launchSource(LastSource.Queue, listOf(station), null, true))
        assertEquals(LaunchSource.Empty, launchSource(LastSource.Queue, listOf(station), null, false))
    }

    @Test fun missingOrBadFileGivesTheStoredQueue() {
        assertNull(LastSource.read(null))
        assertNull(LastSource.read("not json".toByteArray()))
        assertNull(LastSource.read("""{"kind":"other"}""".toByteArray()))
        assertEquals(LaunchSource.Queue, launchSource(LastSource.read(null), listOf(station), null, true))
    }

    @Test fun fileKeepsEachSource() {
        listOf(LastSource.Station("station-1"), LastSource.Live("item-1"), LastSource.Queue).forEach {
            assertEquals(it, LastSource.read(it.toJson()))
        }
    }

    @Test fun mediaIdGivesTheSource() {
        assertEquals(LastSource.Queue, LastSource.of("queue:abc", false))
        assertEquals(LastSource.Live("item-1"), LastSource.of("live:item-1", true))
        assertEquals(LastSource.Station("station-1"), LastSource.of("station-1", true))
        assertNull(LastSource.of(null, false))
    }
}
