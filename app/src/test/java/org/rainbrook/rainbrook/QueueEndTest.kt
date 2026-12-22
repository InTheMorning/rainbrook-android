package org.rainbrook.rainbrook

import android.os.Looper
import java.io.File
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueueEndTest {
    @Test fun libraryTracksStayAvailableAfterTheMainActivityEnds() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        val fixture = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes()
        LibraryFiles(app.filesDir).saveLibrary(fixture)
        val activity = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val deadline = System.nanoTime() + 10_000_000_000L
            while (app.libraryContent.views.value.allTracks.isEmpty() && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.yield()
            }
            assertTrue(app.libraryContent.views.value.allTracks.isNotEmpty())
            assertEquals(app.libraryContent.views.value.allTracks, PlaybackCenter.libraryTracks())
        } finally {
            activity.destroy()
        }
        assertEquals(app.libraryContent.views.value.allTracks, PlaybackCenter.libraryTracks())
    }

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
