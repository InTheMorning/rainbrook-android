package org.rainbrook.rainbrook.boost

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.ListHttp
import uniffi.musicindex_ffi.*

private const val BASE = "https://node.example"
private val host = route("Host")
private val artist = route("Artist")

private fun route(name: String) =
    """{"route_type":"node","address":"${"02" + "ab".repeat(32)}","recipient_name":"$name","split":100,"fee":false}"""

internal fun episodeValue(playId: String = "play", show: String = """ "Homegrown Hits" """) = requireNotNull(boostReadTrackValue(
    """{"data":{"feed_guid":"F","track_guid":"T","title":"Episode 164","feed_title":$show,"payment_routes":[$host],
        "value_time_splits":[
          {"remote_feed_guid":"album","remote_item_guid":"First","start_time":10,"duration":10,"remote_percentage":99},
          {"remote_feed_guid":"album","remote_item_guid":"Second","start_time":30,"duration":10,"remote_percentage":99}
        ]}}""".toByteArray(), playId))

internal fun episodeOptions() = answer(200, """{"api_version":"1","capabilities":["track_batch"],
    "entity_types":[],"include_params":{},"medium_groups":[],"node_pubkey":"node","search_filters":{}}""")

internal fun episodeBatch(secondKnown: Boolean = true): HttpResult {
    fun row(title: String, known: Boolean): String {
        val track = if (known) """{"feed_guid":"album","track_guid":"$title","title":"$title",
            "feed_title":"Song Album","release_artist":"Band","payment_routes":[$artist],
            "created_at":0,"updated_at":0,"explicit":false}""" else "null"
        return """{"feed_guid":"album","track_guid":"$title","superseded_by":null,"track":$track}"""
    }
    return answer(200, """{"data":[${row("First", true)},${row("Second", secondKnown)}],
        "meta":{"api_version":"1","node_pubkey":"node"},"pagination":{"has_more":false}}""")
}

internal fun knownEpisodeOptions() = NodeOptionsView(nodeOptions(200u, episodeOptions().body), NodeOptionsState.Known, false)

private fun answer(status: Int, body: String = "") = HttpResult(status, body.toByteArray())

class EpisodePlaySongsTest {
    private fun TestScope.songs(http: ListHttp) = requireNotNull(EpisodePlaySongs.create<String>(
        BASE, episodeValue(), "play", this, StandardTestDispatcher(testScheduler), MutableStateFlow("en"), http,
        io = StandardTestDispatcher(testScheduler), options = flowOf(knownEpisodeOptions())))

