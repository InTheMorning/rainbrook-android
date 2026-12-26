@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind
import uniffi.musicindex_ffi.MediaKind
import uniffi.musicindex_ffi.selectedCandidates
import uniffi.musicindex_ffi.SourceAction
import uniffi.musicindex_ffi.SourceFailure
import uniffi.musicindex_ffi.SourceInput
import uniffi.musicindex_ffi.SourceTrial

/**
 * Tests the source order of the app (musicindex ADR 0150 R-SOURCEORDER-1 and R-SOURCEORDER-2).
 * The case file `media-source-cases.json` comes from the pinned musicindex-lib revision. Do not change it here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourceOrderTest {
    private val a = "https://stream.example/a"
    private val b = "https://stream.example/b"

    private fun failure(json: JSONObject): SourceFailure = when (val kind = json.getString("kind")) {
        "http" -> SourceFailure.Http(json.getInt("status").toUShort())
        "transport" -> SourceFailure.Transport
        "refused" -> SourceFailure.Refused
        "undecodable" -> SourceFailure.Undecodable
        "no_audio" -> SourceFailure.NoAudio
        else -> error("Unknown failure kind $kind")
    }

    private fun input(json: JSONObject): SourceInput = when (val kind = json.getString("kind")) {
        "start" -> SourceInput.Start
        "failed" -> SourceInput.Failed(failure(json.getJSONObject("failure")))
        "audio_started" -> SourceInput.AudioStarted
        "recovery_ended" -> SourceInput.RecoveryEnded
        "try_same_source" -> SourceInput.TrySameSource
        else -> error("Unknown input kind $kind")
    }

    private fun action(json: JSONObject): SourceAction = when (val kind = json.getString("kind")) {
        "try" -> SourceAction.Try(
            candidate = json.getInt("candidate").toUInt(), source = json.getInt("source").toUInt(),
            url = json.getString("url"), mimeType = json.opt("mime_type") as? String,
            noAudioSeconds = json.getInt("no_audio_seconds").toUInt(),
            mediaKind = MediaKind.valueOf(json.getString("media_kind").uppercase()))
        "load_error" -> SourceAction.LoadError(if (json.isNull("last")) null else failure(json.getJSONObject("last")))
        "keep" -> SourceAction.Keep
        else -> error("Unknown action kind $kind")
    }

    private fun candidate(json: JSONObject): MediaCandidate {
        val sources = json.getJSONArray("sources")
        return MediaCandidate(
            kind = MediaCandidateKind.valueOf(json.getString("kind").uppercase()),
            mimeType = json.opt("mime_type") as? String,
            sources = List(sources.length()) { sources.getString(it) },
            title = json.opt("title") as? String,
            bitrate = (json.opt("bitrate") as? Number)?.toLong(),
            height = (json.opt("height") as? Number)?.toLong(),
            lang = json.opt("lang") as? String,
            codecs = json.opt("codecs") as? String,
            rel = json.opt("rel") as? String,
        )
    }

    private fun cases(key: String) = run {
        val path = System.getProperty("musicindex.media-sourceCases")
            ?: error("The system property musicindex.media-sourceCases is not set. Run the tests through Gradle.")
        val file = File(path)
        assertTrue("$path is missing. Run scripts/build-musicindex-ffi.sh first.", file.isFile)
        JSONObject(file.readText()).getJSONArray(key).also { assertTrue("The case file has no $key.", it.length() > 0) }
    }

    @Test fun eachFilterCasePasses() {
        val filters = cases("filters")
        val differences = mutableListOf<String>()
        for (index in 0 until filters.length()) {
            val case = filters.getJSONObject(index)
            fun list(key: String) = case.getJSONArray(key).let { array -> List(array.length()) { candidate(array.getJSONObject(it)) } }
            val types = case.getJSONArray("playable_types").let { array -> List(array.length()) { array.getString(it) } }
            val actual = uniffi.musicindex_ffi.filterCandidates(list("candidates"), types)
            if (actual != list("expected")) differences += "${case.getString("name")}: expected ${list("expected")}, got $actual"
        }
        assertEquals("The binding differs from the case file:\n${differences.joinToString("\n")}", 0, differences.size)
    }

    @Test fun eachTrialCasePasses() {
        val trials = cases("trials")
        val differences = mutableListOf<String>()
        for (index in 0 until trials.length()) {
            val trial = trials.getJSONObject(index)
            val candidatesJson = trial.getJSONArray("candidates")
            val candidates = List(candidatesJson.length()) { candidate(candidatesJson.getJSONObject(it)) }
            val steps = trial.getJSONArray("steps")
            // A case can start with an input other than the start, so the test steps the crate trial directly.
            val selected = trial.optJSONObject("selected")?.let(::candidate)
            SourceTrial(if (selected == null) candidates else selectedCandidates(candidates, selected)).use { crate ->
                for (step in 0 until steps.length()) {
                    val json = steps.getJSONObject(step)
                    val expected = action(json.getJSONObject("expected"))
                    val actual = crate.step(input(json.getJSONObject("input")))
                    if (actual != expected) {
                        differences += "${trial.getString("name")}, step $step: expected $expected, got $actual"
                    }
                }
            }
        }
        assertEquals("The binding differs from the case file:\n${differences.joinToString("\n")}", 0, differences.size)
    }

    private fun httpError(code: Int): PlaybackException {
        val response = HttpDataSource.InvalidResponseCodeException(
            code, null, null, emptyMap(), DataSpec(Uri.parse(a)), ByteArray(0))
        return PlaybackException("Bad response", response, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
    }

    @Test fun theAudioWaitRunsOnlyForAPlayThatIsNotSuppressedAndHasNoAudio() {
        assertTrue(audioWaitNeeded(playWhenReady = true, isPlaying = false, playedPhase = false, suppressed = false))
        assertFalse(audioWaitNeeded(playWhenReady = true, isPlaying = false, playedPhase = false, suppressed = true))
        assertFalse(audioWaitNeeded(playWhenReady = true, isPlaying = true, playedPhase = false, suppressed = false))
        assertFalse(audioWaitNeeded(playWhenReady = false, isPlaying = false, playedPhase = false, suppressed = false))
        assertFalse(audioWaitNeeded(playWhenReady = true, isPlaying = false, playedPhase = true, suppressed = false))
    }

    @Test fun aFailedResponseGivesTheSecondStationSource() {
        SourceOrder("station", listOf(enclosure(a), enclosure(b))).use { order ->
            assertEquals(SourceAction.Try(0u, 0u, a, null, 15u, MediaKind.AUDIO), order.first)
            val next = order.failed(sourceFailure(httpError(404))!!)
            assertTrue(next is SourceAction.Try)
            assertEquals(b, (next as SourceAction.Try).url)
        }
    }

    @Test fun aFailedCuedSourcePreparesTheAlternateAtTheSamePosition() {
        val calls = mutableListOf<String>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentPosition" -> 120L
                "setMediaItem" -> {
                    assertEquals(b, (args!![0] as MediaItem).localConfiguration?.uri.toString())
                    assertEquals(120L, args[1])
                    calls.add("setMediaItem")
                    Unit
                }
                "prepare" -> { calls.add("prepare"); Unit }
                else -> error(method.name)
            }
        } as Player
        SourceOrder("queue:1", listOf(enclosure(a), enclosure(b))).use { order ->
            val fallback = order.failed(sourceFailure(httpError(404))!!) as SourceAction.Try
            val item = MediaItem.Builder().setMediaId(order.mediaId).setUri(fallback.url).build()
            prepareTrialSource(player, item)
        }
        assertEquals(listOf("setMediaItem", "prepare"), calls)
    }

    @Test fun aNewSourceOfAStoppedStationWaitsForPlay() {
        for (state in listOf(Player.STATE_IDLE, Player.STATE_READY)) {
            val calls = mutableListOf<String>()
            val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
                when (method.name) {
                    "getPlaybackState" -> state
                    "getPlayWhenReady" -> false
                    else -> { calls.add(method.name); Unit }
                }
            } as Player
            val metadata = MediaMetadata.Builder().setExtras(Bundle().apply { putBoolean(STATION_ITEM, true) }).build()
            prepareTrialSource(player,
                MediaItem.Builder().setMediaId("station").setUri(b).setMediaMetadata(metadata).build())
            assertEquals(if (state == Player.STATE_IDLE) listOf("setMediaItem") else listOf("setMediaItem", "prepare"), calls)
        }
    }

    @Test fun playerErrorsGiveSourceFailures() {
        assertEquals(SourceFailure.Http(404u), sourceFailure(httpError(404)))
        assertEquals(SourceFailure.Transport,
            sourceFailure(PlaybackException("Network", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)))
        assertEquals(SourceFailure.Undecodable,
            sourceFailure(PlaybackException("Format", null, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)))
        assertEquals(SourceFailure.Undecodable,
            sourceFailure(PlaybackException("Container", null, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)))
        assertNull(sourceFailure(PlaybackException("Output", null, PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED)))
    }

    private fun enclosure(url: String, mimeType: String? = null) =
        MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = mimeType, sources = listOf(url), title = null,
            bitrate = null, height = null, lang = null, codecs = null, rel = null)

    @Test fun storedCandidatesKeepTheirSequenceAndTheCrateRemovesAnUnplayableType() {
        val stored = listOf(enclosure(a, "audio/x-unknown"), enclosure(b), enclosure("https://stream.example/c", "audio/mpeg"))
        val extras = Bundle().apply { putCandidates(stored) }
        val item = MediaItem.Builder().setMediaId("queue:1").setUri(a)
            .setMediaMetadata(MediaMetadata.Builder().setExtras(extras).build()).build()
        val candidates = itemCandidates(item)
        assertEquals(listOf(stored[1], stored[2]), candidates)
        assertEquals(b, firstSource(candidates))
    }

    @Test fun anItemWithOnlyAnAddressGivesOneEnclosureCandidate() {
        val candidates = itemCandidates(MediaItem.fromUri(a))
        assertEquals(listOf(MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = null, sources = listOf(a),
            title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null)), candidates)
    }
}
