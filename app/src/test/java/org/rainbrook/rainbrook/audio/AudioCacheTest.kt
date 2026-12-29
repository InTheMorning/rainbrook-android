@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import android.net.Uri
import androidx.media3.common.MediaItem
import org.rainbrook.rainbrook.player.withTrialSource
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.Closeable
import java.io.File
import org.json.JSONObject
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.awaitPlayback
import org.rainbrook.rainbrook.player.PLAYABLE_TYPES
import org.rainbrook.rainbrook.player.sourceFailure
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.SourceFailure

class AudioLoadTest {
    @Test fun selectsASeekAndKeepsANearbyRequest() {
        val ranges = listOf(AudioRange(0, MIB), AudioRange(9 * MIB, 12 * MIB))
        val seek = 8 * MIB
        val active = AudioRequest(seek - 512 * KIB, 9 * MIB)
        assertEquals(active.position, selectAudioRequest(ranges, 12 * MIB, listOf(seek), seek,
            AudioMode.FULL, active, true)?.position)
        assertEquals(AudioRequest(seek, 9 * MIB, ahead = true, demand = true),
            selectAudioRequest(ranges, 12 * MIB, listOf(seek), seek, AudioMode.FULL, null, true))
        assertEquals(active, selectAudioRequest(ranges, null, listOf(4 * MIB), seek,
            AudioMode.FULL, active, false))
        assertEquals(AudioRequest(MIB, 9 * MIB), selectAudioRequest(ranges, 12 * MIB, emptyList(), 9 * MIB,
            AudioMode.FULL, null, true))
    }

    @Test fun appliesTheModeLimits() {
        val ranges = listOf(AudioRange(0, MIB))
        assertEquals(AudioRequest(MIB, 8 * MIB, ahead = true),
            selectAudioRequest(ranges, 300 * MIB, emptyList(), 0, AudioMode.LARGE, null, true))
        assertNull(selectAudioRequest(listOf(AudioRange(0, 2 * MIB)), 300 * MIB, emptyList(), 0,
            AudioMode.LARGE, null, true))
        assertEquals(AudioRequest(MIB, 5 * MIB),
            selectAudioRequest(ranges, 6 * MIB, emptyList(), 0, AudioMode.EARLY, null, true))
        assertNull(selectAudioRequest(ranges, 6 * MIB, emptyList(), 0, AudioMode.IDLE, null, true))
        assertEquals(AudioRequest(MIB, MIB + 256 * KIB, ahead = true, demand = true),
            selectAudioRequest(ranges, 6 * MIB, listOf(MIB), 0, AudioMode.IDLE, null, true))
        assertEquals(AudioRequest(0, null),
            selectAudioRequest(emptyList(), null, emptyList(), 0, AudioMode.FULL, null, true))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioCacheTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun fillsOnlyTheGapAfterAnEarlyReadAndASeek() {
        val data = audioBytes(7 * MIB)
        AudioServer(data).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            val tail = 7 * MIB - 128 * KIB
            cache.open(server.url).use { reader ->
                assertArrayEquals(data.copyOfRange(0, 16), bytes(reader, 0, 16))
                assertArrayEquals(data.copyOfRange(tail.toInt(), data.size), bytes(reader, tail, (128 * KIB).toInt()))
            }
            cache.setItems(server.url, null, true)
            awaitPlayback("all bytes") { cache.isComplete(server.url) }
            assertEquals(server.requests.toString(), data.size.toLong(), server.sent.sumOf { it.end - it.start })
            assertEquals(listOf(0L, tail, 5 * MIB).toSet(), server.requests.map { it.start }.toSet())
            assertTrue(server.requests.drop(1).all { it.validator == "\"one\"" })
        }
    }

