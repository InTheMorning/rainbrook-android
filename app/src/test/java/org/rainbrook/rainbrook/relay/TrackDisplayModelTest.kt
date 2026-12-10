package org.rainbrook.rainbrook.relay

import org.rainbrook.rainbrook.cover.CoverSource
import org.junit.Assert.*
import org.junit.Test
import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import org.rainbrook.rainbrook.IcyMetadataReader
import uniffi.musicindex_ffi.IcyText
import uniffi.musicindex_ffi.RelayServerSentEvent
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayStopReason
import uniffi.musicindex_ffi.RelayUpdate
import uniffi.musicindex_ffi.parseRelayEvent
import uniffi.musicindex_ffi.relayArtworkUrl

class TrackDisplayModelTest {
    private val event = parseRelayEvent("https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w")
    private val shown = mutableListOf<ShownTrack?>()
    private val applies = mutableListOf<Apply>()
    private val model = TrackDisplayModel(event, { 2.5 }, { delay, action ->
        Apply(delay, action).also { applies.add(it) }
    }, shown::add)

    private class Apply(val delay: Long, val action: () -> Unit) : Cancelable {
        var canceled = false
        override fun cancel() { canceled = true }
        fun run() { if (!canceled) action() }
    }

    private fun snapshot(body: String) = model.update(RelayUpdate.Snapshot(body.toByteArray(Charsets.UTF_8)))
    private fun streamed(body: String) = RelayServerSentEvent("display", null, body)
    private fun sendEvent(body: String = relayBody) = model.update(RelayUpdate.Event(streamed(body)))
    private fun icy(text: String) = model.icyText(IcyText(text, null, null))

    @Test fun snapshotShowsTheTrackImmediately() {
        snapshot(relayBody)
        assertEquals("Miles Davis", shown.single()?.artist)
        assertEquals("Pharaoh's Dance", shown.single()?.title)
        assertTrue(applies.isEmpty())
    }

    @Test fun eventWaitsForBufferedAudio() {
        sendEvent()
        assertEquals(2500L, applies.single().delay)
        assertTrue(shown.isEmpty())
        applies.single().run()
        assertEquals("Pharaoh's Dance", shown.single()?.title)
    }

    @Test fun artworkUsesTheBindingUrlOrThePayloadUrl() {
        snapshot(relayBody)
        assertEquals(relayArtworkUrl(event, "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2"), shown.last()?.artworkUrl)
        assertNotNull(shown.last()?.artworkUrl)
        snapshot(urlBody)
        assertEquals("https://example.com/artwork.jpg", shown.last()?.artworkUrl)
        snapshot(noArtworkBody)
        assertNull(shown.last()?.artworkUrl)
    }

    @Test fun waitingCancelsPendingAppliesAndClearsTheTrack() {
        snapshot(urlBody)
        sendEvent()
        model.update(RelayUpdate.Status(RelayStatus.Waiting(3u)))
        assertTrue(applies.single().canceled)
        assertEquals(listOf("Title", null), shown.map { it?.title })
        applies.single().run()
        assertEquals(2, shown.size)
    }

    @Test fun notFoundAndNotReservedClearTheTrack() {
        for (reason in listOf(RelayStopReason.NOT_FOUND, RelayStopReason.NOT_RESERVED)) {
            snapshot(urlBody)
            sendEvent()
            model.update(RelayUpdate.Status(RelayStatus.Stopped(reason)))
            assertTrue(applies.last().canceled)
            assertNull(shown.last())
        }
        assertEquals(4, shown.size)
    }

    @Test fun invalidPayloadDoesNotChangePendingAppliesOrTheTrack() {
        sendEvent()
        snapshot(invalidBody)
        sendEvent(invalidBody)
        assertTrue(shown.isEmpty())
        assertEquals(1, applies.size)
        assertFalse(applies.single().canceled)
        applies.single().run()
        assertEquals("Pharaoh's Dance", shown.single()?.title)
    }

    @Test fun replayDoesNotChangeTheTrackOrTheSchedule() {
        model.update(RelayUpdate.Replay(streamed(relayBody)))
        assertTrue(shown.isEmpty())
        assertTrue(applies.isEmpty())
    }

