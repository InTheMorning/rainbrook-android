package org.rainbrook.rainbrook.relay

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.LiveSource
import uniffi.musicindex_ffi.LiveValueInput
import uniffi.musicindex_ffi.LiveValuePlan
import uniffi.musicindex_ffi.LiveValueRotation
import org.rainbrook.rainbrook.relay.LiveValueOrder.Next
import uniffi.musicindex_ffi.LiveValueTag
import uniffi.musicindex_ffi.RelayEventForm
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayStopReason

/**
 * Tests the live value order (musicindex ADR 0150 R-LIVEORDER-1) with `live-item-cases.json` of the pinned
 * musicindex-lib revision. Do not change the case file here.
 */
class LiveValueOrderTest {
    private val first = LiveValueTag("https://first.example/event?event_id=first", "socket.io")
    private val second = LiveValueTag("https://second.example/event?event_id=second", "socket.io")

    private fun cases(key: String) = run {
        val path = System.getProperty("musicindex.live-itemCases")
            ?: error("The system property musicindex.live-itemCases is not set. Run the tests through Gradle.")
        val file = File(path)
        assertTrue("$path is missing. Run scripts/build-musicindex-ffi.sh first.", file.isFile)
        JSONObject(file.readText()).getJSONArray(key).also { assertTrue("The case file has no $key.", it.length() > 0) }
    }

    private fun describe(plan: LiveValuePlan): String = when (plan) {
        is LiveValuePlan.Document -> "document ${plan.url}"
        is LiveValuePlan.Event -> {
            val e = plan.event.event
            "event ${plan.event.source} ${e.origin} ${e.eventId} ${e.form} ${e.displayUrl} ${e.displayEventsUrl} " +
                "${e.metadataUrl} ${e.valueEventsUrl} ${e.socketIoPollingUrl}"
        }
    }

    private fun describe(json: JSONObject): String {
        if (json.has("url")) return "document ${json.getString("url")}"
        val item = json.getJSONObject("event")
        val e = item.getJSONObject("event")
        val source = if (item.isNull("source")) null else LiveSource.valueOf(item.getString("source").uppercase())
        return "event $source ${e.getString("origin")} ${e.getString("event_id")} " +
            "${RelayEventForm.valueOf(e.getString("form").uppercase())} ${e.getString("display_url")} " +
            "${e.getString("display_events_url")} ${e.getString("metadata_url")} ${e.getString("value_events_url")} " +
            e.getString("socket_io_polling_url")
    }

    @Test fun eachValuePlanCasePasses() {
        val all = cases("value_plans")
        val differences = mutableListOf<String>()
        for (index in 0 until all.length()) {
            val case = all.getJSONObject(index)
            val values = case.getJSONArray("values").let { array ->
                List(array.length()) { LiveValueTag(array.getJSONObject(it).getString("uri"), array.getJSONObject(it).getString("protocol")) }
            }
            val expected = case.getJSONArray("expected").let { array -> List(array.length()) { describe(array.getJSONObject(it)) } }
            val actual = LiveValueOrder(values).plans.map { describe(it) }
            if (actual != expected) differences += "${case.getString("name")}: expected $expected, got $actual"
        }
        assertEquals("The binding differs from the case file:\n${differences.joinToString("\n")}", 0, differences.size)
    }

    @Test fun eachRotationCasePasses() {
        val all = cases("rotations")
        val differences = mutableListOf<String>()
        for (index in 0 until all.length()) {
            val case = all.getJSONObject(index)
            val steps = case.getJSONArray("steps")
            LiveValueRotation(case.getInt("value_count").toUInt()).use { rotation ->
                for (step in 0 until steps.length()) {
                    val json = steps.getJSONObject(step)
                    val input = when (val name = json.getString("input")) {
                        "connected" -> LiveValueInput.CONNECTED
                        "connection_failed" -> LiveValueInput.CONNECTION_FAILED
                        "ended" -> LiveValueInput.ENDED
                        else -> error("Unknown input $name")
                    }
                    val change = rotation.step(input)
                    val current = if (json.isNull("current")) null else json.getInt("current").toUInt()
                    val wait = json.optInt("waitSeconds", 0).toUInt()
                    if (change.current != current || change.changed != json.getBoolean("changed") || change.waitSeconds != wait) {
                        differences += "${case.getString("name")}, step $step: expected $current ${json.getBoolean("changed")} " +
                            "$wait, got ${change.current} ${change.changed} ${change.waitSeconds}"
                    }
                }
            }
        }
        assertEquals("The binding differs from the case file:\n${differences.joinToString("\n")}", 0, differences.size)
    }

