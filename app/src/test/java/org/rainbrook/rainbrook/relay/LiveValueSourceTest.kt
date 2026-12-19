package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.util.concurrent.Executor
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class LiveValueSourceTest {
    // URIs and bodies: relay-client/cases/live-item-cases.json at musicindex-lib b9ca06b.
    private val socketUri = "https://relay.example.org:8443/event?event_id=abc"
    private val documentUri = "https://relay.example.org:8443/v1/liveitems/abc"
    private val documentBody = "{\"protocol\": \"musicindex\", \"version\": 1, \"event_id\": \"abc\", \"metadata_url\": \"https://relay.example.org:8443/custom/metadata\", \"remote_value_url\": \"https://relay.example.org:8443/unused/value\", \"events_url\": \"https://relay.example.org:8443/custom/events\", \"socket_io_url\": \"https://relay.example.org:8443/event?event_id=abc\", \"display_url\": \"https://relay.example.org:8443/custom/display\", \"display_events_url\": \"https://relay.example.org:8443/custom/display/events\"}"
    private val fallback = LiveItemEvent(parseRelayEvent(socketUri), null)
    private val direct = Executor { it.run() }

    private class Transport(var response: () -> HttpResult) : RelayTransport {
        data class Request(val url: String, val accept: String?, val timeout: Double)
        val requests = mutableListOf<Request>()
        override fun get(url: String, accept: String?, timeoutSeconds: Double, abort: Abort): HttpResult {
            requests.add(Request(url, accept, timeoutSeconds))
            return response()
        }
        override fun post(url: String, body: ByteArray, timeoutSeconds: Double, abort: Abort,
            contentType: String): HttpResult = error("Unexpected POST")
        override fun openLines(url: String, lastEventId: String?, timeoutSeconds: Double, abort: Abort): LineStream =
            error("Unexpected stream")
    }

    @Test fun documentGivesEventAndUsesDocumentRequest() {
        val transport = Transport { HttpResult(200, documentBody.toByteArray()) }
        val loaded = LiveValueSource(direct, transport).load(documentUri) as LiveValueSource.Document.Loaded
        val value = loaded.value
        assertEquals(LiveSource.RELAY, value.source)
        assertEquals("https://relay.example.org:8443/custom/display", value.event.displayUrl)
        assertEquals("https://relay.example.org:8443/custom/events", value.event.valueEventsUrl)
        assertEquals(RelayEventForm.LIVE_ITEMS, value.event.form)
        assertEquals(listOf(Transport.Request(documentUri, "application/json", 10.0)), transport.requests)
    }

    @Test fun redirectedDocumentUsesFinalUrlForRelativeRoutes() {
        val body = "{\"protocol\": \"musicindex\", \"version\": 1, \"event_id\": \"DFnUwDM1mzcljaF4pI9Q6w\", \"metadata_url\": \"/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w/metadata\", \"remote_value_url\": \"/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w/remoteValue\", \"events_url\": \"/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w/events\", \"socket_io_url\": \"/event?event_id=DFnUwDM1mzcljaF4pI9Q6w\"}"
        val transport = Transport { HttpResult(200, body.toByteArray(), url = "https://redirect.example/v1/liveitems/abc") }
        val value = (LiveValueSource(direct, transport).load(documentUri) as LiveValueSource.Document.Loaded).value
        assertEquals("https://redirect.example/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w/metadata", value.event.metadataUrl)
        assertEquals("https://redirect.example/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w/events", value.event.valueEventsUrl)
        assertEquals(documentUri, transport.requests.single().url)
    }

    @Test fun unknownEventGivesNoEvent() {
        val transport = Transport { HttpResult(404, "{\"error\":\"event_not_found\"}".toByteArray()) }
        assertEquals(LiveValueSource.Document.NoEvent, LiveValueSource(direct, transport).load(documentUri))
    }

    @Test fun otherFailuresGiveFailed() {
        val transport = Transport { HttpResult(500, documentBody.toByteArray()) }
        val source = LiveValueSource(direct, transport)
        assertEquals(LiveValueSource.Document.Failed, source.load(documentUri))
        // A 404 with another body is a failed read, not a missing event.
        transport.response = { HttpResult(404, "{\"error\":\"other\"}".toByteArray()) }
        assertEquals(LiveValueSource.Document.Failed, source.load(documentUri))
        transport.response = { HttpResult(200, "{}".toByteArray()) }
        assertEquals(LiveValueSource.Document.Failed, source.load(documentUri))
        listOf(-1, 65536).forEach { status ->
            transport.response = { HttpResult(status, documentBody.toByteArray()) }
            assertEquals(LiveValueSource.Document.Failed, source.load(documentUri))
        }
        transport.response = { throw IOException("Offline") }
        assertEquals(LiveValueSource.Document.Failed, source.load(documentUri))
    }

    @Test fun probeSelectsRelayForJsonAndSocketForHtmlAndRelayForIoFailure() {
        val transport = Transport { HttpResult(200, "{}".toByteArray()) }
        val source = LiveValueSource(direct, transport)
        assertEquals(LiveSource.RELAY, source.decide(fallback.event))
        transport.response = { HttpResult(200, "<html>Socket.IO</html>".toByteArray()) }
        assertEquals(LiveSource.SOCKET_IO, source.decide(fallback.event))
        transport.response = { throw IOException("Offline") }
        assertEquals(LiveSource.RELAY, source.decide(fallback.event))
        assertTrue(transport.requests.all { it.url == fallback.event.displayUrl && it.timeout == 10.0 })
    }
}
