@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.player.NextTrackPreload
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NextTrackPreloadTest {
    @Test fun aPlayerUsesAudioFromThePreloadWithoutASecondRequestForTheStart() {
        val starts = CopyOnWriteArrayList<String>()
        val audio = RuntimeEnvironment.getApplication().resources.openRawResource(R.raw.chime).use { it.readBytes() }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio.wav") { exchange ->
            starts += exchange.requestHeaders.getFirst("Range").orEmpty()
            exchange.sendResponseHeaders(200, audio.size.toLong())
            exchange.responseBody.use { it.write(audio) }
        }
        server.start()
        try {
            withPlayer { player, preload, allocator ->
                val item = item(server, "audio.wav")
                preload.update(item)
                awaitPlayback("preloaded audio data") {
                    allocator.totalBytesAllocated > 0
                }
                assertNull(player.currentMediaItem)
                assertFalse(player.isPlaying)
                val source = preload.take(item)
                assertNotNull(source)
                player.setMediaSource(requireNotNull(source), 0)
                player.prepare()
                awaitPlayback("player ready") { player.playbackState == Player.STATE_READY }
                preload.releaseUsed()
                assertEquals(item, player.currentMediaItem)
                assertEquals(1, starts.count { it.isEmpty() || it.startsWith("bytes=0-") })
            }
        } finally {
            server.stop(0)
        }
    }

    @Test fun a404RemovesThePreloadAndAllowsOneRetryAfterEachReset() {
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/missing.wav") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.start()
        try {
            withPlayer(playedPhase = true) { _, preload, _ ->
                val item = item(server, "missing.wav")
                val start = "Preload start: queue:missing.wav"
                val error = "Preload error: queue:missing.wav"
                preload.update(item)
                awaitPlayback("first preload error") { messages().count { it == error } == 1 }
                assertTrue(requests.get() > 0)
                preload.update(item)
                assertNull(preload.take(item))
                assertEquals(1, messages().count { it == start })

                preload.retryFailure()
                preload.update(item)
                awaitPlayback("second preload error") { messages().count { it == error } == 2 }
                preload.retryFailure()
                preload.update(item)
                assertNull(preload.pendingItem)
                assertEquals(2, messages().count { it == start })

                preload.resetFailure()
                preload.update(item)
                awaitPlayback("preload error after reset") { messages().count { it == error } == 3 }
                preload.retryFailure()
                preload.update(item)
                awaitPlayback("retry error after reset") { messages().count { it == error } == 4 }
                assertEquals(4, messages().count { it == start })
            }
        } finally {
            server.stop(0)
        }
    }

    @Test fun aDifferentItemCannotTakeThePreload() {
        withPlayer { _, preload, _ ->
            val first = MediaItem.Builder().setMediaId("queue:first")
                .setUri("android.resource://org.musicindex.rainbrook/${R.raw.chime}").build()
            val different = first.buildUpon().setMediaId("queue:different").build()
            preload.update(first)
            assertNull(preload.take(different))
            assertNull(preload.take(first))
            assertFalse(preload.hasPending)
        }
    }

    private fun item(server: HttpServer, name: String) = MediaItem.Builder().setMediaId("queue:$name")
        .setUri("http://127.0.0.1:${server.address.port}/$name").build()

    private fun messages() = ShadowLog.getLogsForTag("PreloadTest").map { it.msg }

    private fun withPlayer(
        playedPhase: Boolean = false,
        test: (ExoPlayer, NextTrackPreload, DefaultAllocator) -> Unit,
    ) {
        val app = RuntimeEnvironment.getApplication()
        val allocator = DefaultAllocator(true, 64 * 1024)
        val loadControl = DefaultLoadControl.Builder().setAllocator(allocator).build()
        val player = ExoPlayer.Builder(app).setLoadControl(loadControl).build()
        val preload = NextTrackPreload(app, loadControl, player.playbackLooper,
            Handler(Looper.getMainLooper()), "PreloadTest") { playedPhase }
        try {
            test(player, preload, allocator)
        } finally {
            preload.release()
            player.release()
        }
    }
}

internal fun awaitPlayback(description: String, condition: () -> Boolean) {
    val deadline = System.nanoTime() + 10_000_000_000L
    while (!condition() && System.nanoTime() < deadline) {
        shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS)
        Thread.sleep(5)
    }
    assertTrue(description, condition())
}
