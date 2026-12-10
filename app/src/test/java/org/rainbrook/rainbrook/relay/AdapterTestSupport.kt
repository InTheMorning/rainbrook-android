package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.util.concurrent.*
import org.junit.Assert.*
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayStopReason
import uniffi.musicindex_ffi.RelayUpdate

internal fun <T> BlockingQueue<T>.next(): T = poll(5, TimeUnit.SECONDS) ?: error("The queue gave no value.")

internal class ManualScheduler : ScheduledThreadPoolExecutor(1) {
    class Timer(command: Runnable, val seconds: Long) : FutureTask<Unit>(command, Unit), ScheduledFuture<Unit> {
        override fun getDelay(unit: TimeUnit): Long = unit.convert(seconds, TimeUnit.SECONDS)
        override fun compareTo(other: Delayed): Int = getDelay(TimeUnit.NANOSECONDS).compareTo(other.getDelay(TimeUnit.NANOSECONDS))
    }
    val timers = LinkedBlockingQueue<Timer>()
    override fun schedule(command: Runnable, delay: Long, unit: TimeUnit): ScheduledFuture<*> =
        Timer(command, unit.toSeconds(delay)).also { timers.put(it) }

    fun nextTimer(): Timer {
        while (true) {
            val timer = timers.next()
            if (!timer.isCancelled) return timer
        }
    }
}

internal class FakeTransport : RelayTransport {
    class Request(val method: String, val url: String, val accept: String?, val timeout: Double, val body: ByteArray? = null) {
        val result = CompletableFuture<HttpResult>()
        val aborted = CountDownLatch(1)
        fun respond(status: Int = 200, body: String = "{}") { result.complete(HttpResult(status, body.toByteArray())) }
        fun fail() { result.completeExceptionally(IOException("No response.")) }
    }
    class Open(val url: String, val lastEventId: String?, val timeout: Double) {
        val result = CompletableFuture<LineStream>()
    }
    val requests = LinkedBlockingQueue<Request>()
    val streams = LinkedBlockingQueue<Open>()
    var allowLateOpen = false

    private fun <T> await(result: CompletableFuture<T>): T = try {
        result.get()
    } catch (_: InterruptedException) {
        throw IOException("The operation was canceled.")
    } catch (error: ExecutionException) {
        throw error.cause as IOException
    }

    override fun get(url: String, accept: String?, timeoutSeconds: Double, abort: Abort): HttpResult =
        Request("GET", url, accept, timeoutSeconds).let { send(it, abort) }

    override fun post(url: String, body: ByteArray, timeoutSeconds: Double, abort: Abort, contentType: String): HttpResult =
        Request("POST", url, null, timeoutSeconds, body).let { send(it, abort) }

    private fun send(request: Request, abort: Abort): HttpResult {
        abort.register { request.aborted.countDown() }
        requests.put(request)
        return await(request.result)
    }

    override fun openLines(url: String, lastEventId: String?, timeoutSeconds: Double, abort: Abort): LineStream {
        val open = Open(url, lastEventId, timeoutSeconds)
        streams.put(open)
        if (!allowLateOpen) return await(open.result)
        while (true) {
            try {
                return open.result.get()
            } catch (_: InterruptedException) {
                // This fake can give a stream after cancellation.
            }
        }
    }

}

internal class FakeLines(override val status: Int = 200) : LineStream {
    sealed interface Read {
        class Line(val text: String) : Read
        object End : Read
        object Fail : Read
    }
    val reads = LinkedBlockingQueue<Read>()
    val reading = CountDownLatch(1)
    val closed = CountDownLatch(1)
    override fun readLine(): String? {
        reading.countDown()
        return try {
            when (val read = requireNotNull(reads.take())) {
                is Read.Line -> read.text
                Read.End -> null
                Read.Fail -> throw IOException("The read failed.")
            }
        } catch (_: InterruptedException) {
            throw IOException("The read was canceled.")
        }
    }
    override fun close() { closed.countDown(); reads.offer(Read.End) }
    fun line(text: String) { reads.put(Read.Line(text)) }
}

internal class AdapterHarness : AutoCloseable {
    val serial = Executors.newSingleThreadExecutor()
    val io = Executors.newCachedThreadPool()
    val scheduler = ManualScheduler()
    val transport = FakeTransport()
    val updates = LinkedBlockingQueue<RelayUpdate>()
    val history = CopyOnWriteArrayList<RelayUpdate>()
    val listener: (RelayUpdate) -> Unit = { history.add(it); updates.put(it) }
    var stop: () -> Unit = {}
    fun drain() { serial.submit {}.get(5, TimeUnit.SECONDS) }
    fun status(status: RelayStatus) { assertEquals(RelayUpdate.Status(status), updates.next()) }
    fun stopped() {
        status(RelayStatus.Stopped(RelayStopReason.REQUESTED))
        assertTrue(serial.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(io.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(scheduler.isShutdown)
        assertEquals(history.last(), RelayUpdate.Status(RelayStatus.Stopped(RelayStopReason.REQUESTED)))
        assertTrue(updates.isEmpty())
    }
    override fun close() {
        stop()
        serial.shutdown()
        serial.awaitTermination(5, TimeUnit.SECONDS)
        io.shutdownNow()
        scheduler.shutdownNow()
    }
}
