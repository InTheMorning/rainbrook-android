@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import android.net.Uri
import android.os.Looper
import java.io.File
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.queueMediaItem
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlaybackState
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

    @Test fun anEpisodeEndStartsTheNextItem() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val episode = playableItem().copy(group = MediumGroup.PODCAST)
        val next = playableItem().copy(id = "next", trackGuid = "next")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(episode, next), 0u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaSession>(service.get(), "session")
            val player = session.player
            player.play()
            assertEquals("queue:first", player.currentMediaItem?.mediaId)
            assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
            assertEquals(2, session.mediaButtonPreferences.size)

            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            val info = ReflectionHelpers.getField<Any>(engine, "playbackInfo")
            val ended = ReflectionHelpers.callInstanceMethod<Any>(info, "copyWithPlaybackState",
                ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, Player.STATE_ENDED))
            ReflectionHelpers.setField(engine, "playbackInfo", ended)
            ReflectionHelpers.getField<Player.Listener>(service.get(), "listener").onPlaybackStateChanged(Player.STATE_ENDED)
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals("queue:next", player.currentMediaItem?.mediaId)
            assertEquals("next", PlaybackCenter.queue.value.current?.id)
            assertTrue(player.playWhenReady)
            assertTrue(session.mediaButtonPreferences.isEmpty())
        } finally {
            service.destroy()
        }
    }

    @Test fun anUnplayableItemStopsPlaybackAndKeepsTheFailureState() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val first = playableItem()
        val url = "https://example.com/unplayable"
        val unplayable = first.copy(id = "unplayable", audioUrl = url, candidates = listOf(
            MediaCandidate(MediaCandidateKind.ENCLOSURE, "video/unsupported", listOf(url)),
        ))
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, unplayable), 0u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaSession>(service.get(), "session")
            val player = session.player
            fun checkFailure() {
                assertEquals("queue:unplayable", player.currentMediaItem?.mediaId)
                assertEquals(Uri.EMPTY, player.currentMediaItem?.localConfiguration?.uri)
                assertEquals(Uri.EMPTY, player.currentMediaItem?.requestMetadata?.mediaUri)
                assertEquals(Player.STATE_IDLE, player.playbackState)
                assertFalse(player.playWhenReady)
                assertNull(player.playerError)
                val extras = session.sessionExtras
                val code = extras.getString(PlaybackService.LOAD_ERROR)
                assertEquals(PlaybackService.LOAD_ERROR_UNPLAYABLE_ITEM, code)
                assertEquals(PlaybackState.Failed(""), playbackState(player, extras))
                val message = RuntimeEnvironment.getApplication().getString(requireNotNull(playbackLoadErrorResource(code)))
                assertEquals("Rainbrook has no audio that it can play for this item.", message)
            }

            player.play()
            player.seekToNext()
            checkFailure()

            player.setMediaItems(listOf(queueMediaItem(first)), true)
            player.prepare()
            player.play()
            player.setMediaItems(listOf(queueMediaItem(unplayable)), true)
            player.prepare()
            player.play()
            checkFailure()
        } finally {
            service.destroy()
        }
    }

    private fun playableItem() = QueueItem(MediumGroup.MUSIC, "first", "feed", "first", "First track",
        null, null, "android.resource://org.musicindex.rainbrook/${R.raw.chime}", emptyList(), null)
}