    @Test fun sharesEachByteBetweenTwoReadersAndRestoresTheIndex() {
        val data = audioBytes(2 * MIB)
        AudioServer(data).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(server.url, null, true)
            val threads = Executors.newFixedThreadPool(2)
            try {
                val first = threads.submit<ByteArray> { cache.open(server.url).use { bytes(it, 0, data.size) } }
                val second = threads.submit<ByteArray> { cache.open(server.url).use { bytes(it, 0, data.size) } }
                assertArrayEquals(data, first.get(15, TimeUnit.SECONDS))
                assertArrayEquals(data, second.get(15, TimeUnit.SECONDS))
                assertEquals(data.size.toLong(), server.sent.sumOf { it.end - it.start })
                val count = server.requests.size
                val restored = AudioCache(folder)
                awaitPlayback("stored index") { restored.isComplete(server.url) }
                restored.open(server.url).use { assertArrayEquals(data, bytes(it, 0, data.size)) }
                assertEquals(count, server.requests.size)
            } finally {
                threads.shutdownNow()
            }
        }
    }

    @Test fun rejectsChangedBytesAndBypassesTheCacheAfterTheSecondChange() {
        AudioServer(audioBytes(2 * MIB)).use { server ->
            val cache = AudioCache(temporary.newFolder())
            cache.setItems(server.url, null, false)
            for (tag in listOf("\"two\"", "\"three\"")) {
                cache.open(server.url).use { reader ->
                    assertEquals(server.data[0], bytes(reader, 0, 1)[0])
                    server.tag = tag
                    server.data = ByteArray(2 * MIB.toInt()) { tag[1].code.toByte() }
                    assertThrows(AudioFileChangedException::class.java) { reader.await(MIB) }
                    assertThrows(AudioFileChangedException::class.java) { reader.await(0) }
                }
            }
            assertTrue(cache.isRefused(server.url))
            val source = CachedAudioDataSource(cache)
            try {
                source.open(DataSpec(Uri.parse(server.url)))
                val data = ByteArray(1)
                assertEquals(1, source.read(data, 0, 1))
                assertEquals(server.data[0], data[0])
            } finally {
                source.close()
            }
        }
    }

    @Test fun keepsTheCurrentAndNextEntriesAndRemovesTheOldestPlay() {
        AudioServer(ByteArray(128 * KIB.toInt())).use { server ->
            val cache = AudioCache(temporary.newFolder(), limit = 4 * 128 * KIB)
            val urls = (1..5).map { server.url + "?track=$it" }
            for (url in urls.take(4)) {
                cache.setItems(url, null, true)
                awaitPlayback("complete $url") { cache.isComplete(url) }
                Thread.sleep(2)
            }
            cache.setItems(urls[0], urls[4], true)
            awaitPlayback("oldest unprotected entry removed") { cache.isComplete(urls[4]) && !cache.isComplete(urls[1]) }
            assertTrue(cache.isComplete(urls[0]))
            assertTrue(cache.isComplete(urls[2]))
            assertTrue(cache.isComplete(urls[3]))
        }
    }

    @Test fun givesTheHttpErrorWhenTheReaderNeedsTheFailedPart() {
        AudioServer(audioBytes(6 * MIB)).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            server.status = 404
            cache.setItems(server.url, null, true)
            awaitPlayback("background failure") { server.requests.any { it.start == 5 * MIB } }
            cache.open(server.url).use { reader ->
                assertArrayEquals(server.data.copyOfRange(0, 16), bytes(reader, 0, 16))
                val error = assertThrows(InvalidResponseCodeException::class.java) { reader.await(5 * MIB) }
                val playback = PlaybackException("HTTP", error, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
                assertEquals(SourceFailure.Http(404u), sourceFailure(playback))
            }
        }
    }

    @Test fun readsFromTheNetworkWhenTheCacheFolderCannotBeWritten() {
        AudioServer(audioBytes(128 * KIB)).use { server ->
            val cache = AudioCache(temporary.newFile())
            val source = CachedAudioDataSource(cache)
            try {
                assertEquals(server.data.size.toLong(), source.open(DataSpec(Uri.parse(server.url))))
                val bytes = ByteArray(16)
                assertEquals(bytes.size, source.read(bytes, 0, bytes.size))
                assertArrayEquals(server.data.copyOf(bytes.size), bytes)
                assertTrue(cache.isRefused(server.url))
            } finally {
                source.close()
            }
        }
    }

    @Test fun routesOnlyProgressiveQueueAudioToTheCache() {
        val cache = AudioCache(temporary.newFolder())
        val factory = AudioSourceFactory(RuntimeEnvironment.getApplication(), cache)
        val audio = MediaItem.Builder().setMediaId("queue:1").setUri("https://example.test/track.mp3").build()
        assertTrue(factory.usesAudioCache(audio))
        assertFalse(factory.usesAudioCache(audio.buildUpon().setUri("https://example.test/live.m3u8").build()))
        assertFalse(factory.usesAudioCache(audio.buildUpon().setMimeType("video/mp4").build()))
        assertFalse(factory.usesAudioCache(audio.buildUpon().setMediaId("station:1").build()))
        assertFalse(factory.usesAudioCache(audio.buildUpon().setMediaId("live:1").build()))
        val download = audio.buildUpon().setUri("file:///track.mp3").build()
        assertFalse(factory.usesAudioCache(download))
        assertTrue(isSingleAudioFile(download))
        val controllerItem = MediaItem.Builder().setMediaId("queue:1")
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(download.localConfiguration!!.uri).build())
            .build()
        assertTrue(isSingleAudioFile(controllerItem))
        val switched = audio.withTrialSource("https://example.test/stream", "application/x-mpegURL")
        val controllerSwitch = controllerItem.buildUpon().setMediaMetadata(switched.mediaMetadata).build()
        assertFalse(isSingleAudioFile(controllerSwitch))
        cache.refuse("https://example.test/track.mp3")
        assertFalse(factory.usesAudioCache(audio))
    }

    @Test fun hlsMimeTypesIdentifyStreamsWithoutAFileExtension() {
        val stream = MediaItem.Builder().setMediaId("queue:1").setUri("https://example.test/stream")
        val hlsTypes = PLAYABLE_TYPES.filter { it.endsWith("mpegurl") }
        assertEquals(4, hlsTypes.size)
        for (type in hlsTypes) {
            assertFalse(type, isSingleAudioFile(stream.setMimeType(type).build()))
            assertFalse(type, isSingleAudioFile(stream.setMimeType("${type.uppercase()}; charset=utf-8").build()))
        }
        assertTrue(isSingleAudioFile(stream.setUri("https://example.test/track.mp3").setMimeType("audio/mpeg").build()))
    }

    private fun bytes(reader: CachedAudio.Reader, position: Long, length: Int): ByteArray {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = reader.read(position + offset, bytes, offset, length - offset)
            check(count > 0)
            offset += count
        }
        return bytes
    }
}

