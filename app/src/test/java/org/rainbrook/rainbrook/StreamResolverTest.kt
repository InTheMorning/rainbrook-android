package org.rainbrook.rainbrook

import java.io.ByteArrayInputStream
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.rainbrook.rainbrook.player.StreamQuality
import uniffi.musicindex_ffi.HlsVariant
import uniffi.musicindex_ffi.SelectionItem
import uniffi.musicindex_ffi.hlsSelectVariant
import uniffi.musicindex_ffi.newQuality

/**
 * Runs the `variants` cases of `stream/cases/hls-cases.json` through [StreamResolver] (Rainbrook ADR 0020).
 * scripts/build-musicindex-ffi.sh copies the case file of the pinned musicindex-lib revision. Do not change the case
 * file here (musicindex ADR 0117 R-CORE-5 item 1).
 */
class StreamResolverTest {
    private val medium = requireNotNull(StreamQuality.MEDIUM.maximumBandwidth)
    private fun resolve(url: String, text: String?, item: SelectionItem = SelectionItem.TYPED_STATION,
        storedBandwidth: Long? = null, quality: StreamQuality = StreamQuality.MEDIUM): PlaybackStream {
        return newQuality(item, storedBandwidth, quality.maximumBandwidth).use { StreamResolver.resolve(url, text, it, quality) }
    }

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
                    HlsVariant(it.getLong("bandwidth"), it.getString("url"),
                        (it.opt("average_bandwidth") as? Number)?.toLong(),
                        (it.opt("height") as? Number)?.toLong(),
                        it.opt("codecs") as? String, it.getBoolean("separate_audio"))
                }
            }
            val stream = resolve(base, case.getString("text"))
            val selected = hlsSelectVariant(medium, expected)
            val name = case.getString("name")
            val url = selected?.takeUnless { it.separateAudio }?.url ?: base
            val maximum = if (selected == null) medium.toInt() else
                selected.takeIf { it.separateAudio }?.bandwidth?.toInt()
            assertEquals(name, PlaybackStream(url, isHls = true, maximumBitrate = maximum, variants = expected), stream)
        }
    }

    @Test fun theLiveMasterPlaylistGivesTheMediumVariant() {
        val case = cases().single { it.getString("name") == "The live master playlist gives three variants in file order" }
        val stream = resolve(case.getString("base_url"), case.getString("text"))
        assertEquals("https://bastone.heycitizen.xyz/hls/aac_mid.m3u8", stream.url)
        assertNull(stream.maximumBitrate)
    }

    @Test fun eachQualitySelectsItsVariantAndUsesItsMaximumWithoutVariants() {
        val base = "https://media.example/master.m3u8"
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=64000
            low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=120000
            medium.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=150000
            high.m3u8
        """.trimIndent()
        val expected = mapOf(StreamQuality.HIGH to null, StreamQuality.MEDIUM to 120_000, StreamQuality.LOW to 64_000)
        for ((quality, maximum) in expected) {
            val selected = resolve(base, master, quality = quality)
            assertEquals("https://media.example/${quality.key}.m3u8", selected.url)
            assertNull(selected.maximumBitrate)
            assertEquals(maximum, resolve(base, null, quality = quality).maximumBitrate)
            val separateAudio = master.replace("#EXTM3U",
                "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"audio\",URI=\"audio.m3u8\"")
                .replace(Regex("(BANDWIDTH=[0-9]+)"), "$1,AUDIO=\"audio\"")
            val separate = resolve(base, separateAudio, quality = quality)
            assertEquals(base, separate.url)
            assertEquals(maximum ?: 150_000, separate.maximumBitrate)
        }
    }

    @Test fun separateAudioUsesTheMasterForTheUsualQualityAndTheStoredBandwidth() {
        for (case in cases().filter { it.getString("name").startsWith("The audio group comes") }) {
            val base = case.getString("base_url")
            val text = case.getString("text")
            val usual = resolve(base, text)
            assertEquals("https://media.example/low.m3u8", usual.url)
            assertNull(usual.maximumBitrate)
            val stored = resolve(base, text, storedBandwidth = 140_800)
            assertEquals(base, stored.url)
            assertEquals(140_800, stored.maximumBitrate)
            assertEquals(140_800L, stored.selectedVariant?.bandwidth)
            assertEquals(usual, resolve(base, text, SelectionItem.FEED_STATION, 140_800))
            assertEquals(usual, resolve(base, text, SelectionItem.LIVE_ITEM, 140_800))

            val allSeparate = text.replace("CODECS=\"mp4a.40.5\"", "CODECS=\"mp4a.40.5\",AUDIO=\"audio\"")
            val usualWithSeparateAudio = resolve(base, allSeparate)
            assertEquals(base, usualWithSeparateAudio.url)
            assertEquals(64_000, usualWithSeparateAudio.maximumBitrate)
            assertNull(usualWithSeparateAudio.selectedVariant)
        }
    }

    @Test fun aFailedReadPlaysTheUrlWithTheMaximum() {
        val hls = "https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8"
        assertEquals(PlaybackStream(hls, isHls = true, maximumBitrate = 120_000),
            resolve(hls, null))
        val icecast = "https://bastone.heycitizen.xyz/stream"
        assertEquals(PlaybackStream(icecast, isHls = false, maximumBitrate = 120_000),
            StreamResolver.resolve(icecast, null, null, StreamQuality.MEDIUM))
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
