@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.SilenceMediaSource
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.relayActive
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LimitsPlayerTest {
    @Test fun pauseLimitStopsTheRealPlayerAndPlayKeepsTheTrackPosition() {
        val engine = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        var now = 0.0
        val pending = mutableSetOf<Runnable>()
        val driver = LimitsDriver(
            now = { now },
            post = { task, _ -> pending.add(task) },
            remove = { pending.remove(it) },
            release = { engine.stop() },
            fail = { fail(it) },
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
