package org.rainbrook.rainbrook.cover

import coil3.network.*
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.*
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer

/**
 * Downloads covers. A maximum of 6 page covers load at the same time, until the end of the body. A playback cover
 * does not wait for them.
 */
internal class CoverNetworkClient(
    private val client: OkHttpClient,
    private val clock: () -> Long,
    private val byteLimit: Long,
) : NetworkClient {
    private val pages = Semaphore(6)

    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T {
        suspend fun downloadToCache() = withContext(NonCancellable) { download(request, block) }
        val finishDownload = request.extras[finishDownloadKey] == true
        return if (request.extras[useKey] == CoverUse.Playback) {
            if (finishDownload) downloadToCache() else download(request, block)
        } else {
            pages.withPermit {
                if (finishDownload) downloadToCache() else download(request, block)
            }
        }
    }

    private suspend fun <T> download(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T = coroutineScope {
        val builder = Request.Builder().url(request.url)
        request.headers.asMap().forEach { (name, values) -> values.forEach { builder.addHeader(name, it) } }
        val call = client.newCall(builder.build())
        val started = clock()
        // The read of the body blocks its thread. Only a cancel of the call from a different thread stops it.
        val cancel = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            call.await().use { response ->
                val body = response.body
                if ((body?.contentLength() ?: 0) > byteLimit) throw IOException(TOO_LARGE)
                val headers = NetworkHeaders.Builder()
                response.headers.forEach { (name, value) -> headers.add(name, value) }
                block(NetworkResponse(
                    code = response.code, requestMillis = started, responseMillis = clock(), headers = headers.build(),
                    body = body?.let { NetworkResponseBody(LimitedSource(it.source(), byteLimit).buffer()) },
                ))
            }
        } finally {
            cancel.cancel()
        }
    }
}

private const val TOO_LARGE = "Cover exceeds the byte limit."

/** Stops a body that has no `Content-Length` and is too large. */
private class LimitedSource(source: Source, private val limit: Long) : ForwardingSource(source) {
    private var total = 0L

    override fun read(sink: Buffer, byteCount: Long): Long {
        val count = super.read(sink, byteCount)
        if (count > 0) total += count
        if (total > limit) throw IOException(TOO_LARGE)
        return count
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) =
            continuation.resume(response) { _, unused, _ -> unused.close() }
    })
}