internal fun awaitStored(folder: File, end: Long, url: String? = null) {
    awaitPlayback("stored prefix of $end bytes") {
        val entries = if (url == null) folder.listFiles().orEmpty().asList()
            else listOf(folder.resolve(AudioCache.name(url)))
        entries.any { entry ->
            runCatching {
                val range = JSONObject(entry.resolve("index.json").readText()).getJSONArray("ranges").getJSONArray(0)
                range.getLong(0) == 0L && range.getLong(1) == end
            }.getOrDefault(false)
        }
    }
}

internal fun audioBytes(size: Long) = ByteArray(size.toInt()) { it.toByte() }

internal class AudioServer(@Volatile var data: ByteArray, private val chunkSize: Long = 64 * KIB) : Closeable {
    data class Request(val start: Long, val range: String?, val validator: String?) {
        val sent = CopyOnWriteArrayList<AudioRange>()
    }
    val requests = CopyOnWriteArrayList<Request>()
    val sent = CopyOnWriteArrayList<AudioRange>()
    @Volatile var tag = "\"one\""
    @Volatile var status = 200
    @Volatile var ranges = true
    @Volatile var rangeTotal: String? = null
    @Volatile var chunked = false
    @Volatile var encoding: String? = null
    @Volatile var beforeResponse: (Request) -> Unit = {}
    @Volatile var beforeChunk: (Long) -> Unit = {}
    private val stopped = AtomicBoolean()
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        this.executor = this@AudioServer.executor
        createContext("/", ::serve)
        start()
    }
    val url = "http://127.0.0.1:${server.address.port}/audio.wav"

    private fun serve(exchange: HttpExchange) = exchange.use {
        val range = exchange.requestHeaders.getFirst("Range")
        val validator = exchange.requestHeaders.getFirst("If-Range")
        val requestedStart = range?.substringAfter("bytes=")?.substringBefore('-')?.toLong() ?: 0
        val request = Request(requestedStart, range, validator)
        requests += request
        beforeResponse(request)
        if (status >= 400) {
            exchange.responseHeaders.set("Retry-After", "75")
            exchange.sendResponseHeaders(status, -1)
            return@use
        }
        val bytes = data
        val etag = tag
        val partial = ranges && range != null && (validator == null || validator == etag)
        val start = if (partial) requestedStart else 0
        exchange.responseHeaders.set("ETag", etag)
        exchange.responseHeaders.set("Content-Type", "audio/wav")
        encoding?.let { exchange.responseHeaders.set("Content-Encoding", it) }
        if (start >= bytes.size) {
            exchange.responseHeaders.set("Content-Range", "bytes */${bytes.size}")
            exchange.sendResponseHeaders(416, -1)
            return@use
        }
        val end = if (partial) minOf(range.substringAfter('-').toLongOrNull()?.plus(1) ?: Long.MAX_VALUE,
            bytes.size.toLong()) else bytes.size.toLong()
        if (partial) exchange.responseHeaders.set("Content-Range", "bytes $start-${end - 1}/${rangeTotal ?: bytes.size}")
        exchange.sendResponseHeaders(if (partial) 206 else 200, if (chunked) 0 else end - start)
        exchange.responseBody.use { output ->
            var position = start
            while (position < end) {
                val count = minOf(chunkSize, end - position).toInt()
                beforeChunk(position)
                output.write(bytes, position.toInt(), count)
                val part = AudioRange(position, position + count)
                request.sent += part
                sent += part
                position += count
            }
        }
    }

    override fun close() {
        if (stopped.compareAndSet(false, true)) {
            server.stop(0)
            executor.shutdownNow()
        }
    }
}
