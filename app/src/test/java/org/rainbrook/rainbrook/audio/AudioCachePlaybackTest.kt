@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.PlaybackService
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.awaitPlayback
import org.rainbrook.rainbrook.player.DropRetryPolicy
import org.rainbrook.rainbrook.player.NextTrackPreload
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.audioFileChanged
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import uniffi.musicindex_ffi.LastSource
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioCachePlaybackTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun playsToTheEndAndReplaysWithNoNetworkRequest() {
        val app = RuntimeEnvironment.getApplication()
        val wav = app.resources.openRawResource(R.raw.chime).use { it.readBytes() }
        AudioServer(wav).use { server ->
            val cache = AudioCache(temporary.newFolder())
            val player = ExoPlayer.Builder(app).setMediaSourceFactory(AudioSourceFactory(app, cache)).build()
            try {
                val item = item(server)
                cache.setItems(server.url, null, true)
                play(player, item)
                awaitPlayback("first play ends") { player.playbackState == Player.STATE_ENDED }
                awaitPlayback("current item cached") { cache.isComplete(server.url) }
                assertEquals(wav.size.toLong(), server.sent.sumOf { it.end - it.start })
                val requests = server.requests.size
                play(player, item)
                awaitPlayback("second play ends") { player.playbackState == Player.STATE_ENDED }
                assertEquals(requests, server.requests.size)
            } finally {
                player.release()
            }
        }
    }

    @Test fun startsTheNextItemWithTheServerOff() {
        val app = RuntimeEnvironment.getApplication()
        val folder = temporary.newFolder()
        val cache = AudioCache(folder)
        val item = AudioServer(silentWav()).use { server ->
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            assertEquals(5 * MIB, server.sent.sumOf { it.end - it.start })
            item(server)
        }
        val player = ExoPlayer.Builder(app).setMediaSourceFactory(AudioSourceFactory(app, cache)
            .setLoadErrorHandlingPolicy(DropRetryPolicy { false })).build()
        try {
            play(player, item)
            awaitPlayback("offline playback starts") { player.isPlaying && player.currentPosition > 0 }
        } finally {
            player.release()
        }
    }

    @Test fun theServicePreparesAChangedFileAgainAtTheSamePosition() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        val cache = app.audioCache
        AudioServer(silentWav()).use { server ->
            cache.setItems(null, server.url, false)
            awaitStored(app.cacheDir.resolve("audio"), 5 * MIB)
            cache.setItems(null, null, false)
            server.tag = "\"new\""
            server.data = silentWav().apply { this[44] = 1 }
            PlaybackCenter.initialize(app)
            PlaybackCenter.setLastSource(LastSource.Queue)
            val track = QueueItem(id = "changed", feedGuid = "feed", trackGuid = "track",
                group = MediumGroup.MUSIC, title = "Track", artist = null, imageUrl = null, audioUrl = server.url,
                durationSeconds = null, isExplicit = false, candidates = emptyList(), versions = emptyList())
            PlaybackCenter.queue(QueueEvent.StartContext(listOf(track), 0u, "Playlist"))
            PlaybackCenter.queue(QueueEvent.SetResumeSeconds(29.0))
            val service = Robolectric.buildService(PlaybackService::class.java).create()
            try {
                val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
                var changedAt: Long? = null
                engine.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        if (error.audioFileChanged()) changedAt = engine.currentPosition
                    }
                })
                ReflectionHelpers.getField<MediaSession>(service.get(), "session").player.play()
                awaitPlayback("new file plays") { changedAt != null && engine.isPlaying }
                assertEquals(29_000L, changedAt)
                assertTrue(engine.currentPosition >= 29_000L)
            } finally {
                service.destroy()
            }
        }
    }

    @Test fun theServicePlaysTheNextTrackAfterTheServersStop() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        AudioServer(silentWav(8_000)).use { first ->
            AudioServer(silentWav(8_000)).use { next ->
                withService(listOf(track("first", first), track("next", next))) { player, engine, _, _ ->
                    player.play()
                    awaitPlayback("the first track plays") { engine.isPlaying && engine.currentPosition > 0 }
                    awaitPlayback("the first track is complete") { app.audioCache.isComplete(first.url) }
                    awaitStored(app.cacheDir.resolve("audio"), 5 * MIB, next.url)
                    assertEquals(5 * MIB, next.sent.sumOf { it.end - it.start })
                    assertEquals("queue:first", engine.currentMediaItem?.mediaId)
                    first.close()
                    next.close()
                    engine.seekTo(engine.duration)
                    awaitPlayback("the next track plays offline") {
                        engine.currentMediaItem?.mediaId == "queue:next" && engine.isPlaying && engine.currentPosition > 0
                    }
                    assertTrue(ShadowLog.getLogsForTag("Rainbrook").any { it.msg == "Preload use: queue:next" })
                }
            }
        }
    }

    @Test fun completionDuringPauseStartsTheServicesPreload() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        AudioServer(silentWav(8_000)).use { first ->
            AudioServer(silentWav(8_000)).use { next ->
                val release = CountDownLatch(1)
                first.beforeChunk = { if (it >= 2 * MIB) check(release.await(10, SECONDS)) }
                try {
                    withService(listOf(track("first", first), track("next", next))) { player, engine, preload, _ ->
                        player.play()
                        awaitPlayback("the first track plays") { engine.isPlaying }
                        assertTrue(engine.duration - engine.currentPosition > 60_000L)
                        player.pause()
                        assertFalse(app.audioCache.isComplete(first.url))
                        assertFalse(preload.hasPending)
                        release.countDown()
                        awaitPlayback("the paused track completes") { app.audioCache.isComplete(first.url) }
                        awaitPlayback("the next track starts loading during the pause") { next.requests.isNotEmpty() }
                        assertEquals("queue:next", preload.pendingItem?.mediaId)
                        assertFalse(engine.isPlaying)
                    }
                } finally { release.countDown() }
            }
        }
    }

    @Test fun theServiceRetriesAFailedPreloadWhenTheNetworkReturns() {
        withFailedPreload { engine, preload, service, next ->
            val callback = ReflectionHelpers.getField<ConnectivityManager.NetworkCallback>(service, "networkCallback")
            val network = ShadowNetwork.newInstance(123)
            callback.onLost(network)
            next.status = 200
            callback.onAvailable(network)
            val capabilities = ShadowNetworkCapabilities.newInstance()
            shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            callback.onCapabilitiesChanged(network, capabilities)
            awaitPlayback("the preload reads audio after the network returns") {
                preload.pendingItem?.mediaId == "queue:next" && next.sent.isNotEmpty()
            }
            assertEquals("queue:first", engine.currentMediaItem?.mediaId)
        }
    }

    @Test fun theServiceRetriesAnEarlyPreloadFailureWhenSixtySecondsRemain() {
        withFailedPreload { engine, preload, _, next ->
            assertTrue(engine.duration - engine.currentPosition > 60_000L)
            next.status = 200
            assertEquals(1, ShadowLog.getLogsForTag("Rainbrook").count { it.msg == "Preload start: queue:next" })
            assertNull(preload.pendingItem)
            engine.seekTo(engine.duration - 50_000L)
            awaitPlayback("the preload reads audio after the seek") {
                preload.pendingItem?.mediaId == "queue:next" && next.sent.isNotEmpty()
            }
        }
    }

    private fun withFailedPreload(test: (ExoPlayer, NextTrackPreload, PlaybackService, AudioServer) -> Unit) {
        AudioServer(silentWav(8_000)).use { first ->
            AudioServer(silentWav()).use { next ->
                next.status = 404
                withService(listOf(track("first", first), track("next", next))) { player, engine, preload, service ->
                    ReflectionHelpers.setField(service, "networkPathSatisfied", true)
                    player.play()
                    awaitPlayback("the first track plays") { engine.isPlaying }
                    player.pause()
                    awaitPlayback("the next track preload fails") {
                        ShadowLog.getLogsForTag("Rainbrook").any { it.msg == "Preload error: queue:next" }
                    }
                    test(engine, preload, service, next)
                }
            }
        }
    }

    @Test fun twoFileChangesInOneExoPlayerPlayUseTheDirectSource() {
        val app = RuntimeEnvironment.getApplication()
        AudioServer(silentWav()).use { server ->
            val folder = temporary.newFolder()
            val cache = AudioCache(folder)
            cache.setItems(null, server.url, false)
            awaitStored(folder, 5 * MIB)
            cache.setItems(server.url, null, false)
            val sequence = AtomicInteger()
            server.beforeResponse = {
                if (it.validator != null) server.tag = "\"file-${sequence.incrementAndGet()}\""
            }
            val player = ExoPlayer.Builder(app).setMediaSourceFactory(AudioSourceFactory(app, cache)
                .setLoadErrorHandlingPolicy(DropRetryPolicy { false })).build()
            try {
                var changes = 0
                player.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        if (error.audioFileChanged() && ++changes <= 2) player.prepare()
                    }
                })
                player.setMediaItem(item(server), 29_000)
                player.prepare()
                player.play()
                awaitPlayback("the second change starts direct playback") {
                    changes == 2 && player.isPlaying && player.currentPosition > 29_000
                }
                assertTrue(cache.isRefused(server.url))
                assertNull(server.requests.last().validator)
            } finally { player.release() }
        }
    }

    @Test fun aRefusedPreloadStaysDirectWhenTheServiceStartsItsPlay() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        val folder = app.cacheDir.resolve("audio")
        assertTrue(folder.createNewFile())
        AudioServer(silentWav()).use { first ->
            AudioServer(silentWav()).use { next ->
                first.beforeResponse = {
                    // The second request is the direct request of the first track. The cache can operate after it.
                    if (first.requests.size == 2) check(folder.delete() && folder.mkdir())
                }
                next.beforeResponse = {
                    if (next.requests.size == 1) check(folder.resolve(AudioCache.name(next.url)).resolve("0").mkdirs())
                }
                withService(listOf(track("first", first), track("next", next))) { player, engine, _, _ ->
                    player.play()
                    awaitPlayback("the preload tries the cache and continues directly") {
                        app.audioCache.isRefused(next.url) && next.requests.size == 2
                    }
                    assertTrue(app.audioCache.isRefused(first.url))
                    // The simulated audio device can go to the end of this short track before this line.
                    if (engine.currentMediaItem?.mediaId == "queue:first") player.seekToNext()
                    awaitPlayback("the preloaded track plays") {
                        engine.currentMediaItem?.mediaId == "queue:next" && engine.isPlaying && engine.currentPosition > 0
                    }
                    assertTrue(app.audioCache.isRefused(next.url))
                    assertEquals(2, next.requests.size)
                    assertTrue(ShadowLog.getLogsForTag("Rainbrook").any { it.msg == "Preload use: queue:next" })
                }
            }
        }
    }

    private fun withService(items: List<QueueItem>, test: (Player, ExoPlayer, NextTrackPreload, PlaybackService) -> Unit) {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        PlaybackCenter.setLastSource(LastSource.Queue)
        PlaybackCenter.queue(QueueEvent.StartContext(items, 0u, "Playlist"))
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            test(ReflectionHelpers.getField<MediaSession>(service.get(), "session").player,
                ReflectionHelpers.getField(service.get(), "engine"),
                ReflectionHelpers.getField(service.get(), "nextTrackPreload"), service.get())
        } finally { service.destroy() }
    }

    private fun track(id: String, server: AudioServer) = QueueItem(id = id, feedGuid = "feed", trackGuid = id,
        group = MediumGroup.MUSIC, title = id, artist = null, imageUrl = null, audioUrl = server.url,
        durationSeconds = null, isExplicit = false, candidates = emptyList(), versions = emptyList())

    private fun play(player: ExoPlayer, item: MediaItem) {
        player.setMediaItem(item, true)
        player.prepare()
        player.play()
    }

    private fun item(server: AudioServer) = MediaItem.Builder().setMediaId("queue:test").setUri(server.url).build()

    private fun silentWav(sampleRate: Int = 48_000): ByteArray {
        val size = (6 * MIB).toInt()
        return ByteBuffer.allocate(size + 44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(2).putInt(sampleRate).putInt(4 * sampleRate).putShort(4).putShort(16)
            .put("data".toByteArray()).putInt(size).array()
    }
}
