package org.rainbrook.rainbrook

import java.io.ByteArrayInputStream
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.HlsVariant
import uniffi.musicindex_ffi.hlsSelectVariant

/**
 * Runs the `variants` cases of `stream/cases/hls-cases.json` through [StreamResolver] (Rainbrook ADR 0020).
 * scripts/build-musicindex-ffi.sh copies the case file of the pinned musicindex-lib revision. Do not change the case
 * file here (musicindex ADR 0117 R-CORE-5 item 1).
 */
class StreamResolverTest {
    private val medium = StreamResolver.MEDIUM_MAXIMUM_BANDWIDTH

    private fun cases(): List<JSONObject> {
        val path = System.getProperty("musicindex.hlsCases")
            ?: error("The system property musicindex.hlsCases is not set. Run the tests through Gradle.")
        val file = File(path)
        assertTrue("$path is missing. Run scripts/build-musicindex-ffi.sh first.", file.isFile)
        val cases = JSONObject(file.readText()).getJSONArray("variants")
        assertTrue("The case file has no variants case.", cases.length() > 0)
        return (0 until cases.length()).map(cases::getJSONObject)
    }

    @Test fun eachMasterPlaylistCaseGivesTheVariantOfTheSharedSelection() {
        for (case in cases()) {
            val base = case.getString("base_url")
            val expected = case.getJSONArray("expected").let { list ->
                (0 until list.length()).map(list::getJSONObject).map {
                    HlsVariant(it.getLong("bandwidth"), it.getString("url"))
                }
            }
            val stream = StreamResolver.resolve(base, case.getString("text"), medium)
            val selected = hlsSelectVariant(medium, expected)
            val name = case.getString("name")
            if (selected == null) {
                assertEquals(name, PlaybackStream(base, isHls = true, maximumBitrate = medium.toInt()), stream)
            } else {
                assertEquals(name, PlaybackStream(selected.url, isHls = true, maximumBitrate = null), stream)
            }
        }
    }

    @Test fun theLiveMasterPlaylistGivesTheMediumVariant() {
        val case = cases().single { it.getString("name") == "The live master playlist gives three variants in file order" }
        val stream = StreamResolver.resolve(case.getString("base_url"), case.getString("text"), medium)
        assertEquals("https://bastone.heycitizen.xyz/hls/aac_mid.m3u8", stream.url)
        assertNull(stream.maximumBitrate)
    }

    @Test fun aFailedReadPlaysTheUrlWithTheMaximum() {
        val hls = "https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8"
        assertEquals(PlaybackStream(hls, isHls = true, maximumBitrate = 120_000),
            StreamResolver.resolve(hls, null, medium))
        val icecast = "https://bastone.heycitizen.xyz/stream"
        assertEquals(PlaybackStream(icecast, isHls = false, maximumBitrate = 120_000),
            StreamResolver.resolve(icecast, null, medium))
    }

    @Test fun theReaderGivesOnlyAPlaylist() {
        fun text(bytes: ByteArray) = MasterPlaylistReader.text(ByteArrayInputStream(bytes))
        val playlist = "#EXTM3U\r\n#EXT-X-STREAM-INF:BANDWIDTH=140800\r\nhls_stream.m3u8\r\n"
        assertEquals(playlist, text(playlist.toByteArray()))
        // An Icecast stream starts with MP3 audio.
        assertNull(text(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64)))
        assertNull(text(ByteArray(0)))
        assertNull(text(("#EXTM3U\n" + "#".repeat(MasterPlaylistReader.MAXIMUM_BYTES)).toByteArray()))
    }
}
