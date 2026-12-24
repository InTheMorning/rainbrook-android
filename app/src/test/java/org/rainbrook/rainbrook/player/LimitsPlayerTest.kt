@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.MediaItem
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.SilenceMediaSource
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.recoverLivePosition
import org.rainbrook.rainbrook.relayActive
import org.rainbrook.rainbrook.seekAfterLimitRelease
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LimitsPlayerTest {
    @Test fun aLostLivePositionNotifiesBoostBeforeSeekingAndPreparing() {
        val engine = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        val calls = mutableListOf<String>()
        val player = object : ForwardingPlayer(engine) {
            override fun seekToDefaultPosition() { calls.add("seek") }
            override fun prepare() { calls.add("prepare") }
        }
        try {
            assertFalse(recoverLivePosition(player, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, true) {
                fail()
            })
            assertTrue(recoverLivePosition(player, PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW, true) {
                calls.add("positionLost")
            })
            assertEquals(listOf("positionLost", "seek", "prepare"), calls)
        } finally {
            engine.release()
        }
    }

    @Test fun releasedLivePlaySeeksBeforePrepareAndTrackPlayKeepsItsPosition() {
        val engine = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        val calls = mutableListOf<String>()
        var mediaId = ""
        val observed = object : ForwardingPlayer(engine) {
            override fun getCurrentMediaItem(): MediaItem? = engine.currentMediaItem?.buildUpon()?.setMediaId(mediaId)?.build()
            override fun seekToDefaultPosition() { calls.add("default"); super.seekToDefaultPosition() }
            override fun prepare() { calls.add("prepare"); super.prepare() }
        }
        try {
            listOf("live:item", "queue:track").forEach { id ->
                mediaId = id
                engine.setMediaSource(SilenceMediaSource.Factory().setDurationUs(120_000_000).createMediaSource())
                engine.seekTo(42_000)
                engine.pause()
                var now = 0.0
                var released = false
                val driver = LimitsDriver(
                    now = { now }, post = { _, _ -> }, remove = {},
                    release = { engine.stop(); released = true }, fail = { fail(it.name) }, pathSatisfied = { false },
                )
                driver.use {
                    driver.pause()
                    now = 300.0
                    calls.clear()
                    QueuePlayer(observed, {}, {}, {
                        driver.time()
                        seekAfterLimitRelease(observed, released)
                    }).play()
                }
                assertTrue(released)
                if (id.startsWith("live:")) {
                    assertEquals(listOf("default", "prepare"), calls)
                    assertEquals(0L, engine.currentPosition)
                } else {
                    assertEquals(listOf("prepare"), calls)
                    assertEquals(42_000L, engine.currentPosition)
                }
            }
        } finally { engine.release() }
    }

    @Test fun pauseLimitStopsTheRealPlayerAndPlayKeepsTheTrackPosition() {
        val engine = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        var now = 0.0
        val pending = mutableSetOf<Runnable>()
        val driver = LimitsDriver(
            now = { now },
            post = { task, _ -> pending.add(task) },
            remove = { pending.remove(it) },
            release = { engine.stop() },
            fail = { fail(it.name) },
            pathSatisfied = { false },
        )
        try {
            engine.setMediaSource(SilenceMediaSource.Factory().setDurationUs(120_000_000).createMediaSource())
            engine.seekTo(42_000)
            engine.prepare()
            assertTrue(relayActive(engine))
            val item = engine.currentMediaItem
            val position = engine.currentPosition
            driver.pause()
            now = 300.0
            driver.time()
            assertEquals(Player.STATE_IDLE, engine.playbackState)
            assertEquals(item, engine.currentMediaItem)
            assertEquals(position, engine.currentPosition)
            assertFalse(relayActive(engine))
            QueuePlayer(engine, {}, {}, driver::time).play()
            assertTrue(engine.playWhenReady)
            assertNotEquals(Player.STATE_IDLE, engine.playbackState)
            assertEquals(item, engine.currentMediaItem)
            assertEquals(position, engine.currentPosition)
        } finally {
            driver.close()
            engine.release()
        }
        assertTrue(pending.isEmpty())
    }
}
