package org.rainbrook.rainbrook.boost

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

/** Runs the boost record case file of the pinned musicindex-lib through the binding (musicindex ADR 0146 R-BOOSTSONG-5). */
class BoostRecordCasesTest {
    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)
    private fun payload(value: JSONObject) = requireNotNull(decodeLiveValue(value.toString().toByteArray()))
    private fun source(value: BoostShowSource) = when (value) {
        BoostShowSource.LIVE_ITEM -> "live_item"
        BoostShowSource.SHOW_PAYLOAD -> "show_payload"
        BoostShowSource.STATION -> "station"
        BoostShowSource.EPISODE -> "episode"
    }
    private fun context(value: JSONObject): BoostContext {
        val show = if (value.isNull("show")) null else value.getJSONObject("show").let {
            BoostShow(it.getString("title"), BoostShowSource.entries.single { s -> source(s) == it.getString("source") })
        }
        val action = if (value.getString("action") == "auto") BoostAction.AUTO else BoostAction.BOOST
        val feed = value.optJSONObject("feed")?.let { BoostFeed(it.getString("key"), it.getString("url")) }
        val position = if (value.isNull("position_seconds")) null else value.getDouble("position_seconds")
        return BoostContext(action, value.getString("uuid"), show, value.text("song_feed_title"), feed, position)
    }

    @Test fun replaysEachRecordCase() {
        val counts = mutableMapOf<String, Int>()
        caseSteps("record").forEach { step ->
            val event = step.getJSONObject("event")
            val op = event.getString("op")
            counts[op] = (counts[op] ?: 0) + 1
            when (op) {
                "record" -> {
                    val value = event.getJSONObject("payload")
                    val partValue = event.getJSONObject("part")
                    val d = partValue.getJSONObject("destination")
                    val payload = payload(value).copy(podcastName = value.text("podcastName"))
                    val destination = payload.destinations[0].copy(name = d.text("name"), customKey = d.text("customKey"),
                        customValue = d.text("customValue"))
                    val part = BoostPart(destination, partValue.getLong("msat"))
                    val s = event.getJSONObject("sender")
                    val sender = BoostSender(s.text("message"), s.text("sender_name"), s.getString("app_name"),
                        s.text("app_version"))
                    val context = context(event.getJSONObject("context"))
                    val total = event.getLong("total_sats")
                    val expected = step.getJSONObject("expected")
                    val json = boostRecordJson(part, payload, total, sender, context)
                    assertEquals(expected.getString("json"), json)
                    // ADR 0146 R-BOOSTSONG-3 item 5: no record has a remote key.
                    assertFalse(JSONObject(json).keys().asSequence().any { it.startsWith("remote_") })
                    val records = boostTlvRecords(part, payload, total, sender, context)
                    val expectedRecords = expected.getJSONArray("tlv_records")
                    assertEquals(expectedRecords.length(), records.size)
                    records.forEachIndexed { i, record ->
                        val e = expectedRecords.getJSONObject(i)
                        assertEquals(e.getString("tlv_type"), record.tlvType.toString())
                        assertEquals(e.getString("value"), record.value)
                    }
                }
                "payload_kind" -> {
                    val payload = payload(event.getJSONObject("payload"))
                    val expected = step.getJSONObject("expected")
                    assertEquals(expected.getString("kind"), relayPayloadKind(payload).name.lowercase())
                    assertEquals(expected.text("kept"), boostKeptShowTitle(event.text("kept"), payload))
                }
                "show" -> {
                    val show = boostShow(event.text("live_item_title"), event.text("show_payload_title"), event.text("station_name"))
                    if (step.isNull("expected")) assertNull(show) else {
                        val expected = step.getJSONObject("expected")
                        assertEquals(expected.getString("title"), show?.title)
                        assertEquals(expected.getString("source"), show?.source?.let(::source))
                    }
                }
                "default_app_name" -> assertEquals(step.getString("expected"), boostDefaultAppName())
                else -> fail("Unknown op $op in record-cases.json")
            }
        }
        assertTrue((counts["record"] ?: 0) >= 40)
        assertTrue((counts["payload_kind"] ?: 0) >= 10)
        assertTrue((counts["show"] ?: 0) >= 6)
    }
}
