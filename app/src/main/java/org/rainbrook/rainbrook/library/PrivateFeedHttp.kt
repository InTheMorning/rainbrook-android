package org.rainbrook.rainbrook.library

import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import uniffi.musicindex_ffi.PrivateFeedRequest
import uniffi.musicindex_ffi.PrivateFeedResponse

class PrivateFeedHttp(client: OkHttpClient = OkHttpClient()) {
    private val client = mediaHttpClient(client, httpsOnly = true)

    private fun call(request: PrivateFeedRequest): Call {
        val builder = Request.Builder().url(request.url).get()
        request.headers.forEach { builder.addHeader(it.name, it.value) }
        return client.newCall(builder.build())
    }

    private fun read(call: Call): PrivateFeedResponse = try {
        call.execute().use { response ->
            PrivateFeedResponse.Http(response.code.toUShort(), response.header("ETag"),
                response.header("Last-Modified"), response.body?.bytes() ?: byteArrayOf())
        }
    } catch (_: IOException) {
        PrivateFeedResponse.NetworkFailed
    }

    fun get(request: PrivateFeedRequest): PrivateFeedResponse = read(call(request))

    suspend fun fetch(request: PrivateFeedRequest): PrivateFeedResponse = call(request).readCancellable(::read)
}

internal suspend fun <T> Call.readCancellable(read: (Call) -> T): T = withContext(Dispatchers.IO) {
    coroutineScope {
        val cancellation = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { this@readCancellable.cancel() }
        }
        try { read(this@readCancellable) } finally { cancellation.cancel() }
    }
}

fun mediaHttpClient(client: OkHttpClient = OkHttpClient(), httpsOnly: Boolean = false): OkHttpClient =
    client.newBuilder().followRedirects(true).followSslRedirects(true)
        .addNetworkInterceptor { chain ->
            if (httpsOnly && !chain.request().url.isHttps) throw IOException("The private feed request requires HTTPS.")
            chain.proceed(chain.request())
        }.build()
