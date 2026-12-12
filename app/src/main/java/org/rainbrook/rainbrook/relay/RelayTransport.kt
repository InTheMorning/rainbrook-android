package org.rainbrook.rainbrook.relay

import java.io.Closeable
import java.io.IOException

data class HttpResult(val status: Int, val body: ByteArray, val retryAfter: String? = null, val url: String? = null)

interface LineStream : Closeable {
    val status: Int

    @Throws(IOException::class)
    fun readLine(): String?
}

/**
 * Stops a network call that blocks. The transport registers the stop action before it blocks. [abort] runs that
 * action at once, also when the transport registers it after the abort.
 */
class Abort {
    private var action: (() -> Unit)? = null
    private var aborted = false

    fun register(value: () -> Unit) {
        val runNow = synchronized(this) {
            if (!aborted) action = value
            aborted
        }
        if (runNow) value()
    }

    fun abort() {
        val value = synchronized(this) {
            aborted = true
            action.also { action = null }
        }
        value?.invoke()
    }
}

/** Each call blocks. An IOException means that no response was available. [abort] stops a call that blocks. */
interface RelayTransport {
    @Throws(IOException::class)
    fun get(url: String, accept: String?, timeoutSeconds: Double, abort: Abort = Abort()): HttpResult

    @Throws(IOException::class)
    fun post(url: String, body: ByteArray, timeoutSeconds: Double, abort: Abort = Abort(),
        contentType: String = "text/plain;charset=UTF-8"): HttpResult

    @Throws(IOException::class)
    fun openLines(url: String, lastEventId: String?, timeoutSeconds: Double, abort: Abort = Abort()): LineStream
}
