package org.rainbrook.rainbrook.library

import java.net.InetSocketAddress
import com.sun.net.httpserver.HttpServer
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PrivateFeedHttpTest {
    private fun request() = (privateFeedAdd("https://example.org/private.xml", 1800000000000u) as PrivateFeedStep.Request).request

    @Test fun sendsGivenHeadersAndReturnsValidatorsAnd304() {
        val request = request().copy(headers = listOf(PrivateFeedHeader("If-None-Match", "old"),
            PrivateFeedHeader("If-Modified-Since", "old-date"), PrivateFeedHeader("X-Example", "value")))
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            assertEquals("GET", chain.request().method)
            request.headers.forEach { assertEquals(it.value, chain.request().header(it.name)) }
            assertEquals(3, chain.request().headers.size)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(304).message("Not Modified")
                .header("ETag", "new").header("Last-Modified", "new-date").body(byteArrayOf().toResponseBody()).build()
        }.build()
        val result = PrivateFeedHttp(client).get(request) as PrivateFeedResponse.Http
        assertEquals(304.toUShort(), result.status)
        assertEquals("new", result.etag)
        assertEquals("new-date", result.lastModified)
        assertArrayEquals(byteArrayOf(), result.body)
    }

    @Test fun rejectsHttpRedirectHopBeforeItSendsTheRequest() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var received = false
        server.createContext("/") { received = true; it.sendResponseHeaders(200, -1); it.close() }
        server.start()
        try {
            // The fake interceptor supplies an HTTP redirect hop to the network interceptors.
            val client = OkHttpClient.Builder().addNetworkInterceptor { chain -> chain.proceed(chain.request()) }
                .addInterceptor { chain ->
                    val redirected = chain.request().newBuilder().url("http://127.0.0.1:${server.address.port}/feed").build()
                    chain.proceed(redirected)
                }.build()
            assertEquals(PrivateFeedResponse.NetworkFailed, PrivateFeedHttp(client).get(request()))
            assertFalse(received)
        } finally { server.stop(0) }
    }

    @Test fun ioFailureGivesNetworkFailed() {
        val client = OkHttpClient.Builder().addInterceptor { throw java.io.IOException("Connection failed.") }.build()
        assertEquals(PrivateFeedResponse.NetworkFailed, PrivateFeedHttp(client).get(request()))
    }
}
