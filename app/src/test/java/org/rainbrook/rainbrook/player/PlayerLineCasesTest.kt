package org.rainbrook.rainbrook.player

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.*

class PlayerLineCasesTest {
    @Test fun theBindingMatchesThePlayerLineCases() {
        val file = File(requireNotNull(System.getProperty("musicindex.playerLineCases")))
        val cases = JSONObject(file.readText()).getJSONArray("cases")
        assertTrue(cases.length() > 0)
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val name = case.getString("name")
            val queue = case.optJSONObject("queue")?.let {
                QueueItem(false, it.group(), "id", it.getString("feed_guid"), it.getString("track_guid"),
                    it.getString("title"), null, null, "", emptyList(), emptyList(), null)
            }
            val payload = case.optJSONObject("payload")?.let {
                requireNotNull(decodeLiveValue(it.toString().toByteArray())) { name }
            }
            val song = playerSongFeed(queue, payload)
            val expectedSong = case.optJSONObject("expected_song")?.let { PlayerSongFeed(it.getString("feed_guid"), it.group()) }
            assertEquals(name, expectedSong, song)

            val feed = case.optJSONObject("feed_body")?.let { readPlayFeed(it.toString().toByteArray()) }
            if (case.has("expected_feed")) {
                val expectedFeed = case.optJSONObject("expected_feed")?.toFeed()
                assertEquals(name, expectedFeed, feed)
            }
            val actual = playerLines(PlayerLinesInput(song, case.getString("title"), case.getString("artist_text"),
                case.getBoolean("is_live_stream"), feed))
            val expected = case.getJSONObject("expected_lines")
            val release = expected.optJSONObject("release")?.let {
                PlayerReleaseRoute(it.getString("feed_guid"), it.getString("title"), it.group())
            }
            assertEquals(name, PlayerLines(expected.optJSONObject("artist")?.toArtistRoute(),
                expected.getBoolean("artist_accent"), release, expected.getBoolean("release_accent")), actual)
        }
    }

    private fun JSONObject.toFeed(): PlayFeed {
        val artist = optJSONObject("artist")?.let {
            val names = it.getJSONArray("names")
            PlayFeedArtist(it.getJSONObject("route").toArtistRoute(), List(names.length(), names::getString))
        }
        return PlayFeed(text("title"), text("website_url"), text("npub"), text("feed_url"), text("feed_guid"), artist)
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONObject.group() = when (val group = getString("group")) {
        "music" -> MediumGroup.MUSIC
        "podcast" -> MediumGroup.PODCAST
        else -> error(group)
    }

    private fun JSONObject.toArtistRoute(): LibraryArtistRoute =
        optJSONObject("Publisher")?.let { LibraryArtistRoute.Publisher(it.getString("feed_guid"), it.getString("name")) }
            ?: getJSONObject("Name").let { LibraryArtistRoute.Name(it.getString("key"), it.getString("name")) }
}
