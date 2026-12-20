package org.rainbrook.rainbrook

import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueueEndTest {
    @Test fun nextAtQueueEndCuesTheFirstTrackAndPlayStartsIt() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val first = QueueItem(MediumGroup.MUSIC, "first", "feed", "first", "First track",
            null, null, "android.resource://org.musicindex.rainbrook/${R.raw.chime}", emptyList(), null)
        val last = first.copy(id = "last", trackGuid = "last", title = "Last track")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, last), 1u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val player = ReflectionHelpers.getField<MediaSession>(service.get(), "session").player
            assertEquals("queue:last", player.currentMediaItem?.mediaId)
            player.seekTo(59_000)
            player.play()
            player.seekToNext()

            assertEquals("queue:first", player.currentMediaItem?.mediaId)
            assertEquals(0L, player.currentPosition)
            assertEquals(0.0, PlaybackCenter.queue.value.resumeSeconds, 0.0)
            assertFalse(player.playWhenReady)
            assertNotEquals(Player.STATE_IDLE, player.playbackState)

            player.play()
            assertTrue(player.playWhenReady)
            assertEquals(0L, player.currentPosition)
        } finally {
            service.destroy()
        }
    }
}
