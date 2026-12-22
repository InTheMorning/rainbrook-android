package org.rainbrook.rainbrook.boost

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class RelayValueUpdateTest {
    @Test fun replaysEveryLiveAndMetadataCaseIntoPairing() {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.live-valueCases"))).readText())
        var checked = 0
        listOf("live", "metadata").forEach { section ->
            val rows = cases.getJSONArray(section)
            repeat(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                val body = row.getString("body")
                val event = RelayServerSentEvent("remoteValue", null, body)
                val updates = if (section == "metadata") listOf(RelayUpdate.Snapshot(body.toByteArray()))
                    else listOf(RelayUpdate.Event(event), RelayUpdate.Replay(event))
                updates.forEach { update ->
                    val payload = decodeBoostValue(update)
                    val expected = row.optJSONObject("expected")
                    if (expected == null || !expected.has("title")) {
                        assertNull(row.getString("name"), payload)
                    } else {
                        requireNotNull(payload)
                        assertEquals(expected.getString("title"), payload.title)
                        assertEquals(expected.getString("block_guid"), payload.blockGuid)
                        assertEquals(expected.getString("event_guid"), payload.eventGuid)
                        assertEquals(expected.getBoolean("is_dead_block"), payload.isDeadBlock)
                        assertEquals(expected.getBoolean("is_payable"), payload.isPayable)
                        assertEquals(if (expected.isNull("group")) null else expected.getString("group"), payload.group)
                        // musicindex ADR 0146 R-BOOSTSONG-3: an empty GUID is absent.
                        if (expected.has("feed_guid")) assertEquals(if (expected.isNull("feed_guid")) null else expected.getString("feed_guid"), payload.feedGuid)
                        if (expected.has("item_guid")) assertEquals(if (expected.isNull("item_guid")) null else expected.getString("item_guid"), payload.itemGuid)
                        assertEquals(expected.getJSONArray("destinations").length(), payload.destinations.size)
                        BoostPairing().use { pairing ->
                            pairing.receive(payload, null, null)
                            val track = RelayTrackDisplay("", payload.title, null,
                                RelayValueIdentity(payload.eventGuid, payload.blockGuid), null, null, null, emptyList(), null)
                            assertEquals(if (payload.isPayable) payload else null, pairing.payload(track))
                            assertEquals(payload.isDeadBlock, pairing.deadBlockIsHeard())
                        }
                    }
                    checked++
                }
            }
        }
        assertEquals(88, checked)
        assertNull(decodeBoostValue(RelayUpdate.Status(RelayStatus.Live)))
        assertNull(decodeBoostValue(RelayUpdate.Event(RelayServerSentEvent("remoteValue", null, "not json"))))
    }
}
