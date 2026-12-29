@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.awaitPlayback
import org.rainbrook.rainbrook.player.withCandidates
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioCacheCorrectionsTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun aSecondReaderOfTheMediaSourceRejectsANewEntryVersion() {
        val old = audioBytes(128 * KIB)
        AudioServer(old).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            val item = MediaItem.Builder().setMediaId("queue:track").setUri(server.url).build()
            val media = AudioSourceFactory(RuntimeEnvironment.getApplication(), cache).createMediaSource(item)
            val factory = ReflectionHelpers.getField<DataSource.Factory>(media, "dataSourceFactory")
            val spec = DataSpec(Uri.parse(server.url))
            val first = factory.createDataSource()
            try {
                first.open(spec)
                assertArrayEquals(old, readSource(first, old.size))
            } finally { first.close() }
            cache.downloadStored(server.url)
            awaitPlayback("the entry is removed") { !cache.has(server.url) }
            server.tag = "\"two\""
            server.data = ByteArray(old.size) { 42 }
            val second = factory.createDataSource()
            try {
                assertThrows(AudioFileChangedException::class.java) { second.open(spec) }
            } finally { second.close() }
            val prepared = factory.createDataSource()
            try {
                prepared.open(spec)
                assertArrayEquals(server.data, readSource(prepared, old.size))
            } finally { prepared.close() }
        }
    }

    @Test fun aWriteFailureContinuesTheSameFileAndRejectsADifferentFile() {
        for (changed in listOf(false, true)) {
            val old = audioBytes(MIB + 128 * KIB)
            AudioServer(old).use { server ->
                val folder = temporary.newFolder()
                val cache = AudioCache(folder)
                cache.setItems(server.url, null, false)
                val source = CachedAudioDataSource(cache)
                try {
                    assertEquals(old.size.toLong(), source.open(DataSpec(Uri.parse(server.url))))
                    assertTrue(folder.resolve(AudioCache.name(server.url)).resolve("1").mkdir())
                    if (changed) server.beforeChunk = {
                        if (it >= MIB) {
                            server.tag = "\"two\""
                            server.data = ByteArray(old.size) { 42 }
                        }
                    }
                    assertArrayEquals(old.copyOf(MIB.toInt()), readSource(source, MIB.toInt()))
                    if (changed) {
                        assertThrows(AudioFileChangedException::class.java) { source.read(ByteArray(1), 0, 1) }
                    } else {
                        assertArrayEquals(old.copyOfRange(MIB.toInt(), old.size), readSource(source, (128 * KIB).toInt()))
                        assertEquals(C.RESULT_END_OF_INPUT, source.read(ByteArray(1), 0, 1))
                    }
                    assertTrue(cache.isRefused(server.url))
                    assertTrue(server.requests.count { it.start == MIB } >= 1)
                } finally { source.close() }
            }
        }
    }

    @Test fun invalidRangeTotalAndChunkedResponsesLearnTheirLengthAtTheEnd() {
        for ((partial, rangeTotal) in listOf(false to null, true to "*", true to "99999999999999999999999")) {
            val data = audioBytes(128 * KIB)
            AudioServer(data).use { server ->
                server.ranges = partial
                server.rangeTotal = rangeTotal
                server.chunked = true
                val cache = AudioCache(temporary.newFolder())
                cache.open(server.url).use { reader ->
                    val buffer = ByteArray(data.size)
                    var offset = 0
                    while (offset < data.size) {
                        val count = reader.read(offset.toLong(), buffer, offset, data.size - offset)
                        assertTrue(count > 0)
                        offset += count
                    }
                    assertArrayEquals(data, buffer)
                    assertEquals(C.RESULT_END_OF_INPUT, reader.read(offset.toLong(), ByteArray(1), 0, 1))
                    assertEquals(data.size.toLong(), reader.length)
                }
            }
        }
    }

    @Test fun aRequestExceptionReachesTheWaitingReader() {
        AudioServer(audioBytes(128 * KIB)).use { server ->
            val http = DefaultHttpDataSource.Factory().setContentTypePredicate { throw IllegalStateException("Test") }
            val cache = AudioCache(temporary.newFolder(), http = http)
            cache.open(server.url).use { reader ->
                val error = assertThrows(IOException::class.java) { reader.await(0) }
                assertTrue(error.cause is IllegalStateException)
            }
        }
    }

    @Test fun anEncodedResponseUsesTheDirectSource() {
        val data = audioBytes(128 * KIB)
        val compressed = ByteArrayOutputStream().apply { GZIPOutputStream(this).use { it.write(data) } }.toByteArray()
        AudioServer(compressed).use { server ->
            server.encoding = "gzip"
            server.ranges = false
            val cache = AudioCache(temporary.newFolder())
            val source = CachedAudioDataSource(cache)
            try {
                assertEquals(C.LENGTH_UNSET.toLong(), source.open(DataSpec(Uri.parse(server.url))))
                assertArrayEquals(data, readSource(source, data.size))
                assertTrue(cache.isRefused(server.url))
                assertFalse(cache.has(server.url))
                assertEquals(2, server.requests.size)
            } finally { source.close() }
        }
    }

    @Test fun aServerWithoutRangesKeepsOneConnectionAcrossTheEarlyLimit() {
        val data = audioBytes(6 * MIB)
        AudioServer(data).use { server ->
            server.ranges = false
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            val remaining = ByteArray(16)
            cache.open(server.url).use { second ->
                assertEquals(remaining.size, second.read(5 * MIB, remaining, 0, remaining.size))
                assertArrayEquals(data.copyOfRange(5 * MIB.toInt(), 5 * MIB.toInt() + remaining.size), remaining)
                cache.setItems(server.url, null, true)
                awaitPlayback("the sequential request completes") { cache.isComplete(server.url) }
            }
            assertEquals(listOf("bytes=0-5242879", null), server.requests.map { it.range })
            val sent = server.requests.last().sent.toList()
            assertEquals(0L, sent.first().start)
            assertEquals(data.size.toLong(), sent.last().end)
            assertTrue(sent.zipWithNext().all { (first, second) -> first.end == second.start })
        }
    }

    @Test fun aBoundedOpenReturnsTheRequestedLengthAndStopsAtTheFileEnd() {
        val data = audioBytes(128 * KIB)
        AudioServer(data).use { server ->
            val source = CachedAudioDataSource(AudioCache(temporary.newFolder()))
            val spec = DataSpec.Builder().setUri(server.url).setPosition(data.size - 16L).setLength(32).build()
            try {
                assertEquals(32L, source.open(spec))
                assertArrayEquals(data.takeLast(16).toByteArray(), readSource(source, 16))
                assertEquals(C.RESULT_END_OF_INPUT, source.read(ByteArray(1), 0, 1))
            } finally { source.close() }
        }
    }

    @Test fun aPositionAtLongMaxValueFailsWithoutWaitingForARequest() {
        AudioServer(audioBytes(KIB)).use { server ->
            val cache = AudioCache(temporary.newFolder())
            cache.open(server.url).use { reader ->
                assertThrows(DataSourceException::class.java) { reader.await(Long.MAX_VALUE) }
                assertTrue(server.requests.isEmpty())
                assertThrows(InvalidResponseCodeException::class.java) { reader.await(Long.MAX_VALUE - 1) }
            }
            assertEquals("bytes=${Long.MAX_VALUE - 1}-${Long.MAX_VALUE - 1}", server.requests.single().range)
        }
    }

    @Test fun startupRemovesAFolderWithAnUnreadableIndex() {
        val folder = temporary.newFolder()
        val entry = folder.resolve(AudioCache.name("https://example.test/track.mp3")).apply { mkdir() }
        entry.resolve("index.json").writeText("{")
        entry.resolve("0").writeBytes(audioBytes(KIB))
        val cache = AudioCache(folder)
        val restored = CountDownLatch(1)
        cache.schedule { restored.countDown() }
        assertTrue(restored.await(3, SECONDS))
        assertFalse(entry.exists())
    }

    @Test fun aRemovedEntryDoesNotRunItsScheduledRetry() {
        AudioServer(audioBytes(6 * MIB)).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            val entry = entry(cache, server.url)
            server.status = 503
            cache.setItems(server.url, null, true)
            awaitPlayback("the cache schedules a retry") {
                synchronized(entryLock(entry)) { ReflectionHelpers.getField<Long>(entry, "retryAfter") > 0 }
            }
            val diskBlocked = CountDownLatch(1)
            val releaseDisk = CountDownLatch(1)
            cache.schedule {
                diskBlocked.countDown()
                check(releaseDisk.await(5, SECONDS))
            }
            try {
                assertTrue(diskBlocked.await(3, SECONDS))
                cache.downloadStored(server.url)
                cache.setItems(null, null, false)
            } finally { releaseDisk.countDown() }
            awaitPlayback("the failed entry is removed") { !cache.has(server.url) }
            server.status = 200
            cache.setItems(server.url, null, true)
            awaitPlayback("the replacement entry completes") { cache.isComplete(server.url) }
            val requests = server.requests.size
            val afterRetry = CountDownLatch(1)
            cache.schedule(5) { afterRetry.countDown() }
            assertTrue(afterRetry.await(7, SECONDS))
            assertEquals(requests, server.requests.size)
        }
    }

    @Test fun cacheQueriesAndRoleChangesDoNotWaitForAnEntryLock() {
        val cache = AudioCache(temporary.newFolder())
        val url = "https://example.test/track.mp3"
        cache.setItems(url, null, false)
        val thread = Executors.newSingleThreadExecutor()
        try {
            synchronized(entryLock(entry(cache, url))) {
                thread.submit {
                    cache.setItems(null, url, false)
                    assertFalse(cache.isComplete(url))
                    assertFalse(cache.isRefused(url))
                    cache.refuse(url)
                    assertTrue(cache.isRefused(url))
                }.get(2, SECONDS)
            }
        } finally { thread.shutdownNow() }
    }

    @Test fun replacementAndPromotionKeepThePlayOfTheSelectedPreload() {
        AudioServer(audioBytes(KIB)).use { server ->
            val cache = AudioCache(temporary.newFolder())
            val url = server.url
            cache.setItems(null, url, false)
            val earlier = checkNotNull(cache.cachePlay(url))
            earlier.refused = true
            cache.setItems(null, url, false, newNext = true)
            val preload = checkNotNull(cache.cachePlay(url))
            assertNotSame(earlier, preload)
            preload.refused = true
            cache.setItems(url, url, false, newPlay = true, promoteNext = false)
            assertNotSame(preload, cache.cachePlay(url))
            cache.setItems(url, null, false, newPlay = true)
            assertTrue(cache.isRefused(url))
        }
    }

    @Test fun aVideoCandidateAndAPermanentRefusalKeepTheDirectRoute() {
        val cache = AudioCache(temporary.newFolder())
        val factory = AudioSourceFactory(RuntimeEnvironment.getApplication(), cache)
        val url = "https://example.test/track.mp3"
        val audio = MediaItem.Builder().setMediaId("queue:track").setUri(url).build()
        val video = MediaCandidate(MediaCandidateKind.ENCLOSURE, "video/mp4", listOf(url), null, null, null,
            null, null, null)
        assertTrue(factory.usesAudioCache(audio))
        assertFalse(factory.usesAudioCache(audio.withCandidates(listOf(video))))
        cache.setItems(url, null, false)
        cache.refuse(url)
        cache.setItems(null, url, false)
        assertFalse(factory.usesAudioCache(audio))
        cache.setItems(url, null, true, newPlay = true)
        assertFalse(factory.usesAudioCache(audio))
    }

    private fun entry(cache: AudioCache, url: String): CachedAudio =
        ReflectionHelpers.getField<Map<String, CachedAudio>>(cache, "entries").getValue(url)

    private fun entryLock(entry: CachedAudio): Any = ReflectionHelpers.getField(entry, "lock")
}

internal fun readSource(source: DataSource, length: Int): ByteArray {
    val data = ByteArray(length)
    var offset = 0
    while (offset < length) {
        val count = source.read(data, offset, length - offset)
        assertTrue(count > 0)
        offset += count
    }
    return data
}
