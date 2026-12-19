package org.rainbrook.rainbrook.library

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

// The feed body is from musicindex-lib/api/cases/private-feed-cases.json, the library case.
internal const val PRIVATE_FEED_XML = """<rss xmlns:podcast="https://podcastindex.org/namespace/1.0"><channel><title>Example show</title><podcast:medium>podcast</podcast:medium><item><guid>one</guid><title>Episode one</title><enclosure url="https://example.org/one.mp3" type="audio/mpeg" /></item></channel></rss>"""

class PrivateLibraryFileTest {
    private fun jsonValue(value: Any?): Any? = when (value) {
        is JSONObject -> value.keys().asSequence().associateWith { jsonValue(value.get(it)) }
        is JSONArray -> (0 until value.length()).map { jsonValue(value.get(it)) }
        is Number -> value.toDouble()
        else -> value
    }

    /** A stored track with no candidates reads as one candidate from its audioURL, and the save writes it. */
    private fun withStoredCandidates(track: JSONObject): JSONObject = track.apply {
        if (!has("candidates")) put("candidates", JSONArray().put(JSONObject().put("kind", "enclosure")
            .put("mimeType", JSONObject.NULL).put("sources", JSONArray().put(getString("audioURL")))))
    }

    @Test fun saveKeepsPrivateSourceAndReleaseAndTrackValueBlocks() {
        val bytes = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes()
        LibraryModel().use { model ->
            model.update(LibraryEvent.Load(bytes, null))
            val feed = parsePrivateFeed(PRIVATE_FEED_XML, "https://example.org/second.xml")
            val source = (privateFeedAdd(feed.url, 1800000000000u) as PrivateFeedStep.Request).request.source
            val effects = model.update(LibraryEvent.AddPrivateFeed(feed, source, "second-release", listOf("second-track")))
            val saved = JSONObject(effects.filterIsInstance<LibraryEffect.SaveLibrary>().single().json.toString(Charsets.UTF_8))
            val original = JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("releases").getJSONObject(0)
            val releases = saved.getJSONArray("releases")
            val kept = (0 until releases.length()).map { releases.getJSONObject(it) }
                .single { it.getString("feedGuid") == original.getString("feedGuid") }
            assertTrue(kept.getJSONObject("source").has("privateFeed"))
            assertTrue(kept.getJSONArray("valueBlocks").length() > 0)
            original.getJSONArray("tracks").let { tracks -> (0 until tracks.length()).forEach { withStoredCandidates(tracks.getJSONObject(it)) } }
            assertEquals(jsonValue(original), jsonValue(kept))
        }
    }
}
