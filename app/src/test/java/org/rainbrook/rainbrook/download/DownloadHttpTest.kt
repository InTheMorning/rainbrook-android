package org.rainbrook.rainbrook.download

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uniffi.musicindex_ffi.*

class DownloadHttpTest {
    @get:Rule val temporary = TemporaryFolder()
    @Test fun stores200OnlyWithPermissionAndReturns429Headers() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio") { exchange ->
            val bytes = "audio bytes".toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/limit") { exchange ->
            exchange.responseHeaders.add("Retry-After", "75")
            exchange.sendResponseHeaders(429, -1); exchange.close()
        }
        server.start()
        try {
            val files = DownloadFiles(temporary.root)
            val http = DownloadHttp()
            val job = DownloadJob(false, "feed", "track", "http://127.0.0.1:${server.address.port}/audio", emptyList(), 0u, group = null)
            var permissionChecked = false
            val progress = mutableListOf<Double?>()
            assertEquals(DownloadOutcome.Stored, http.transfer(http.call(job), files, {
                permissionChecked = true
                files.store(it, job)
                true
            }, progress::add))
            assertTrue(permissionChecked)
            assertEquals("audio bytes", files.file("track")!!.readText())
            assertEquals(1.0, progress.last()!!, 0.0001)
            files.delete(listOf("track"))
            assertTrue(http.transfer(http.call(job), files, { false }, {}) is DownloadOutcome.Failed)
            assertNull(files.file("track"))
            val limited = job.copy(audioUrl = "http://127.0.0.1:${server.address.port}/limit")
            assertEquals(DownloadOutcome.Failed(429u, "75"), http.transfer(http.call(limited), files,
                { error("A 429 response must not be stored.") }, {}))
            assertTrue(temporary.root.listFiles()!!.isEmpty())
        } finally { server.stop(0) }
    }
    @Test fun workerDoesNotRepeat503WithAnImmediateRetryHeader() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = java.util.concurrent.atomic.AtomicInteger()
        server.createContext("/") { exchange ->
            requests.incrementAndGet()
            exchange.responseHeaders.add("Retry-After", "0")
            exchange.sendResponseHeaders(503, -1); exchange.close()
        }
        server.start()
        try {
            val http = DownloadHttp()
            val job = DownloadJob(false, "f", "t", "http://127.0.0.1:${server.address.port}/", emptyList(), 0u, group = null)
            assertEquals(DownloadOutcome.Failed(503u, "0"), http.transfer(http.call(job), DownloadFiles(temporary.root),
                { error("A failed response must not be stored.") }, {}))
            assertEquals(1, requests.get())
            assertTrue(temporary.root.listFiles()!!.isEmpty())
        } finally { server.stop(0) }
    }

}