    @Test fun backgroundSongsUseDefaultsAndAcceptOptionsBeforeResume() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val options = MutableStateFlow<NodeOptionsView?>(NodeOptionsView(null, NodeOptionsState.Loading, true))
        val started = MutableStateFlow(false)
        val requests = mutableListOf<String>()
        val rule = "musicindex ADR 0125 R-API-4"
        val songs = requireNotNull(EpisodePlaySongs.create<String>(BASE, episodeValue(), "play", this, dispatcher,
            MutableStateFlow("en"), { url, _, _ ->
                requests += url
                if (url.contains("track-batch")) episodeBatch() else throw IOException("Offline")
            }, dispatcher, options = options, processStarted = started))
        try {
            songs.start {}
            testScheduler.runCurrent()
            assertTrue(rule, requests.isNotEmpty())
            assertTrue(rule, requests.none { it.contains("track-batch") })
            options.value = knownEpisodeOptions()
            testScheduler.runCurrent()
            started.value = true
            testScheduler.runCurrent()
            assertTrue(rule, requests.any { it.contains("track-batch") })
            assertEquals(rule, "First", songs.shownSong(12.0)?.title)
        } finally {
            songs.close()
        }
    }

    @Test fun optionsEnableOneBatchAndManualBoostFollowsPosition() = runTest {
        val requests = mutableListOf<Pair<String, String?>>()
        val songs = songs { url, body, _ ->
            requests += url to body
            episodeBatch(secondKnown = false)
        }
        try {
            songs.move(12.0)
            assertEquals(EpisodeBoost.Reading, songs.manual(12.0, "en"))
            songs.start {}
            testScheduler.runCurrent()
            assertEquals(listOf("$BASE/v1/track-batch?include=payment_routes"), requests.map { it.first })
            assertEquals("""{"tracks":[{"feed_guid":"album","track_guid":"First"},{"feed_guid":"album","track_guid":"Second"}]}""",
                requests.last().second)
            val song = songs.manual(12.0, "en") as EpisodeBoost.Ready
            val target = song.target as ManualBoostTarget.OnDemand
            assertEquals("First", target.title)
            assertNotNull(target.payload.episodePart)
            val gap = songs.manual(25.0, "en") as EpisodeBoost.Ready
            assertEquals("Episode 164", (gap.target as ManualBoostTarget.OnDemand).title)
            assertNull(gap.note)
            val unknown = songs.manual(32.0, "en") as EpisodeBoost.Ready
            assertEquals(gap.target, unknown.target)
            assertNotNull(unknown.note)
            assertNotEquals(unknown.note, (songs.manual(32.0, "fr") as EpisodeBoost.Ready).note)
        } finally {
            songs.close()
        }
    }

    @Test fun visitsWaitAfterThePlayEndsAndUnknownVisitsDoNotPay() = runTest {
        val songs = songs { _, _, _ ->
            episodeBatch(secondKnown = false)
        }
        try {
            songs.start {}
            val first = PlayMoment("first-visit", "item", 10.0, 10.0)
            songs.songLeft(0u, first, "first")
            songs.songLeft(1u, first.copy(playId = "second-visit"), "second")
            assertTrue(songs.takePayments().isEmpty())
            songs.end()
            assertFalse(songs.canRemove)
            testScheduler.runCurrent()
            val payment = songs.takePayments().single()
            assertEquals(first, payment.moment)
            assertEquals("first", payment.context)
            assertEquals("Band", payment.artist)
            assertTrue(songs.canRemove)
        } finally {
            songs.close()
        }
    }

    @Test fun openingTheSheetRetriesFailedReadsAndFailedVisitsDoNotPay() = runTest {
        var batches = 0
        val songs = songs { _, _, _ ->
            if (++batches == 1) answer(500) else episodeBatch()
        }
        try {
            songs.move(12.0)
            songs.start {}
            testScheduler.runCurrent()
            assertEquals(EpisodeBoost.Failed, songs.manual(12.0, "en"))
            songs.songLeft(0u, PlayMoment("failed", "item", 10.0, 10.0), "failed")
            assertTrue(songs.takePayments().isEmpty())
            songs.sheetOpened(12.0)
            assertEquals(EpisodeBoost.Reading, songs.manual(12.0, "en"))
            testScheduler.runCurrent()
            assertNotNull((songs.manual(12.0, "en") as EpisodeBoost.Ready).target)
            assertEquals(2, batches)
            assertTrue(songs.takePayments().isEmpty())
        } finally {
            songs.close()
        }
    }

    @Test fun theShownSongIsTheKnownSongInItsPayableRange() = runTest {
        val songs = songs { _, _, _ ->
            episodeBatch(secondKnown = false)
        }
        try {
            assertNull(songs.shownSong(12.0))
            var reads = 0
            songs.hold { reads++ }
            songs.start {}
            testScheduler.runCurrent()
            assertTrue(reads > 0)
            assertEquals(EpisodeSongDisplay("First", "Band", null), songs.shownSong(12.0))
            assertNull(songs.shownSong(5.0))
            assertNull(songs.shownSong(25.0))
            assertNull(songs.shownSong(32.0))
        } finally {
            songs.release()
            songs.close()
        }
    }

    @Test fun previousAndNextGoToTheSongStarts() = runTest {
        val songs = songs { _, _, _ -> episodeBatch() }
        try {
            songs.start {}
            testScheduler.runCurrent()
            assertEquals(30.0, songs.previous(33.5), 0.0)
            assertEquals(10.0, songs.previous(33.0), 0.0)
            assertEquals(10.0, songs.previous(14.0), 0.0)
            assertEquals(0.0, songs.previous(12.0), 0.0)
            assertEquals(0.0, songs.previous(5.0), 0.0)
            assertEquals(10.0, songs.next(0.0, null))
            assertEquals(30.0, songs.next(12.0, 100.0))
            assertEquals(30.0, songs.next(12.0, null))
            assertNull(songs.next(32.0, 100.0))
            assertNull(songs.next(12.0, 30.0))
            assertNull(songs.next(12.0, 25.0))
        } finally {
            songs.close()
        }
    }

    /** A different play can end before the player leaves the item, so the player keeps the songs. */
    @Test fun aHeldModelStaysOpenUntilItsRelease() = runTest {
        val songs = songs { _, _, _ -> episodeBatch() }
        songs.start {}
        testScheduler.runCurrent()
        songs.hold {}
        songs.close()
        testScheduler.runCurrent()
        assertEquals("First", songs.shownSong(12.0)?.title)
        songs.release()
        testScheduler.runCurrent()
        assertNull(songs.shownSong(12.0))
    }
}
