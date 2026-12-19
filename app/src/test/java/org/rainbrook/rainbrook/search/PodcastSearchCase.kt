package org.rainbrook.rainbrook.search

import java.io.File
import org.json.JSONObject

/**
 * The podcast answer of the musicindex-lib case "The scope Podcasts reads the podcast path and gives the shows and
 * the episodes" (musicindex ADR 0149). It is the live answer of /podcast/v1/search?q=homegrown on 2026-12-18.
 * The helper removes the image addresses, so a test sends no cover request.
 */
object PodcastSearchCase {
    const val TEXT = "homegrown"
    const val SHOW = "Homegrown Hits"

    val body: ByteArray by lazy {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.searchCases"))).readText())
            .getJSONArray("cases")
        val case = (0 until cases.length()).map { cases.getJSONObject(it) }
            .first { it.getString("name").startsWith("The scope Podcasts reads the podcast path") }
        val steps = case.getJSONArray("steps")
        val event = (0 until steps.length()).map { steps.getJSONObject(it).getJSONObject("event") }
            .first { it.getString("type") == "response" && it.getInt("request") == 4 }
        val body = event.getJSONObject("body")
        val rows = body.getJSONArray("data")
        for (index in 0 until rows.length()) rows.getJSONObject(index).apply {
            remove("feed_image_url"); remove("track_image_url")
        }
        body.toString().toByteArray()
    }

    fun isPodcast(url: String) = url.contains("/podcast/v1/search")
}
