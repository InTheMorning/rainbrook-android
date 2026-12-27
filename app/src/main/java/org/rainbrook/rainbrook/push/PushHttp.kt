package org.rainbrook.rainbrook.push

import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.rainbrook.rainbrook.library.readCancellable
import uniffi.musicindex_ffi.PushMethod
import uniffi.musicindex_ffi.PushRegistrationEffect

internal data class PushReply(val status: UShort, val retryAfter: String?, val body: ByteArray)

internal fun interface PushRequests {
    suspend fun send(effect: PushRegistrationEffect.Send): PushReply?
}

internal class PushHttp(client: OkHttpClient = OkHttpClient()) : PushRequests {
    private class RetryAfter(var text: String? = null)

    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            if (response.code == 503) {
                request.tag(RetryAfter::class.java)?.text = response.header("Retry-After")
                response.newBuilder().removeHeader("Retry-After").build()
            } else {
                response
            }
        }.build()

    override suspend fun send(effect: PushRegistrationEffect.Send): PushReply? = try {
        val body = when (effect.method) {
            PushMethod.POST, PushMethod.PUT -> effect.body.orEmpty().toRequestBody(JSON)
            PushMethod.GET, PushMethod.DELETE -> effect.body?.toRequestBody(JSON)
        }
        val retryAfter = RetryAfter()
        val request = Request.Builder().url(effect.url).method(effect.method.name, body)
            .tag(RetryAfter::class.java, retryAfter).apply {
            effect.bearer?.let { header("Authorization", "Bearer $it") }
        }.build()
        client.newCall(request).readCancellable { call ->
            call.execute().use { response ->
                val body = response.peekBody(MAX_REPLY_BYTES).bytes()
                PushReply(response.code.toUShort(), retryAfter.text ?: response.header("Retry-After"), body)
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val MAX_REPLY_BYTES = 64L * 1024
    }
}
