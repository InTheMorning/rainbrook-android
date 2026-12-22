package org.rainbrook.rainbrook.relay

import uniffi.musicindex_ffi.LiveValueInput
import uniffi.musicindex_ffi.LiveValuePlan
import uniffi.musicindex_ffi.LiveValueRotation
import uniffi.musicindex_ffi.LiveValueTag
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.backoffSeconds
import uniffi.musicindex_ffi.liveValueInputForStop
import uniffi.musicindex_ffi.planLiveValues

/**
 * The live values of one live item in the order of the crate (musicindex ADR 0150 R-LIVEORDER-1).
 * The crate gives the plan and the rotation. This class gives each connection result to the rotation.
 */
class LiveValueOrder(values: List<LiveValueTag>) {
    val plans: List<LiveValuePlan> = planLiveValues(values)
    private val rotation = LiveValueRotation(plans.size.toUInt())
    private var documentFailures = 0

    /** The result of one connection, for the service. */
    enum class Next { KEEP, CHANGE }

    /** The next step, and the wait in milliseconds before a CHANGE. */
    data class Step(val next: Next, val waitMs: Long = 0)

    fun current(): LiveValuePlan? = rotation.current()?.let { plans[it.toInt()] }

    /** R-LIVEORDER-1 item 4: the status Live is a live connection, and each Waiting is one failure. */
    fun status(status: RelayStatus): Step = when (status) {
        RelayStatus.Live -> { connected(); Step(Next.KEEP) }
        is RelayStatus.Waiting -> {
            val next = failed()
            Step(next, if (next == Next.CHANGE) status.seconds.toLong() * 1000L else 0)
        }
        is RelayStatus.Stopped -> if (liveValueInputForStop(status.value) == LiveValueInput.ENDED) ended() else Step(Next.KEEP)
        RelayStatus.Connecting -> Step(Next.KEEP)
    }

    fun connected() {
        rotation.step(LiveValueInput.CONNECTED)
        documentFailures = 0
    }

    /** One failed connection. CHANGE tells the service to connect to the new current value. */
    fun failed(): Next = if (rotation.step(LiveValueInput.CONNECTION_FAILED).changed) Next.CHANGE else Next.KEEP

    /** A failed document read: one failure, and the wait before the next read (R-LIVEORDER-1 item 4). */
    fun documentFailed(): Step {
        val next = failed()
        val wait = backoffSeconds(documentFailures.toUInt()).toLong() * 1000L
        documentFailures = if (next == Next.CHANGE) 0 else documentFailures + 1
        return Step(next, wait)
    }

    /**
     * R-LIVEORDER-1 item 5: no event or a relay stop. The crate moves to the next value and gives the wait. The
     * service always connects again after the wait, also with one value, where the index does not change.
     */
    fun ended(): Step {
        val change = rotation.step(LiveValueInput.ENDED)
        documentFailures = 0
        return Step(Next.CHANGE, change.waitSeconds.toLong() * 1000L)
    }
}
