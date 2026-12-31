package org.rainbrook.rainbrook.search

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.*

class NodeOptionsCasesTest {
    @Test fun nodeOptionsMatchThePinnedCases() {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.nodeOptionsCases"))).readText())
        val entries = cases.getJSONArray("cases")
        for (index in 0 until entries.length()) {
            val entry = entries.getJSONObject(index)
            val steps = entry.getJSONArray("steps")
            if (entry.optString("model") == "node_options_read") {
                checkRead(cases.getString("base_url"), entry.getString("name"), steps)
                continue
            }
            for (stepIndex in 0 until steps.length()) {
                val step = steps.getJSONObject(stepIndex)
                val event = step.getJSONObject("event")
                val body = if (event.has("body_text")) event.getString("body_text") else event.getJSONObject("body").toString()
                val options = nodeOptions(event.getInt("status").toUShort(), body.toByteArray())
                val view = step.getJSONObject("view")
                val list = view.getJSONObject("list")
                assertEquals(view.getString("url"), nodeOptionsUrl(cases.getString("base_url")))
                assertEquals(list.getBoolean("send_exclusions_only"), options.list.plan.sendExclusionsOnly)
                assertEquals(list.getBoolean("search_medium"), options.list.plan.searchMedium)
                assertEquals(list.getBoolean("search_role_filter"), options.list.plan.searchRoleFilter)
                assertEquals(list.optBoolean("search_agreed_role_other_than"), options.list.searchAgreedRoleOtherThan)
                assertEquals(list.getBoolean("playlist_links"), options.list.playlistLinks)
                assertEquals(view.getBoolean("link_facts"), options.linkFacts)
                assertEquals(view.getBoolean("track_batch"), options.trackBatch)
                assertEquals(view.optBoolean("sort"), options.sort)
                assertEquals(view.getBoolean("artist_newest"), options.artistNewest)
                assertEquals(view.getBoolean("recent_tracks"), options.recentTracks)
                assertEquals(view.optBoolean("browse_agreed_role_other_than"), options.browseAgreedRoleOtherThan)
            }
        }
    }

    private fun checkRead(base: String, name: String, steps: JSONArray) {
        NodeOptionsRead(base).use { read ->
            repeat(steps.length()) { index ->
                val step = steps.getJSONObject(index)
                val input = step.getJSONObject("event")
                fun request() = input.getLong("request").toULong()
                fun now() = input.getLong("now_ms").toULong()
                val event = when (input.getString("type")) {
                    "open" -> NodeOptionsEvent.Open
                    "refresh" -> NodeOptionsEvent.Refresh
                    "response" -> NodeOptionsEvent.Response(request(), input.getInt("status").toUShort(),
                        input.optString("retry_after").takeIf { !input.isNull("retry_after") },
                        (if (input.has("body")) input.get("body").toString() else input.getString("body_text")).toByteArray(), now())
                    "network_failed" -> NodeOptionsEvent.NetworkFailed(request())
                    "clock" -> NodeOptionsEvent.Clock(now())
                    "app_paused" -> NodeOptionsEvent.AppPaused
                    "app_resumed" -> NodeOptionsEvent.AppResumed(now())
                    "closed" -> NodeOptionsEvent.Closed
                    else -> error("Unknown node options event: $input")
                }
                val effects = JSONArray(read.update(event).map { effect ->
                    when (effect) {
                        is ListEffect.Send -> JSONObject().put("type", "send").put("request", effect.request.toLong())
                            .put("url", effect.url).putOpt("body", effect.body)
                        is ListEffect.WakeAt -> JSONObject().put("type", "wake_at").put("at_ms", effect.atMs.toLong())
                    }
                })
                val label = "musicindex ADR 0125 R-API-4. $name, step ${index + 1}."
                val expected = step.getJSONArray("effects")
                assertEquals(label, jsonValue(expected), jsonValue(effects))
                val actual = read.view("en")
                val view = JSONObject().put("is_reading", actual.isReading)
                    .put("options", actual.options?.let(::json) ?: JSONObject.NULL)
                    .put("state", when (val state = actual.state) {
                        NodeOptionsState.Idle -> "idle"
                        NodeOptionsState.Loading -> "loading"
                        NodeOptionsState.Known -> "known"
                        is NodeOptionsState.Failed -> JSONObject().put("type", "failed").put("text", state.text)
                            .put("failure", state.failure.name.lowercase())
                    })
                val expectedView = step.getJSONObject("view")
                assertEquals(label, jsonValue(expectedView), jsonValue(view))
            }
        }
    }

    private fun json(options: NodeOptions): JSONObject {
        val list = options.list
        val plan = list.plan
        return JSONObject()
            .put("list", JSONObject()
                .put("send_exclusions_only", plan.sendExclusionsOnly)
                .put("search_medium", plan.searchMedium)
                .put("search_role_filter", plan.searchRoleFilter)
                .put("search_agreed_role_other_than", list.searchAgreedRoleOtherThan)
                .put("playlist_links", list.playlistLinks)
                .put("podcasts", list.podcasts))
            .put("track_batch", options.trackBatch)
            .put("link_facts", options.linkFacts)
            .put("artist_newest", options.artistNewest)
            .put("sort", options.sort)
            .put("recent_tracks", options.recentTracks)
            .put("host_list", options.hostList)
            .put("browse_agreed_role_other_than", options.browseAgreedRoleOtherThan)
            .put("filter_fields", JSONObject()
                .put("search", JSONObject(options.filterFields.search))
                .put("lists", JSONObject(options.filterFields.lists)))
    }
}
