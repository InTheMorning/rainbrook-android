package org.rainbrook.rainbrook.relay

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class HttpUrlConnectionTransportTest {
    private fun server(test: (HttpServer, String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val executor = Executors.newCachedThreadPool()
        server.executor = executor
        server.start()
        try {
            test(server, "http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
            executor.shutdownNow()
        }
    }

    private fun HttpExchange.reply(status: Int, body: String) {
        val bytes = body.toByteArray()
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }

    @Test fun listHttpSendsJsonPostAndGet() = server { server, base ->
        val requests = java.util.concurrent.LinkedBlockingQueue<Pair<HttpExchange, ByteArray>>()
        server.createContext("/") { exchange ->
            requests.put(exchange to exchange.requestBody.readBytes())
            exchange.reply(200, "{}")
        }
        val http = org.rainbrook.rainbrook.search.listHttp(HttpUrlConnectionTransport())
        val body = "{\"title\":\"Pluie é\"}"
        assertEquals(200, http(base, body, Abort()).status)
        val (post, bytes) = requests.take()
        assertEquals("POST", post.requestMethod)
        assertEquals("application/json", post.requestHeaders.getFirst("Content-Type"))
        assertArrayEquals(body.toByteArray(Charsets.UTF_8), bytes)
        assertEquals(200, http(base, null, Abort()).status)
        val (get, empty) = requests.take()
        assertEquals("GET", get.requestMethod)
        assertEquals("application/json", get.requestHeaders.getFirst("Accept"))
        assertTrue(empty.isEmpty())
    }

    // musicindex ADR 0125 R-API-4 item 3: the limit is for the full request, so an answer with slow parts also ends.
    @Test fun listHttpEndsAnAnswerThatDoesNotComplete() = server { server, base ->
        assertEquals(15_000L, org.rainbrook.rainbrook.search.INDEX_TIMEOUT_MS)
        val stopped = CountDownLatch(1)
        server.createContext("/") { exchange ->
            exchange.sendResponseHeaders(200, 0)
            try {
                while (true) {
                    exchange.responseBody.write('a'.code)
                    exchange.responseBody.flush()
                    Thread.sleep(50)
                }
            } catch (_: java.io.IOException) {
                stopped.countDown()
            }
        }
        val http = org.rainbrook.rainbrook.search.listHttp(HttpUrlConnectionTransport(), 500)
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit { http(base, null, Abort()) }
            val error = assertThrows(java.util.concurrent.ExecutionException::class.java) { result.get(5, TimeUnit.SECONDS) }
            assertTrue(error.cause is java.net.SocketTimeoutException)
            assertTrue("The request stops the connection", stopped.await(5, TimeUnit.SECONDS))
        } finally {
            worker.shutdownNow()
        }
    }

    @Test fun sendsHeadersAndReturnsResponses() = server { server, base ->
        val requests = java.util.concurrent.LinkedBlockingQueue<HttpExchange>()
        server.createContext("/") { exchange ->
            requests.put(exchange)
            when (exchange.requestURI.path) {
                "/post" -> exchange.reply(201, String(exchange.requestBody.readBytes()))
                "/error" -> exchange.reply(409, "conflict")
                "/lines" -> exchange.reply(200, "a\r\n\nlast")
                else -> exchange.reply(200, "snapshot")
            }
        }
        val transport = HttpUrlConnectionTransport()
        val get = transport.get(base, "application/json", 15.0)
        assertEquals(200, get.status)
        assertEquals("snapshot", String(get.body))
        assertEquals("application/json", requests.take().requestHeaders.getFirst("Accept"))
        val post = transport.post("$base/post", "body".toByteArray(), 15.0)
        assertEquals(201, post.status)
        assertEquals("body", String(post.body))
        val posted = requests.take()
        assertEquals("POST", posted.requestMethod)
        assertEquals("text/plain;charset=UTF-8", posted.requestHeaders.getFirst("Content-Type"))
        transport.openLines("$base/lines", "42", 60.0).use { lines ->
            assertEquals(200, lines.status)
            assertEquals(listOf("a", "", "last"), List(3) { lines.readLine() })
            assertNull(lines.readLine())
        }
        val headers = requests.take().requestHeaders
        assertEquals("text/event-stream", headers.getFirst("Accept"))
        assertEquals("no-cache", headers.getFirst("Cache-Control"))
        assertEquals("42", headers.getFirst("Last-Event-ID"))
        val error = transport.get("$base/error", null, 15.0)
        assertEquals(409, error.status)
        assertEquals("conflict", String(error.body))
        requests.take()
        transport.openLines("$base/error", null, 60.0).use {
            assertEquals(409, it.status)
            assertNull(it.readLine())
        }
        assertNull(requests.take().requestHeaders.getFirst("Last-Event-ID"))
    }

    @Test fun searchReturnsRetryAfterAndNetworkFailure() = server { server, base ->
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Retry-After", "7")
            exchange.reply(429, "slow down")
        }
        val result = HttpUrlConnectionTransport().get(base, "application/json", 15.0)
        assertEquals(429, result.status)
        assertEquals("7", result.retryAfter)
        assertEquals("slow down", String(result.body))
        val port = java.net.ServerSocket(0).use { it.localPort }
        assertThrows(java.io.IOException::class.java) {
            HttpUrlConnectionTransport().get("http://127.0.0.1:$port", "application/json", 15.0)
        }
    }

    @Test fun returnsResponseUrlAfterRedirectAndPost() = server { server, base ->
        server.createContext("/redirect") { exchange ->
            exchange.responseHeaders.add("Location", "$base/document")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/document") { exchange -> exchange.reply(200, "{}") }
        val transport = HttpUrlConnectionTransport()
        assertEquals("$base/document", transport.get("$base/redirect", "application/json", 10.0).url)
        assertEquals("$base/document", transport.post("$base/document", byteArrayOf(), 10.0).url)
    }

    @Test fun closeStopsABlockedRead() = server { server, base ->
        val release = CountDownLatch(1)
        server.createContext("/") { exchange ->
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.write('a'.code)
            exchange.responseBody.flush()
            release.await(10, TimeUnit.SECONDS)
            exchange.close()
        }
        val workers = Executors.newCachedThreadPool()
        val stream = HttpUrlConnectionTransport().openLines(base, null, 60.0)
        try {
            val reading = CountDownLatch(1)
            val result = workers.submit<String?> {
                reading.countDown()
                try { stream.readLine() } catch (_: java.io.IOException) { null }
            }
            assertTrue(reading.await(5, TimeUnit.SECONDS))
            workers.submit { stream.close() }.get(3, TimeUnit.SECONDS)
            result.get(3, TimeUnit.SECONDS)
        } finally {
            release.countDown()
            workers.shutdownNow()
        }
    }
}
