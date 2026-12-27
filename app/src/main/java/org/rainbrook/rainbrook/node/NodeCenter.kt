package org.rainbrook.rainbrook.node

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.RelayTransport
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.*

sealed interface NodeResult {
    data object Saved : NodeResult

    sealed interface Cause : NodeResult {
        data class InvalidAddress(val error: NodeAddressException) : Cause
        data object InvalidList : Cause
        data object Connection : Cause
        data class IndexStatus(val status: Int) : Cause
    }
}

/** Keeps the node settings and the current service bases on the main dispatcher (ADR 0015 R-NODEAPP-1). */
class NodeCenter(
    private val store: NodeStore,
    transport: RelayTransport,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val unixSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private val http = listHttp(transport)
    private var stored = store.read()
    private val fieldsState = MutableStateFlow(stored.fields)
    val fields = fieldsState.asStateFlow()
    private val serviceState = MutableStateFlow(stored.services ?: fallback(stored.fields))
    val services = serviceState.asStateFlow()
    val index: String get() = services.value.index
    private val pushKnownState = MutableStateFlow(stored.knowsPush)
    /** False until the app read the service list of this node. A push base of null then does not mean "no push sender". */
    val pushKnown = pushKnownState.asStateFlow()
    private var changeNumber = 0L
    private val writes = Mutex()

    suspend fun refreshAtStart() {
        val snapshot = stored
        val needsPush = snapshot.services != null && !snapshot.pushKnown
        if (!needsPush && snapshot.readAt?.let { unixSeconds() - it < 24 * 60 * 60 } == true) return
        val number = changeNumber
        val result = read(snapshot.fields)
        if (number == changeNumber && result is Read.ServicesFound) keep(snapshot.fields, result.services)
    }

    internal suspend fun save(fields: NodeFields, reset: Boolean = false): NodeResult = writes.withLock {
        changeNumber++
        if (reset) write(StoredNode(fields))
        try {
            when (val result = read(fields)) {
                is Read.ServicesFound -> {
                    keep(fields, result.services)
                    NodeResult.Saved
                }
                is Read.Failed -> result.cause
            }
        } finally {
            if (reset && stored.services == null) serviceState.value = fallback(fields)
        }
    }

    private fun fallback(fields: NodeFields) = nodeServices(fields.address, ListResponse.NotFound, fields.overrides())

    private fun write(snapshot: StoredNode) {
        store.write(snapshot)
        stored = snapshot
        fieldsState.value = snapshot.fields
        pushKnownState.value = snapshot.knowsPush
    }

    private fun keep(fields: NodeFields, services: Services) {
        val snapshot = StoredNode(fields, services, unixSeconds())
        store.write(snapshot)
        stored = snapshot
        fieldsState.value = fields
        serviceState.value = services
        pushKnownState.value = true
    }

    private sealed interface Read {
        data class ServicesFound(val services: Services) : Read
        data class Failed(val cause: NodeResult.Cause) : Read
    }

    private suspend fun read(fields: NodeFields): Read = withContext(io) {
        try {
            checkNodeAddress(fields.address)
            val url = serviceListUrl(fields.address)
            val overrides = fields.overrides()
            listOfNotNull(overrides.index, overrides.imageCache).forEach { checkNodeAddress(it) }
            val list = try {
                val reply = http(url, null, Abort())
                when (reply.status) {
                    200 -> ListResponse.Body(reply.body)
                    404 -> ListResponse.NotFound
                    else -> ListResponse.Failed
                }
            } catch (_: IOException) {
                ListResponse.Failed
            }
            // The app accepts the lyrics base of the list, but does not keep it (musicindex ADR 0157 R-NODE-4 item 5).
            val services = nodeServices(fields.address, list, overrides).copy(lyrics = null)
            val capabilities = nodeOptionsUrl(services.index)
            val status = http(capabilities, null, Abort()).status
            if (status == 200) Read.ServicesFound(services)
            else Read.Failed(NodeResult.Cause.IndexStatus(status))
        } catch (error: NodeAddressException) {
            Read.Failed(NodeResult.Cause.InvalidAddress(error))
        } catch (error: ServicesException) {
            Read.Failed(when (error) {
                is ServicesException.Node -> NodeResult.Cause.InvalidAddress(error.error)
                is ServicesException.Override -> NodeResult.Cause.InvalidAddress(error.error)
                is ServicesException.List -> NodeResult.Cause.InvalidList
                is ServicesException.Request -> NodeResult.Cause.Connection
            })
        } catch (_: IOException) {
            Read.Failed(NodeResult.Cause.Connection)
        }
    }
}
