@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.boost.EpisodePlaySongs
import org.rainbrook.rainbrook.boost.EpisodeSongList
import org.rainbrook.rainbrook.boost.episodeBatch
import org.rainbrook.rainbrook.boost.knownEpisodeOptions
import kotlinx.coroutines.flow.flowOf
import org.rainbrook.rainbrook.boost.episodeValue
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.queueMediaItem
import android.os.Looper
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.*

/** Rainbrook ADR 0035 §The songs of an episode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EpisodeSongServiceTest {
    private fun item(id: String, group: MediumGroup) = QueueItem(group = group, id = id, feedGuid = "feed",
        trackGuid = id, title = "Episode $id", artist = "Hosts", imageUrl = null,
        audioUrl = "android.resource://org.musicindex.rainbrook/${R.raw.chime}", candidates = emptyList(),
        durationSeconds = null, isExplicit = false, versions = emptyList())

    private fun TestScope.songs() = requireNotNull(EpisodePlaySongs.create<String>(
        "https://node.example", episodeValue(), "play", this, StandardTestDispatcher(testScheduler),
        MutableStateFlow("en"),
        { _, _, _ -> episodeBatch() },
        io = StandardTestDispatcher(testScheduler), options = flowOf(knownEpisodeOptions())))

    private class Changes : Player.Listener {
        var transitions = 0
        var jumps = 0
        var metadata = 0
        var commands = 0
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { transitions++ }
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) { jumps++ }
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) { metadata++ }
        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) { commands++ }
    }

    // The player sends its events after the current message of the main looper.
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun ExoPlayer.seekToAndIdle(position: Long) {
        seekTo(position)
        idle()
    }

    @Test fun theSongShowsAndPreviousAndNextGoToTheSongs() = runTest {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val episode = item("one", MediumGroup.PODCAST)
        val next = item("two", MediumGroup.MUSIC)
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(episode, next), 0u, "Playlist"))
        val songs = songs()
        songs.start {}
        testScheduler.runCurrent()

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaSession>(service.get(), "session")
            val player = session.player
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            // The item is not prepared, so its duration stays unknown.
            player.setMediaItems(listOf(queueMediaItem(episode)), true)
            idle()
            val playing = requireNotNull(PlaybackCenter.playingSources.value).play
            PlaybackCenter.plays.update(OnDemandEvent.Start("one", "visit", null, 0.0))
            val uri = engine.currentMediaItem?.localConfiguration?.uri
            val changes = Changes()
            player.addListener(changes)

            // The songs come before the first song, so only the value for the controls changes.
            assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
            service.get().holdEpisodeSongs("one", songs)
            idle()
            assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
            assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_BACK))
            assertTrue(changes.commands > 0)
            assertEquals("Episode one", player.mediaMetadata.title)
            assertEquals(0, changes.transitions)
            assertEquals(0, changes.jumps)

            engine.seekToAndIdle(12_000)
            assertEquals("First", player.mediaMetadata.title)
            assertEquals("Band", player.mediaMetadata.artist)
            val written = changes.metadata
            engine.seekToAndIdle(13_000)
            assertEquals(written, changes.metadata)
            assertEquals(0, changes.transitions)
            assertEquals(2, changes.jumps)
            assertEquals("queue:one", engine.currentMediaItem?.mediaId)
            assertEquals(uri, engine.currentMediaItem?.localConfiguration?.uri)
            assertEquals("visit", PlaybackCenter.plays.view().current?.playId)
            assertSame(playing, PlaybackCenter.playingSources.value?.play)

            player.seekToNext()

            idle()
            assertEquals(30_000L, engine.currentPosition)
            assertEquals("Second", player.mediaMetadata.title)
            engine.seekToAndIdle(25_000)
            assertEquals("Episode one", player.mediaMetadata.title)
            engine.seekToAndIdle(34_000)
            player.seekToPrevious()
            idle()
            assertEquals(30_000L, engine.currentPosition)
            player.seekToPrevious()
            idle()
            assertEquals(10_000L, engine.currentPosition)
            player.seekToPrevious()
            idle()
            assertEquals(0L, engine.currentPosition)
            assertEquals("one", PlaybackCenter.queue.value.current?.id)

            // A stop and a new start of the same item keep the songs.
            player.pause()
            player.stop()
            player.setMediaItems(listOf(queueMediaItem(episode)), true)
            idle()
            engine.seekToAndIdle(12_000)
            assertEquals("First", player.mediaMetadata.title)
            assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))

            // Next in the last song starts the next queue item, and a different item removes the songs.
            engine.seekToAndIdle(32_000)
            player.seekToNext()
            idle()
            assertEquals("queue:two", player.currentMediaItem?.mediaId)
            assertEquals("Episode two", player.mediaMetadata.title)
            assertNull(ReflectionHelpers.getField<Any?>(service.get(), "episodeSongs"))
        } finally {
            service.destroy()
            songs.close()
        }
    }

    @Test fun theSongListOfTheScreensChangesOnlyWithAValue() = runTest {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val labels = RuntimeEnvironment.getApplication() as RainbrookApplication
        val episode = item("one", MediumGroup.PODCAST)
        val next = item("two", MediumGroup.MUSIC)
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(episode, next), 0u, "Playlist"))
        val songs = songs()
        songs.start {}
        testScheduler.runCurrent()

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaSession>(service.get(), "session")
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            session.player.setMediaItems(listOf(queueMediaItem(episode)), true)
            idle()
            service.get().holdEpisodeSongs("one", songs)
            idle()
            val before = PlaybackCenter.episodeSongs.value
            assertEquals(listOf("First", "Second"), before.rows.map { it.title })
            assertEquals("Songs", before.title)
            assertEquals("Songs", before.buttonText)
            assertNull(before.currentIndex)
            assertFalse(before.showingSong)

            engine.seekToAndIdle(32_000)
            val second = PlaybackCenter.episodeSongs.value
            assertEquals("Song 2 of 2", second.buttonText)
            assertEquals(1, second.currentIndex)
            assertTrue(second.showingSong)

            engine.seekToAndIdle(33_000)
            assertSame(second, PlaybackCenter.episodeSongs.value)

            engine.seekToAndIdle(25_000)
            val between = PlaybackCenter.episodeSongs.value
            assertEquals(0, between.currentIndex)
            assertFalse(between.showingSong)

            // A row of the sheet goes to the start of its song, which is then the current song.
            engine.seekToAndIdle((second.rows[0].start * 1000).toLong())
            assertEquals(0, PlaybackCenter.episodeSongs.value.currentIndex)

            labels.labelLanguage.update("fr")
            idle()
            assertEquals(songs.songList(10.0, null, "fr").copy(showingSong = true), PlaybackCenter.episodeSongs.value)
            assertNotEquals("Songs", PlaybackCenter.episodeSongs.value.title)

            session.player.setMediaItems(listOf(queueMediaItem(next)), true)
            idle()
            service.get().holdEpisodeSongs("one", songs)
            idle()
            assertEquals(EpisodeSongList(), PlaybackCenter.episodeSongs.value)
        } finally {
            labels.labelLanguage.update("en")
            service.destroy()
            songs.close()
        }
    }
}