    @Test fun consecutiveEventsKeepBothApplies() {
        sendEvent()
        sendEvent(urlBody)
        assertEquals(2, applies.size)
        assertFalse(applies.any { it.canceled })
        applies.forEach { it.run() }
        assertEquals(listOf("Pharaoh's Dance", "Title"), shown.map { it?.title })
    }

    @Test fun snapshotCancelsAllPendingAppliesEvenForNullTrack() {
        snapshot(urlBody)
        sendEvent()
        sendEvent(urlBody)
        snapshot(nullBody)
        assertTrue(applies.all { it.canceled })
        applies.forEach { it.run() }
        assertEquals(listOf("Title", null), shown.map { it?.title })
    }

    @Test fun nullEventClearsTheTrackAfterTheDelay() {
        snapshot(relayBody)
        sendEvent(nullBody)
        assertNotNull(shown.single())
        applies.single().run()
        assertNull(shown.last())
    }

    @Test fun otherStatusesKeepTheTrackAndPendingApply() {
        snapshot(relayBody)
        sendEvent(urlBody)
        listOf(RelayStatus.Connecting, RelayStatus.Live, RelayStatus.Stopped(RelayStopReason.REQUESTED)).forEach {
            model.update(RelayUpdate.Status(it))
        }
        assertEquals(1, shown.size)
        assertFalse(applies.single().canceled)
        applies.single().run()
        assertEquals("Title", shown.last()?.title)
    }

    @Test fun closeCancelsPendingAppliesAndIgnoresLateUpdates() {
        sendEvent()
        model.close()
        assertTrue(applies.single().canceled)
        applies.single().action()
        snapshot(relayBody)
        sendEvent()
        assertTrue(shown.isEmpty())
        assertEquals(1, applies.size)
    }

    @Test fun completedAppliesAreNotCanceled() {
        sendEvent()
        applies.single().run()
        model.close()
        assertFalse(applies.single().canceled)
    }

    @Test fun afterTheFirstIcyTextTheIcyTextReleasesTheState() {
        icy("Artist - Old Song")
        assertEquals(listOf("Old Song"), shown.map { it?.title })
        sendEvent()
        assertEquals("No timed apply after the first ICY text", 0, applies.size)
        assertEquals(1, shown.size)
        icy("Miles Davis - Pharaoh's Dance")
        assertEquals("Pharaoh's Dance", shown.last()?.title)
        assertEquals("Miles Davis", shown.last()?.artist)
        assertNotNull(shown.last()?.artworkUrl)
    }

    @Test fun theFirstIcyTextCancelsThePendingTimedApplies() {
        sendEvent()
        icy("Miles Davis - Pharaoh's Dance")
        assertTrue(applies.single().canceled)
        assertEquals("Pharaoh's Dance", shown.single()?.title)
    }

    @Test fun aReplayedStateWaitsForItsIcyText() {
        model.update(RelayUpdate.Replay(streamed(urlBody)))
        icy("Artist - Title")
        assertEquals("Title", shown.single()?.title)
    }

    @Test fun anIcyTextWithNoStateShowsTheIcyLines() {
        icy("Someone - Something")
        assertEquals(ShownTrack("Someone", "Something", null, CoverSource.Relay), shown.single())
    }

    @Test fun withIcyWaitingKeepsTheSelection() {
        sendEvent()
        icy("Miles Davis - Pharaoh's Dance")
        model.update(RelayUpdate.Status(RelayStatus.Waiting(3u)))
        assertEquals(1, shown.size)
    }

    @Test fun withIcyNotFoundRemovesTheStates() {
        sendEvent()
        icy("Miles Davis - Pharaoh's Dance")
        model.update(RelayUpdate.Status(RelayStatus.Stopped(RelayStopReason.NOT_FOUND)))
        assertEquals(ShownTrack("Miles Davis", "Pharaoh's Dance", null, CoverSource.Relay), shown.last())
    }

    @Test fun anUnchangedSelectionIsNotShownAgain() {
        icy("Miles Davis - Pharaoh's Dance")
        icy("Miles Davis - Pharaoh's Dance")
        assertEquals(1, shown.size)
    }

