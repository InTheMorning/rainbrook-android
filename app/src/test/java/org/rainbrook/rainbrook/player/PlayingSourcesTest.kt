package org.rainbrook.rainbrook.player

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.StreamResolver
import org.rainbrook.rainbrook.relay.HttpResult
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayingSourcesTest {
    private val audio = MediaCandidate(
        kind = MediaCandidateKind.ENCLOSURE, mimeType = "audio/mpeg",
        sources = listOf("https://media.example/main.mp3"), title = null, bitrate = 320_000,
        height = null, lang = "en", codecs = null, rel = null,
    )
    private val video = audio.copy(
        kind = MediaCandidateKind.ALTERNATE, mimeType = "video/mp4",
        sources = listOf("https://media.example/video.mp4"), title = "Concert", height = 720, codecs = "avc1",
    )
    private val version = audio.copy(
        kind = MediaCandidateKind.ALTERNATE, title = "Instrumental", rel = "instrumental",
        sources = listOf("https://media.example/instrumental.mp3", "https://mirror.example/instrumental.mp3"),
    )
    private val otherVersion = version.copy(title = "Commentary", rel = "commentary",
        sources = listOf("https://media.example/commentary.mp3"))
    private val item = QueueItem(
        isExplicit = false, group = MediumGroup.PODCAST, id = "episode", feedGuid = "feed", trackGuid = "item",
        title = "Episode", artist = null, imageUrl = null, audioUrl = audio.sources.first(),
        candidates = listOf(audio, video), versions = listOf(version, otherVersion), durationSeconds = null,
    )
    private val mediaId = "queue:" + item.id
    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=64000
        low.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=140800
        high.m3u8
    """.trimIndent()
    private val station = audio.copy(mimeType = null,
        sources = listOf("https://media.example/master.m3u8", "https://mirror.example/master.m3u8"))

    private fun startStation(sources: PlayingSources, storedBandwidth: Long? = null): PlayingSource {
        val kind = SelectionItem.TYPED_STATION
        val quality = requireNotNull(newQuality(kind, storedBandwidth, StreamQuality.MEDIUM.maximumBandwidth))
        val stream = StreamResolver.resolve(station.sources.first(), master, quality, StreamQuality.MEDIUM)
        val prepared = PlayingSources.PreparedStation("station", stream, QualityMenu(quality, stream.variants),
            StreamPlaySettings(StreamQuality.MEDIUM, QueueSettingsStore.DEFAULT_HLS_BUFFER_SECONDS))
        sources.start("station", kind, listOf(station), emptyList(), prepared = prepared)
        return requireNotNull(sources.state.value)
    }

    @Test fun extrasKeepTheFactsAndReadOldCandidates() {
        val mediaItem = queueMediaItem(item)
        assertEquals(item.candidates, storedCandidates(mediaItem))
        assertEquals(item.versions, storedVersions(mediaItem))
        val old = Bundle().apply {
            putString(MEDIA_CANDIDATES, """[{"kind":"ENCLOSURE","mimeType":"audio/mpeg","sources":["${item.audioUrl}"]}]""")
        }
        val oldItem = MediaItem.Builder().setMediaMetadata(MediaMetadata.Builder().setExtras(old).build()).build()
        assertEquals(listOf(audio.copy(bitrate = null, lang = null)), storedCandidates(oldItem))
        assertTrue(storedVersions(oldItem).isEmpty())
    }

    @Test fun readUpdatesOnlyThePlayThatRequestedIt() {
        val sources = PlayingSources()
        sources.start(mediaId, item, downloaded = false)
        val initial = requireNotNull(sources.state.value)
        assertEquals(SelectionItem.TRACK, initial.item)
        assertTrue(initial.selection("en").qualityEntries.isEmpty())
        assertEquals(item.candidates, initial.candidates)
        assertEquals(item.audioUrl, initial.currentUrl)
        sources.trackPlay("first")
        sources.trackMedia("first", TrackMedia(candidates = listOf(video), versions = emptyList()))
        assertEquals(listOf(video), sources.state.value?.candidates)
        assertEquals(item.audioUrl, sources.state.value?.currentUrl)
        sources.trackMedia("first", TrackMedia(candidates = emptyList(), versions = listOf(version)))
        assertEquals(emptyList<MediaCandidate>(), sources.state.value?.versions)
        sources.start(mediaId, item, downloaded = false)
        sources.trackPlay("second")
        sources.trackMedia("first", TrackMedia(candidates = listOf(video), versions = emptyList()))
        assertEquals(item.candidates, sources.state.value?.candidates)
    }

    @Test fun qualitySelectionPublishesTheCheckMarkForTheSamePlay() {
        val sources = PlayingSources()
        val initial = startStation(sources)
        val entries = initial.selection("en").qualityEntries
        assertTrue(entries.first().isCurrent)
        val high = entries.single { it.variant?.bandwidth == 140_800L }
        assertFalse(sources.selectQuality(Any(), high, "en"))
        assertFalse(sources.selectQuality(initial.play, entries.first(), "en"))
        assertTrue(sources.selectQuality(initial.play, high, "en"))
        val selected = requireNotNull(sources.state.value)
        assertNotEquals(initial, selected)
        assertSame(initial.play, selected.play)
        assertSame(initial.quality?.state, selected.quality?.state)
        assertEquals(high.copy(isCurrent = true), selected.selection("en").qualityEntries.single { it.isCurrent })
    }

    @Test fun aFailedQualityRetriesTheSameSourceBeforeAndAfterAudio() {
        for (hasAudio in listOf(false, true)) {
            val sources = PlayingSources()
            val initial = startStation(sources, storedBandwidth = 140_800)
            val quality = requireNotNull(initial.quality).state
            SourceOrder(initial.mediaId, listOf(station)).use { order ->
                val first = order.first as SourceAction.Try
                assertEquals("https://media.example/high.m3u8", StreamResolver.resolve(first.url, master, quality, StreamQuality.MEDIUM).url)
                if (hasAudio) order.audioStarted()
                assertTrue(sources.qualityFailed())
                val retry = order.trySameSource() as SourceAction.Try
                assertEquals(first, retry)
                assertFalse(order.hasAudio)
                assertEquals("https://media.example/low.m3u8", StreamResolver.resolve(retry.url, master, quality, StreamQuality.MEDIUM).url)
                assertFalse(sources.qualityFailed())
                val next = order.failed(SourceFailure.Transport) as SourceAction.Try
                sources.trying(next)
                assertEquals(station.sources.last(), next.url)
                assertTrue(sources.state.value!!.selection("en").qualityEntries.isEmpty())
                assertTrue(sources.state.value!!.qualityFailed)
            }
            val replay = startStation(sources, storedBandwidth = 140_800)
            assertEquals(140_800L, replay.selection("en").qualityEntries.single { it.isCurrent }.variant?.bandwidth)
        }
    }

    @Test fun selectionKeepsTheTrialForThisPlay() {
        val sources = PlayingSources()
        sources.start(mediaId, item, downloaded = false)
        val initial = requireNotNull(sources.state.value)
        val entries = initial.selection("en").entries
        assertNull(sources.select(initial.play, entries.first(), "en"))
        val entry = entries.first { it.group == SourceGroup.VERSION }
        val candidates = requireNotNull(sources.select(initial.play, entry, "en"))
        assertEquals(listOf(version, audio, video), candidates)
        SourceOrder(mediaId, candidates).use { order ->
            sources.trying(order.first as SourceAction.Try)
            assertEquals(version.sources.first(), sources.state.value?.currentUrl)
            assertEquals(entry.candidate, sources.selected?.candidate)
            assertTrue(sources.playsVersion)
            sources.trying(order.failed(SourceFailure.NoAudio) as SourceAction.Try)
            assertEquals(version.sources.last(), sources.state.value?.currentUrl)
            assertTrue(sources.playsVersion)
            sources.trying(order.failed(SourceFailure.NoAudio) as SourceAction.Try)
            assertEquals(item.audioUrl, sources.state.value?.currentUrl)
            assertFalse(sources.playsVersion)
            assertSame(initial.play, sources.state.value?.play)
        }
        sources.start(mediaId, item, downloaded = false)
        assertNull(sources.selected)
        assertNull(sources.select(initial.play, entry, "en"))
        assertEquals(item.audioUrl, sources.state.value?.currentUrl)
    }

    @Test fun aDownloadAndATypedStationHaveDifferentSelectionLists() {
        val sources = PlayingSources()
        sources.start(mediaId, item, downloaded = true)
        val download = requireNotNull(sources.state.value)
        assertEquals(item.candidates, download.candidates)
        assertNull(download.currentUrl)
        val selection = download.selection("en")
        assertTrue(selection.showsControl)
        assertTrue(selection.entries.none { it.isCurrent })
        val selected = selection.entries[1]
        assertEquals(listOf(video, audio), sources.select(download.play, selected, "en"))

        sources.start("station", SelectionItem.TYPED_STATION, item.candidates, item.versions)
        val station = requireNotNull(sources.state.value)
        assertEquals(item.audioUrl, station.currentUrl)
        assertEquals(listOf("Stream", "Alternate stream"), station.selection("en").entries.map { it.label })
    }

    // musicindex ADR 0165 R-SELECT-6 items 1 to 4.
    @Test fun aTypedStationShowsItsTwoStreamsAndTheOneThatPlays() {
        val stream = audio.copy(mimeType = null, sources = listOf("https://stream.example/first"))
        val alternate = stream.copy(kind = MediaCandidateKind.ALTERNATE, sources = listOf("https://stream.example/second"))
        val sources = PlayingSources()
        // The crate gives the selected stream first. The entries keep the sequence of the editor fields.
        sources.start("station", SelectionItem.TYPED_STATION, listOf(alternate, stream), emptyList())
        val current = requireNotNull(sources.state.value)
        val selection = current.selection("en")
        assertEquals(listOf("Stream", "Alternate stream"), selection.entries.map { it.label })
        assertEquals("Alternate stream", selection.currentLabel)
        assertEquals(listOf(stream, alternate), sources.select(current.play, selection.entries[0], "en"))
        SourceOrder("station", listOf(alternate, stream)).use { order ->
            sources.trying(order.first as SourceAction.Try)
            sources.trying(order.failed(SourceFailure.NoAudio) as SourceAction.Try)
        }
        assertEquals("Stream", sources.state.value?.selection("en")?.currentLabel)
    }

    @Test fun oneTrackRequestGivesTheValueAndTheMedia() = runTest {
        val url = boostTrackValueUrl("https://node.example", item.feedGuid, item.trackGuid, item.group)!!
        val requests = mutableListOf<String>()
        val json = """{"data":{
            "title":"Episode","feed_guid":"feed","track_guid":"item","value_time_splits":[],
            "enclosure_url":"${item.audioUrl}","enclosure_type":"audio/mpeg"
        }}"""
        val result = requireNotNull(readPlayingTrack(url, "play") {
            requests += it
            HttpResult(200, json.toByteArray())
        })
        assertEquals(listOf(url), requests)
        assertTrue(url.contains("source_enclosures"))
        assertEquals("play", result.value?.play?.playId)
        assertEquals(false, result.value?.hasSongs)
        assertEquals(item.audioUrl, firstSource(requireNotNull(result.media).candidates))
    }
}