    @Test fun eachStopCasePasses() {
        val all = cases("stops")
        val differences = mutableListOf<String>()
        for (index in 0 until all.length()) {
            val case = all.getJSONObject(index)
            val reason = when (val name = case.getString("reason")) {
                "notFound" -> RelayStopReason.NOT_FOUND
                "notReserved" -> RelayStopReason.NOT_RESERVED
                "requested" -> RelayStopReason.REQUESTED
                else -> error("Unknown reason $name")
            }
            val expected = if (case.isNull("expected")) Next.KEEP else Next.CHANGE
            val actual = LiveValueOrder(listOf(first, second)).status(RelayStatus.Stopped(reason)).next
            if (actual != expected) differences += "${case.getString("name")}: expected $expected, got $actual"
        }
        assertEquals("The binding differs from the case file:\n${differences.joinToString("\n")}", 0, differences.size)
    }

    @Test fun liveStatusKeepsTheValue() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(keep, order.status(RelayStatus.Live))
        assertEquals(order.plans[0], order.current())
    }

    @Test fun threeWaitingStatusesChangeTheValueAtTheThird() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(keep, order.status(RelayStatus.Waiting(1u)))
        assertEquals(keep, order.status(RelayStatus.Waiting(2u)))
        assertEquals(change(4000), order.status(RelayStatus.Waiting(4u)))
        assertEquals(order.plans[1], order.current())
    }

    @Test fun anUnknownEventChangesTheValueAtOnce() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(change(0), order.status(RelayStatus.Stopped(RelayStopReason.NOT_FOUND)))
        assertEquals(order.plans[1], order.current())
    }

    // musicindex ADR 0150 R-LIVEORDER-1 item 5 and relay task 007: no wait until each value ended once, then the
    // backoff, and the rotation continues.
    @Test fun endsWaitTheBackoffAfterEachValueEndedOnce() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(change(0), order.ended())
        assertEquals(order.plans[1], order.current())
        assertEquals(change(1000), order.ended())
        assertEquals(order.plans[0], order.current())
        assertEquals(change(2000), order.ended())
        assertEquals(order.plans[1], order.current())
        assertEquals(change(4000), order.ended())
    }

    @Test fun aSingleValueConnectsAgainAfterTheBackoff() {
        val order = LiveValueOrder(listOf(first))
        assertEquals(change(1000), order.ended())
        assertEquals(change(2000), order.ended())
        assertEquals(order.plans[0], order.current())
    }

    @Test fun aLiveConnectionClearsTheEnds() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(change(0), order.ended())
        order.connected()
        assertEquals(change(0), order.ended())
    }

    @Test fun aRequestedStopKeepsTheValue() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(keep, order.status(RelayStatus.Stopped(RelayStopReason.REQUESTED)))
    }

    @Test fun noValueGivesNoCurrentPlan() {
        assertNull(LiveValueOrder(emptyList()).current())
    }

    @Test fun documentFailuresWaitWithBackoff() {
        val order = LiveValueOrder(listOf(first, second))
        assertEquals(LiveValueOrder.Step(LiveValueOrder.Next.KEEP, 1000L), order.documentFailed())
        assertEquals(LiveValueOrder.Step(LiveValueOrder.Next.KEEP, 2000L), order.documentFailed())
        assertEquals(LiveValueOrder.Step(LiveValueOrder.Next.CHANGE, 4000L), order.documentFailed())
        assertEquals(LiveValueOrder.Step(LiveValueOrder.Next.KEEP, 1000L), order.documentFailed())
    }

    private val keep = LiveValueOrder.Step(LiveValueOrder.Next.KEEP)

    private fun change(waitMs: Long) = LiveValueOrder.Step(LiveValueOrder.Next.CHANGE, waitMs)
}
