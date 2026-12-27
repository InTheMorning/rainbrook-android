package org.rainbrook.rainbrook.push

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.PushMethod
import uniffi.musicindex_ffi.PushRegistrationEffect

class PushHttpTest {
    private data class Request(val method: String, val path: String, val type: String?, val authorization: String?, val body: String)

    @Test fun returnsA503WithRetryAfterZeroAfterOneRequest() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = AtomicInteger()
        server.createContext("/") {
            requests.incrementAndGet()
            it.requestBody.close()
            it.responseHeaders.add("Retry-After", "0")
            it.sendResponseHeaders(503, -1)
            it.close()
        }
        server.start()
        try {
            val reply = requireNotNull(PushHttp().send(PushRegistrationEffect.Send(
                1u, PushMethod.POST, "http://127.0.0.1:${server.address.port}", "{}", null,
            )))
            assertEquals(503.toUShort(), reply.status)
            assertEquals("0", reply.retryAfter)
            assertEquals(1, requests.get())
        } finally {
            server.stop(0)
        }
    }

    @Test fun sendsTheRequestWithoutFollowingRedirectsAndLimitsTheReply() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = LinkedBlockingQueue<Request>()
        server.createContext("/") {
            val path = it.requestURI.path
            requests.add(Request(it.requestMethod, path, it.requestHeaders.getFirst("Content-Type"),
                it.requestHeaders.getFirst("Authorization"), it.requestBody.readBytes().decodeToString()))
            if (path == "/redirect") {
                it.responseHeaders.add("Location", "/target")
                it.responseHeaders.add("Retry-After", "5")
                it.sendResponseHeaders(307, -1)
                it.close()
            } else {
                val body = ByteArray(75_000)
                it.sendResponseHeaders(200, body.size.toLong())
                it.responseBody.use { output -> output.write(body) }
            }
        }
        server.start()
        try {
            val http = PushHttp()
            val base = "http://127.0.0.1:${server.address.port}"
            val redirected = http.send(PushRegistrationEffect.Send(1u, PushMethod.POST, "$base/redirect",
                """{"title":"Émission"}""", "example"))!!
            assertEquals(307.toUShort(), redirected.status)
            assertEquals("5", redirected.retryAfter)
            assertEquals(Request("POST", "/redirect", "application/json; charset=utf-8", "Bearer example",
                """{"title":"Émission"}"""), requests.poll())
            assertTrue(requests.isEmpty())
            for (method in listOf(PushMethod.POST, PushMethod.PUT)) {
                val reply = http.send(PushRegistrationEffect.Send(2u, method, "$base/target", null, null))!!
                assertEquals(64 * 1024, reply.body.size)
                assertEquals(Request(method.name, "/target", "application/json; charset=utf-8", null, ""), requests.poll())
            }
        } finally {
            server.stop(0)
        }
    }
}
