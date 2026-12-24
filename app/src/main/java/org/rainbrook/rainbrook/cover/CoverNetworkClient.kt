package org.rainbrook.rainbrook.cover

import coil3.getOrDefault
import coil3.network.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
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
    private val copies: CoverCopies,
    private val copyTimeoutMillis: Long,
) : NetworkClient {
    private val pages = CoverPermits()

    override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T {
        if (request.extras[cacheOnlyKey] == true) throw IOException("The cover is missing from the cache.")
        val view = currentCoroutineContext().job
        suspend fun load() = if (request.extras[finishDownloadKey] == true) {
            withContext(NonCancellable) { download(request, view, block) }
        } else {
            download(request, view, block)
        }
        return if (request.extras[useKey] == CoverUse.Playback) {
            load()
        } else {
            pages.withPermit(request.extras[earlyLoadKey]) { load() }
        }
    }

    private suspend fun <T> download(
        request: NetworkRequest, view: Job, block: suspend (NetworkResponse) -> T,
    ): T = coroutineScope {
        val copy = request.extras[copyDownloadKey] == true
        if (copy && !copies.allows(request.url, request.extras.getOrDefault(copyFailureCountKey))) {
            throw IOException("The copy download cannot start.")
        }
        val builder = Request.Builder().url(request.url)
        request.headers.asMap().forEach { (name, values) -> values.forEach { builder.addHeader(name, it) } }
        val call = client.newCall(builder.build())
        if (copy) call.timeout().timeout(copyTimeoutMillis, TimeUnit.MILLISECONDS)
        val started = clock()
        // The read of the body blocks its thread. Only a cancel of the call from a different thread stops it.
        val cancel = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            val answer = try {
                call.await { response ->
                    if (copy) copies.httpAnswer(request.url, response.code)
                }
            } catch (e: IOException) {
                if (copy && view.isActive) {
                    // musicindex ADR 0161 R-COVER-11 item 11: only a cover of a visible row counts for the pause.
                    if (request.extras[earlyLoadKey]?.rowVisible == false) copies.downloadFailed(request.url)
                    else copies.connectionError(request.url)
                }
                throw e
            }
            try {
                answer.use { response ->
                    val body = response.body
                    if ((body?.contentLength() ?: 0) > byteLimit) throw IOException(TOO_LARGE)
                    val headers = NetworkHeaders.Builder()
                    response.headers.forEach { (name, value) -> headers.add(name, value) }
                    block(NetworkResponse(
                        code = response.code, requestMillis = started, responseMillis = clock(),
                        headers = headers.build(),
                        body = body?.let { NetworkResponseBody(LimitedSource(it.source(), byteLimit).buffer()) },
                    ))
                }
            } catch (e: IOException) {
                if (copy && answer.isSuccessful && view.isActive) copies.downloadFailed(request.url)
                throw e
            }
        } finally {
            cancel.cancel()
        }
    }
}

internal class CoverPermits {
    private val lock = Any()
    private var available = 6
    private val visible = ArrayDeque<CancellableContinuation<Unit>>()
    private val early = ArrayDeque<CancellableContinuation<Unit>>()

    suspend fun <T> withPermit(load: EarlyLoad?, download: suspend () -> T): T {
        acquire(load != null)
        try {
            if (load != null) load.started = true
            return download()
        } finally {
            release()
        }
    }

    private suspend fun acquire(earlyLoad: Boolean) = suspendCancellableCoroutine { waiter ->
        val queue = if (earlyLoad) early else visible
        val granted = synchronized(lock) {
            if (available > 0) {
                available--
                true
            } else {
                queue.addLast(waiter)
                false
            }
        }
        if (granted) grant(waiter)
        else waiter.invokeOnCancellation { synchronized(lock) { queue.remove(waiter) } }
    }

    private fun release() {
        val waiter = synchronized(lock) {
            (visible.removeFirstOrNull() ?: early.removeFirstOrNull()).also {
                if (it == null) available++
            }
        }
        if (waiter != null) grant(waiter)
    }

    private fun grant(waiter: CancellableContinuation<Unit>) {
        waiter.resume(Unit, onCancellation = { _, _, _ -> release() })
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

private suspend fun Call.await(onAnswer: (Response) -> Unit): Response = suspendCancellableCoroutine { continuation ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) {
            onAnswer(response)
            continuation.resume(response) { _, unused, _ -> unused.close() }
        }
    })
}
