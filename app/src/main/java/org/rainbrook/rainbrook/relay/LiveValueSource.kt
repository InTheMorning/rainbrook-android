package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.util.concurrent.Executor
import uniffi.musicindex_ffi.LiveDocumentResult
import uniffi.musicindex_ffi.LiveSource
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.decideLiveSource
import uniffi.musicindex_ffi.readLiveDocument

/** The caller runs these blocking reads on [executor]. The crate selects the event and the source. */
class LiveValueSource(
    val executor: Executor,
    private val transport: RelayTransport = HttpUrlConnectionTransport(),
) {
    /** Reads one document. The crate gives the event, no event or a failed read (musicindex ADR 0150 R-LIVEORDER-1). */
    fun load(url: String): LiveDocumentResult = try {
        val response = transport.get(url, "application/json", 10.0)
        if (response.status !in 0..65535) LiveDocumentResult.Failed
        else readLiveDocument(response.status.toUShort(), response.body, response.url ?: url)
    } catch (_: IOException) {
        LiveDocumentResult.Failed
    }

    fun decide(event: RelayEvent): LiveSource = try {
        val response = transport.get(event.displayUrl, null, 10.0)
        decideLiveSource(response.status.takeIf { it in 0..65535 }?.toUShort(), response.body)
    } catch (_: IOException) {
        decideLiveSource(null, null)
    }
}
