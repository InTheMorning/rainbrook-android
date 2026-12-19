package org.rainbrook.rainbrook.relay

import uniffi.musicindex_ffi.LiveValueInput
import uniffi.musicindex_ffi.LiveValuePlan
import uniffi.musicindex_ffi.LiveValueRotation
import uniffi.musicindex_ffi.LiveValueTag
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayStopReason
import uniffi.musicindex_ffi.planLiveValues

/**
 * The live values of one live item in the order of the crate (musicindex ADR 0150 R-LIVEORDER-1).
 * The crate gives the plan and the rotation. This class gives each connection result to the rotation.
 */
class LiveValueOrder(values: List<LiveValueTag>) {
    val plans: List<LiveValuePlan> = planLiveValues(values)
    private val rotation = LiveValueRotation(plans.size.toUInt())
    private var documentFailures = 0
    private var ends = 0

    /** The result of one connection, for the service. */
    enum class Next { KEEP, CHANGE }

    /** The next step, and the wait in milliseconds before a CHANGE. */
    data class Step(val next: Next, val waitMs: Long = 0)

    fun current(): LiveValuePlan? = rotation.current()?.let { plans[it.toInt()] }

    /** R-LIVEORDER-1 item 4: the status Live is a live connection, and each Waiting is one failure. */
    fun status(status: RelayStatus): Step = when (status) {
        RelayStatus.Live -> { connected(); Step(Next.KEEP) }
        is RelayStatus.Waiting -> Step(failed())
        is RelayStatus.Stopped -> when (status.value) {
            RelayStopReason.NOT_FOUND, RelayStopReason.NOT_RESERVED -> ended()
            RelayStopReason.REQUESTED -> Step(Next.KEEP)
        }
        RelayStatus.Connecting -> Step(Next.KEEP)
    }

    fun connected() {
        rotation.step(LiveValueInput.CONNECTED)
        documentFailures = 0
        ends = 0
    }

    /** One failed connection. CHANGE tells the service to connect to the new current value. */
    fun failed(): Next = if (rotation.step(LiveValueInput.CONNECTION_FAILED).changed) Next.CHANGE else Next.KEEP

    /** A failed document read: one failure, and the wait before the next read (R-LIVEORDER-1 item 4). */
    fun documentFailed(): Step {
        val next = failed()
        val wait = backoff(documentFailures)
        documentFailures = if (next == Next.CHANGE) 0 else documentFailures + 1
        return Step(next, wait)
    }

    /**
     * R-LIVEORDER-1 item 5: no event or a relay stop changes to the next value at once. After each value ended once
     * with no live connection, each change waits the backoff, and the rotation continues. With one value, the
     * service connects to that value again after the wait. The binding has no input for an end yet, so the class
     * gives failures until the index changes. Delete this loop when the binding has `LiveValueInput.ENDED`.
     */
    fun ended(): Step {
        ends += 1
        val wait = if (ends < plans.size) 0L else backoff(ends - plans.size)
        if (plans.size > 1) {
            for (attempt in 0 until LIVE_VALUE_FAILURES) {
                if (rotation.step(LiveValueInput.CONNECTION_FAILED).changed) break
            }
        }
        documentFailures = 0
        return Step(Next.CHANGE, wait)
    }

    private fun backoff(count: Int): Long = BACKOFF_SECONDS[count.coerceAtMost(BACKOFF_SECONDS.lastIndex)] * 1000L

    companion object {
        // Temporary copies of the crate constants BACKOFF_SECONDS (relay-client/src/event_stream.rs) and
        // LIVE_VALUE_FAILURES (relay-client/src/live_item.rs). Delete them when the binding exports the values
        // (musicindex ADR 0150 R-LIVEORDER-1 item 5).
        val BACKOFF_SECONDS = longArrayOf(1, 2, 4, 8, 16, 30)
        const val LIVE_VALUE_FAILURES = 3
    }
}
