package org.rainbrook.rainbrook.search

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.SearchList
import uniffi.musicindex_ffi.SearchListEffect
import uniffi.musicindex_ffi.SearchListEvent
import uniffi.musicindex_ffi.SearchListView

class SearchListRunner(
    private val list: SearchList,
    private val get: (url: String, abort: Abort) -> HttpResult,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
) {
    private val state = MutableStateFlow(list.view())
    val views: StateFlow<SearchListView> = state.asStateFlow()
    private val closed = AtomicBoolean(false)
    private val jobs = mutableMapOf<Job, Abort?>()

    fun send(event: SearchListEvent) {
        scope.launch(events) {
            if (closed.get()) return@launch
            val effects = list.update(event)
            if (event == SearchListEvent.Closed) cancelJobs()
            effects.forEach(::perform)
            state.value = list.view()
        }
    }

    private fun perform(effect: SearchListEffect) {
        val abort = if (effect is SearchListEffect.Send) Abort() else null
        val job = scope.launch(events, start = CoroutineStart.LAZY) {
            when (effect) {
                is SearchListEffect.Send -> {
                    try {
                        val result = suspendCancellableCoroutine<HttpResult> { continuation ->
                            val worker = scope.launch(io) {
                                try {
                                    continuation.resume(runInterruptible { get(effect.url, abort!!) })
                                } catch (error: Exception) {
                                    continuation.resumeWithException(error)
                                }
                            }
                            continuation.invokeOnCancellation { abort!!.abort(); worker.cancel() }
                        }
                        ensureActive()
                        send(SearchListEvent.Response(effect.request, result.status.toUShort(), result.retryAfter,
                            result.body, clock().toULong()))
                    } catch (_: IOException) {
                        ensureActive()
                        send(SearchListEvent.NetworkFailed(effect.request))
                    } finally {
                        abort!!.abort()
                    }
                }
                is SearchListEffect.WakeAt -> {
                    val now = clock().toULong()
                    val wait = if (effect.atMs > now) effect.atMs - now else 0uL
                    delay(wait.coerceAtMost(Long.MAX_VALUE.toULong()).toLong())
                    send(SearchListEvent.Clock(clock().toULong()))
                }
            }
        }
        jobs[job] = abort
        job.invokeOnCompletion { scope.launch(events) { jobs.remove(job) } }
        job.start()
    }

    private fun cancelJobs() {
        jobs.forEach { (job, abort) -> abort?.abort(); job.cancel() }
        jobs.clear()
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        // This scope must also close when the owner scope has been canceled.
        scope.launch(events + NonCancellable) {
            cancelJobs()
            list.close()
        }
    }
}
