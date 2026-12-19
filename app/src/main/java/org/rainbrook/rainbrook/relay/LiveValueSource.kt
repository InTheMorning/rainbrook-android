package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.util.concurrent.Executor
import uniffi.musicindex_ffi.LiveItemEvent
import uniffi.musicindex_ffi.LiveSource
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.RelayEventForm
import uniffi.musicindex_ffi.decideLiveSource
import uniffi.musicindex_ffi.resolveLiveItemDocument

/** The caller runs these blocking reads on [executor]. The crate selects the event and the source. */
class LiveValueSource(
    val executor: Executor,
    private val transport: RelayTransport = HttpUrlConnectionTransport(),
) {
    /** The result of one `musicindex` document read (musicindex ADR 0150 R-LIVEORDER-1 items 4 and 5). */
    sealed interface Document {
        data class Loaded(val value: LiveItemEvent) : Document
        /** The document gives no event, for example 404 `event_not_found`. */
        data object NoEvent : Document
        /** The read failed. This is one failed connection. */
        data object Failed : Document
    }

    /**
     * Reads one document. The crate decides between no event and a failed read: it gives no event for a 404, and
     * gives the fallback for each other failure. The app gives a marker as the fallback. Replace the marker when
     * the binding exports LiveDocumentResult (musicindex ADR 0150 R-LIVEORDER-1 item 5).
     */
    fun load(url: String): Document = try {
        val response = transport.get(url, "application/json", 10.0)
        if (response.status !in 0..65535) Document.Failed else when (val value = resolveLiveItemDocument(
            response.status.toUShort(), response.body, response.url ?: url, FAILED)) {
            null -> Document.NoEvent
            FAILED -> Document.Failed
            else -> Document.Loaded(value)
        }
    } catch (_: IOException) {
        Document.Failed
    }

    fun decide(event: RelayEvent): LiveSource = try {
        val response = transport.get(event.displayUrl, null, 10.0)
        decideLiveSource(response.status.takeIf { it in 0..65535 }?.toUShort(), response.body)
    } catch (_: IOException) {
        decideLiveSource(null, null)
    }

    private companion object {
        val FAILED = LiveItemEvent(RelayEvent("", "", RelayEventForm.SERVER, "", "", "", "", ""), null)
    }
}
