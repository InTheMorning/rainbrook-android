package org.rainbrook.rainbrook.audio

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.awaitPlayback
import org.rainbrook.rainbrook.download.DownloadCancellation
import org.rainbrook.rainbrook.download.DownloadFiles
import org.rainbrook.rainbrook.download.DownloadHttp
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.DownloadJob
import uniffi.musicindex_ffi.DownloadOutcome

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioCacheDownloadTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun aChangedFileMakesTheDownloadUseTheDirectPath() {
        AudioServer(audioBytes(6 * MIB)).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            cache.setItems(null, null, false)
            server.data = ByteArray(6 * MIB.toInt()) { 37 }
            server.tag = "\"changed\""
            val files = DownloadFiles(temporary.newFolder())
            val job = DownloadJob(false, "feed", "track", server.url, emptyList(), 0u, group = null)
            val http = DownloadHttp()
            val outcome = http.transfer(job, http.call(job), files, cache,
                { files.store(it, job); true }, progress = {})
            assertEquals(DownloadOutcome.Stored, outcome)
            assertArrayEquals(server.data, files.file(job.trackGuid)?.readBytes())
            assertEquals(listOf(0L, 5 * MIB, 0L), server.requests.map { it.start })
            assertNull(server.requests.last().range)
        }
    }

    @Test fun aDownloadAndAReaderRepairADeletedBlockDuringTheLoad() {
        val data = audioBytes(2 * MIB)
        AudioServer(data).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            val release = CountDownLatch(1)
            val held = AtomicBoolean()
            server.beforeChunk = { position ->
                if (position == 64 * KIB && held.compareAndSet(false, true)) check(release.await(10, SECONDS))
            }
            cache.setItems(server.url, null, true)
            val files = DownloadFiles(temporary.newFolder())
            val job = DownloadJob(false, "feed", "track", server.url, emptyList(), 0u, group = null)
            val http = DownloadHttp()
            val thread = Executors.newSingleThreadExecutor()
            try {
                cache.open(server.url).use { reader ->
                    reader.await(0)
                    val downloadRead = CountDownLatch(1)
                    val outcome = thread.submit<DownloadOutcome> {
                        http.transfer(job, http.call(job), files, cache, { files.store(it, job); true }) {
                            if (it == (64 * KIB).toDouble() / data.size) downloadRead.countDown()
                        }
                    }
                    assertTrue(downloadRead.await(5, SECONDS))
                    assertTrue(folder.resolve(AudioCache.name(server.url)).resolve("0").delete())
                    release.countDown()
                    reader.await(64 * KIB)
                    val bytes = ByteArray(data.size)
                    var offset = 0
                    while (offset < bytes.size) {
                        val count = reader.read(offset.toLong(), bytes, offset, bytes.size - offset)
                        assertTrue(count > 0)
                        offset += count
                    }
                    assertArrayEquals(data, bytes)
                    assertEquals(DownloadOutcome.Stored, outcome.get(8, SECONDS))
                    assertArrayEquals(data, files.file(job.trackGuid)?.readBytes())
                    assertTrue(server.requests.count { it.start == 0L } >= 2)
                }
            } finally {
                release.countDown()
                thread.shutdownNow()
            }
        }
    }

    @Test fun cancelWakesTheCacheReaderAndDeletesTheTemporaryFile() {
        AudioServer(audioBytes(6 * MIB)).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            cache.setItems(null, null, false)
            val waiting = CountDownLatch(1)
            val release = CountDownLatch(1)
            server.beforeResponse = {
                if (it.start == 5 * MIB) {
                    waiting.countDown()
                    check(release.await(10, SECONDS))
                }
            }
            val files = DownloadFiles(temporary.newFolder())
            val job = DownloadJob(false, "feed", "track", server.url, emptyList(), 0u, group = null)
            val http = DownloadHttp()
            val call = http.call(job)
            val cancellation = DownloadCancellation(call)
            val thread = Executors.newSingleThreadExecutor()
            try {
                val result = thread.submit<DownloadOutcome> {
                    http.transfer(job, call, files, cache, { error("The download was canceled.") }, cancellation) {}
                        .also { assertFalse(Thread.currentThread().isInterrupted) }
                }
                assertTrue(waiting.await(5, SECONDS))
                assertTrue(files.folder.listFiles().orEmpty().any { it.extension == "tmp" })
                cancellation.cancel()
                assertEquals(DownloadOutcome.Failed(null, null), result.get(3, SECONDS))
                assertTrue(call.isCanceled())
                assertTrue(files.folder.listFiles().orEmpty().isEmpty())
                cache.downloadStored(server.url)
                awaitPlayback("the canceled reader is closed") { !cache.has(server.url) }
            } finally {
                release.countDown()
                thread.shutdownNow()
            }
        }
    }

    @Test fun storesTheSharedBytesAndReturnsTheRetryHeaderOfAMissingPart() {
        val bytes = audioBytes(6 * MIB)
        AudioServer(bytes).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            val files = DownloadFiles(temporary.newFolder())
            val http = DownloadHttp()
            val job = DownloadJob(false, "feed", "track", server.url, emptyList(), 0u, group = null)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            cache.setItems(null, null, false)
            server.status = 429
            assertEquals(DownloadOutcome.Failed(429u, "75"), http.transfer(job, http.call(job), files, cache,
                { error("A failed download cannot be stored.") }, progress = {}))
            assertNull(files.file(job.trackGuid))
            server.status = 200
            val progress = mutableListOf<Double?>()
            assertEquals(DownloadOutcome.Stored, http.transfer(job, http.call(job), files, cache, {
                files.store(it, job)
                true
            }, progress = progress::add))
            assertArrayEquals(bytes, files.file(job.trackGuid)?.readBytes())
            assertEquals(1.0, progress.last()!!, 0.0001)
            assertEquals(server.requests.toString(), bytes.size.toLong(), server.sent.sumOf { it.end - it.start })
            cache.downloadStored(server.url)
            awaitPlayback("the cache removes the stored download") { !cache.has(server.url) }
        }
    }
}
