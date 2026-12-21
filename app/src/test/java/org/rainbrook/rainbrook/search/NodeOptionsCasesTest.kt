package org.rainbrook.rainbrook.search

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.nodeOptions
import uniffi.musicindex_ffi.nodeOptionsUrl

class NodeOptionsCasesTest {
    @Test fun nodeOptionsMatchThePinnedCases() {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.nodeOptionsCases"))).readText())
        val entries = cases.getJSONArray("cases")
        for (index in 0 until entries.length()) {
            val steps = entries.getJSONObject(index).getJSONArray("steps")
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
                assertEquals(view.getBoolean("artist_newest"), options.artistNewest)
                assertEquals(view.getBoolean("recent_tracks"), options.recentTracks)
                assertEquals(view.optBoolean("browse_agreed_role_other_than"), options.browseAgreedRoleOtherThan)
            }
        }
    }
}
