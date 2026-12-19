@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind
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
        else -> error("Unknown input kind $kind")
    }

    private fun action(json: JSONObject): SourceAction = when (val kind = json.getString("kind")) {
        "try" -> SourceAction.Try(
            json.getInt("candidate").toUInt(), json.getInt("source").toUInt(), json.getString("url"),
            if (json.isNull("mime_type")) null else json.getString("mime_type"), json.getInt("no_audio_seconds").toUInt())
        "load_error" -> SourceAction.LoadError(if (json.isNull("last")) null else failure(json.getJSONObject("last")))
        "keep" -> SourceAction.Keep
        else -> error("Unknown action kind $kind")
    }

    private fun candidate(json: JSONObject): MediaCandidate {
        val sources = json.getJSONArray("sources")
        return MediaCandidate(
            MediaCandidateKind.valueOf(json.getString("kind").uppercase()),
            if (json.isNull("mime_type")) null else json.getString("mime_type"),
            List(sources.length()) { sources.getString(it) })
    }

    @Test fun eachTrialCasePasses() {
        val path = System.getProperty("musicindex.media-sourceCases")
            ?: error("The system property musicindex.media-sourceCases is not set. Run the tests through Gradle.")
        val file = File(path)
        assertTrue("$path is missing. Run scripts/build-musicindex-ffi.sh first.", file.isFile)
        val trials = JSONObject(file.readText()).getJSONArray("trials")
        assertTrue("The case file has no trial.", trials.length() > 0)
        val differences = mutableListOf<String>()
        for (index in 0 until trials.length()) {
            val trial = trials.getJSONObject(index)
            val candidatesJson = trial.getJSONArray("candidates")
            val candidates = List(candidatesJson.length()) { candidate(candidatesJson.getJSONObject(it)) }
            val steps = trial.getJSONArray("steps")
            // A case can start with an input other than the start, so the test steps the crate trial directly.
            SourceTrial(candidates).use { crate ->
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

    @Test fun aFailedResponseGivesTheSecondStationSource() {
        SourceOrder("station", stationCandidates(listOf(a, b))).use { order ->
            assertEquals(SourceAction.Try(0u, 0u, a, null, 15u), order.first)
            val next = order.failed(sourceFailure(httpError(404))!!)
            assertTrue(next is SourceAction.Try)
            assertEquals(b, (next as SourceAction.Try).url)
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

    @Test fun mediaSourcesGiveOneCandidateWithAllSources() {
        val extras = Bundle().apply { putStringArrayList(MEDIA_SOURCES, arrayListOf(a, b)) }
        val item = MediaItem.Builder().setMediaId("station").setUri(a)
            .setMediaMetadata(MediaMetadata.Builder().setExtras(extras).build()).build()
        val candidates = itemCandidates(item)
        assertEquals(1, candidates.size)
        assertEquals(listOf(a, b), candidates.single().sources)
        assertEquals(a, firstSource(candidates))
    }

    @Test fun anItemWithOnlyAnAddressGivesOneEnclosureCandidate() {
        val candidates = itemCandidates(MediaItem.fromUri(a))
        assertEquals(listOf(MediaCandidate(MediaCandidateKind.ENCLOSURE, null, listOf(a))), candidates)
    }
}
