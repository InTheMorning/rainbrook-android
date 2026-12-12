package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil

class HttpUrlConnectionTransport : RelayTransport {
    private fun connection(url: String, timeoutSeconds: Double): HttpURLConnection {
        val timeout = ceil(timeoutSeconds * 1000).coerceIn(1.0, Int.MAX_VALUE.toDouble()).toInt()
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout
            readTimeout = timeout
        }
    }

    override fun get(url: String, accept: String?, timeoutSeconds: Double, abort: Abort): HttpResult =
        request(abort, connection(url, timeoutSeconds).apply {
            requestMethod = "GET"
            if (accept != null) setRequestProperty("Accept", accept)
        })

    override fun post(url: String, body: ByteArray, timeoutSeconds: Double, abort: Abort, contentType: String): HttpResult =
        request(abort, connection(url, timeoutSeconds).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", contentType)
            doOutput = true
        }, body)

    private fun request(abort: Abort, connection: HttpURLConnection, body: ByteArray? = null): HttpResult {
        abort.register(connection::disconnect)
        try {
            if (body != null) connection.outputStream.use { it.write(body) }
            val status = connection.responseCode.coerceAtLeast(0)
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            return HttpResult(status, stream?.use { it.readBytes() } ?: byteArrayOf(), connection.getHeaderField("Retry-After"),
                connection.url.toString())
        } finally {
            connection.disconnect()
        }
    }

    override fun openLines(url: String, lastEventId: String?, timeoutSeconds: Double, abort: Abort): LineStream {
        val connection = connection(url, timeoutSeconds).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("Cache-Control", "no-cache")
            if (lastEventId != null) setRequestProperty("Last-Event-ID", lastEventId)
        }
        abort.register(connection::disconnect)
        try {
            val status = connection.responseCode.coerceAtLeast(0)
            if (status != 200) {
                connection.disconnect()
                return object : LineStream {
                    override val status = status
                    override fun readLine(): String? = null
                    override fun close() = Unit
                }
            }
            return ConnectionLines(connection, status, LineReader(connection.inputStream))
        } catch (error: Exception) {
            connection.disconnect()
            throw error
        }
    }

    private class ConnectionLines(
        private val connection: HttpURLConnection,
        override val status: Int,
        private val reader: LineReader,
    ) : LineStream {
        private val closed = AtomicBoolean()
        private val pending = AtomicReference<FutureTask<String?>?>()
        private val reads = Executors.newSingleThreadExecutor { task ->
            Thread(task, "relay-line-read").apply { isDaemon = true }
        }

        override fun readLine(): String? {
            if (closed.get()) return null
            val task = FutureTask<String?> { reader.readLine() }
            check(pending.compareAndSet(null, task)) { "A line read is already active." }
            try {
                synchronized(closed) {
                    if (closed.get()) return null
                    reads.execute(task)
                }
                return task.get()
            } catch (_: CancellationException) {
                return null
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("The line read was canceled.", error)
            } catch (error: ExecutionException) {
                throw (error.cause as? IOException ?: IOException(error.cause))
            } finally {
                pending.compareAndSet(task, null)
            }
        }

        override fun close() {
            synchronized(closed) {
                if (!closed.compareAndSet(false, true)) return
                pending.get()?.cancel(true)
                reads.shutdownNow()
            }
            // The JVM can hold the read lock during disconnect. Release the caller before that lock is available.
            Thread({ connection.disconnect() }, "relay-line-disconnect").apply { isDaemon = true }.start()
        }
    }
}
