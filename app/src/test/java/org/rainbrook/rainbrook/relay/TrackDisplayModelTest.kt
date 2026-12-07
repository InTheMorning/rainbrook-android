package org.rainbrook.rainbrook.relay

import org.junit.Assert.*
import org.junit.Test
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
        sendEvent()
        model.update(RelayUpdate.Status(RelayStatus.Waiting(3u)))
        assertTrue(applies.single().canceled)
        assertEquals(listOf<ShownTrack?>(null), shown)
        applies.single().run()
        assertEquals(1, shown.size)
    }

    @Test fun notFoundAndNotReservedClearTheTrack() {
        for (reason in listOf(RelayStopReason.NOT_FOUND, RelayStopReason.NOT_RESERVED)) {
            sendEvent()
            model.update(RelayUpdate.Status(RelayStatus.Stopped(reason)))
            assertTrue(applies.last().canceled)
            assertNull(shown.last())
        }
        assertEquals(2, shown.size)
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
        sendEvent()
        sendEvent(urlBody)
        snapshot(nullBody)
        assertTrue(applies.all { it.canceled })
        applies.forEach { it.run() }
        assertEquals(listOf<ShownTrack?>(null), shown)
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

    companion object {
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
