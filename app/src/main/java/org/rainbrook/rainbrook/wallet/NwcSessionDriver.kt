package org.rainbrook.rainbrook.wallet

import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import uniffi.musicindex_ffi.*

fun interface NwcSessionRunner {
    suspend fun run(uri: String, session: NwcSession): NwcSessionEffect
}

interface NwcSocket {
    fun send(text: String): Boolean
    fun close()
}

interface NwcSocketCallbacks {
    fun opened()
    fun received(text: String)
    fun failed()
    fun closed()
}

class NwcSessionDriver(
    private val open: (String, NwcSocketCallbacks) -> NwcSocket,
    private val nowMs: () -> ULong = { (System.nanoTime() / 1_000_000).toULong() },
    private val nowSeconds: () -> ULong = { (System.currentTimeMillis() / 1000).toULong() },
    private val waitUntil: suspend (ULong, (ULong) -> Unit) -> Unit = { at, wake ->
        val now = nowMs()
        delay(if (at > now) (at - now).toLong() else 0)
        wake(nowMs())
    },
    private val request: (String, NwcWalletInfo, NwcRequest, ULong) -> NwcRequestEvent = ::nwcRequestEvent,
    private val onInput: (NwcSessionInput) -> Unit = {},
) : NwcSessionRunner {
    constructor(client: OkHttpClient) : this(open = { relay, callbacks ->
        val socket = client.newWebSocket(Request.Builder().url(relay).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = callbacks.opened()
            override fun onMessage(webSocket: WebSocket, text: String) = callbacks.received(text)
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = callbacks.failed()
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) = callbacks.closed()
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = callbacks.closed()
        })
        object : NwcSocket {
            override fun send(text: String) = socket.send(text)
            override fun close() {
                if (!socket.close(1000, null)) socket.cancel()
            }
        }
    })

    override suspend fun run(uri: String, session: NwcSession): NwcSessionEffect = coroutineScope {
        val inputs = Channel<NwcSessionInput>(Channel.UNLIMITED)
        var socket: NwcSocket? = null
        var timer: Job? = null
        val callbacks = object : NwcSocketCallbacks {
            override fun opened() { inputs.trySend(NwcSessionInput.Opened(nowMs())) }
            override fun received(text: String) { inputs.trySend(NwcSessionInput.Received(text, nowMs())) }
            override fun failed() { inputs.trySend(NwcSessionInput.ConnectionFailed(nowMs())) }
            override fun closed() = failed()
        }
        try {
            inputs.send(NwcSessionInput.Start(nowMs()))
            while (true) {
                val input = inputs.receive()
                onInput(input)
                for (effect in session.step(input)) {
                    when (effect) {
                        is NwcSessionEffect.Open -> {
                            try { socket = open(effect.relay, callbacks) } catch (_: Exception) { callbacks.failed() }
                        }
                        is NwcSessionEffect.Send -> if (socket?.send(effect.text) != true) callbacks.failed()
                        is NwcSessionEffect.MakeRequest -> {
                            val result = try {
                                NwcRequestResult.Success(request(uri, effect.info, effect.request, nowSeconds()))
                            } catch (error: NwcException) {
                                NwcRequestResult.Failure(error)
                            }
                            inputs.send(NwcSessionInput.RequestMade(effect.number, result, nowMs()))
                        }
                        is NwcSessionEffect.WakeAt -> {
                            timer?.cancel()
                            timer = launch {
                                waitUntil(effect.atMs) { inputs.trySend(NwcSessionInput.Wake(it)) }
                            }
                        }
                        NwcSessionEffect.Close -> { socket?.close(); socket = null }
                        is NwcSessionEffect.TestFinished, is NwcSessionEffect.PaymentsFinished -> return@coroutineScope effect
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("The session has no result.")
        } finally {
            timer?.cancel()
            inputs.close()
            socket?.close()
        }
    }
}