    private fun id3(vararg frames: Pair<String, String>) = model.icyText(checkNotNull(IcyMetadataReader.icyText(
        Metadata(frames.map { (id, value) -> TextInformationFrame(id, null, listOf(value)) }),
    )))

    @Test fun theId3TitleAloneSelectsTheState() {
        // Rainbrook ADR 0027. Case "The title alone matches when the joined text does not" of musicindex-lib d6dc955.
        sendEvent(state("Malachi", "Working Man"))
        id3("TPE1" to "Behind The Sch3m3s", "TIT2" to "Malachi - Working Man")
        assertEquals(ShownTrack("Malachi", "Working Man", null, CoverSource.Relay), shown.single())
    }

    @Test fun theSegmentFrameSelectsTheStateWithItsPlayId() {
        // Rainbrook ADR 0030. Case "States with different play IDs and one song line stay in the list".
        sendEvent(state("Artist One", "One", songLine = "Show Host - Episode 12", playId = "ls-1-3"))
        sendEvent(state("Artist Two", "Two", songLine = "Show Host - Episode 12", playId = "ls-1-3-30665"))
        fun segment(playId: String) = model.icyText(checkNotNull(IcyMetadataReader.icyText(Metadata(
            IcyInfo(ByteArray(0), "Show Host - Episode 12", null),
            TextInformationFrame("TXXX", "musicindex", listOf("""{"schema":"musicindex.hls/2","playId":"$playId"}""")),
        ))))
        segment("ls-1-3")
        assertEquals(listOf("One"), shown.map { it?.title })
        segment("ls-1-3-30665")
        assertEquals(listOf("One", "Two"), shown.map { it?.title })
    }

    @Test fun theId3FramesOfAnHlsSegmentReleaseTheStateOfTheirPlayId() {
        // Rainbrook ADR 0030 and task hls-001: the frames of a segment of the test station (TPE1, TIT2 and TXXX).
        fun segment(artist: String, title: String, playId: String) = id3(
            "TPE1" to artist,
            "TIT2" to title,
            "TXXX" to """{"schema":"musicindex.hls/2","playId":"$playId"}""",
        )
        sendEvent(state("Artist One", "One", playId = "ls-7-1"))
        segment("Artist One", "One", "ls-7-1")
        assertEquals(listOf(ShownTrack("Artist One", "One", null, CoverSource.Relay)), shown)
        // The state of the next song arrives before the listener hears it. The display waits for its segment.
        sendEvent(state("Artist Two", "Two", playId = "ls-7-2"))
        segment("Artist One", "One", "ls-7-1")
        assertEquals(listOf("One"), shown.map { it?.title })
        segment("Artist Two", "Two", "ls-7-2")
        assertEquals(listOf("One", "Two"), shown.map { it?.title })
    }

    @Test fun closeIgnoresLateIcyTexts() {
        model.close()
        icy("Miles Davis - Pharaoh's Dance")
        assertTrue(shown.isEmpty())
    }

    companion object {
        private fun state(artist: String, title: String, songLine: String? = null, playId: String? = null): String {
            val extra = listOfNotNull(
                songLine?.let { "\"songLine\": \"$it\"" },
                playId?.let { "\"playId\": \"$it\"" },
            ).joinToString("") { ", $it" }
            return """{"track": {"artist": "$artist", "title": "$title", "artwork": null$extra}}"""
        }

        // Payload text from musicindex-lib d1732ec, relay-client/cases/track-display-cases.json.
        private val relayBody = """{
            "track": {
                "artist": "Miles Davis",
                "title": "Pharaoh's Dance",
                "artwork": {
                    "sha256": "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2",
                    "mime": "image/jpeg"
                }
            }
        }"""
        private val urlBody = """{
            "track": {
                "artist": "Artist",
                "title": "Title",
                "artwork": {
                    "url": "https://example.com/artwork.jpg"
                }
            }
        }"""
        private val nullBody = """{
            "track": null
        }"""
        private val invalidBody = """[]"""
        private val noArtworkBody = """{
            "track": {
                "artist": "Artist",
                "title": "Title",
                "artwork": null
            }
        }"""
    }
}
