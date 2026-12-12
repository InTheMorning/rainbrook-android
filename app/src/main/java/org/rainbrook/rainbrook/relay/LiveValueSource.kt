package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.util.concurrent.Executor
import uniffi.musicindex_ffi.LiveItemEvent
import uniffi.musicindex_ffi.LiveItemPlan
import uniffi.musicindex_ffi.LiveSource
import uniffi.musicindex_ffi.LiveValueTag
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.decideLiveSource
import uniffi.musicindex_ffi.planLiveItem
import uniffi.musicindex_ffi.resolveLiveItemDocument

/** The caller runs these blocking reads on [executor]. The crate selects the event and the source. */
class LiveValueSource(
    val executor: Executor,
    private val transport: RelayTransport = HttpUrlConnectionTransport(),
) {
    fun resolve(values: List<LiveValueTag>): LiveItemEvent? = when (val plan = planLiveItem(values)) {
        LiveItemPlan.None -> null
        is LiveItemPlan.Event -> plan.value
        is LiveItemPlan.Document -> try {
            val response = transport.get(plan.url, "application/json", 10.0)
            if (response.status !in 0..65535) plan.fallback else resolveLiveItemDocument(
                response.status.toUShort(), response.body, response.url ?: plan.url, plan.fallback)
        } catch (_: IOException) {
            plan.fallback
        }
    }

    fun decide(event: RelayEvent): LiveSource = try {
        val response = transport.get(event.displayUrl, null, 10.0)
        decideLiveSource(response.status.takeIf { it in 0..65535 }?.toUShort(), response.body)
    } catch (_: IOException) {
        decideLiveSource(null, null)
    }
}
