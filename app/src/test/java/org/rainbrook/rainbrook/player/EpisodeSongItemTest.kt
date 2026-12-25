@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.coverSource
import org.rainbrook.rainbrook.mediaButtons
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.EpisodeSongDisplay
import uniffi.musicindex_ffi.LockCommand
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.transportLockCommands

/** Rainbrook ADR 0035 §The songs of an episode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EpisodeSongItemTest {
    private val episode = QueueItem(group = MediumGroup.PODCAST, id = "one", feedGuid = "feed", trackGuid = "track",
        title = "Episode 164", artist = "Hosts", imageUrl = "https://example.com/episode.jpg",
        audioUrl = "https://example.com/episode.mp3", candidates = emptyList(), durationSeconds = null,
        isExplicit = false, versions = emptyList())
    private val song = EpisodeSongDisplay("First", "Band", "https://example.com/song.jpg")

    private fun source(item: androidx.media3.common.MediaItem): TransportSource {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        try {
            player.setMediaItem(item)
            return transportSource(player) { _, _ -> null }
        } finally {
            player.release()
        }
    }

    @Test fun theSongReplacesTheLinesAndTheEpisodeReturns() {
        val item = queueMediaItem(episode)
        val shown = requireNotNull(item.withEpisodeSong(episode, true, song))
        assertEquals("First", shown.mediaMetadata.title)
        assertEquals("Band", shown.mediaMetadata.artist)
        assertEquals("https://example.com/song.jpg", shown.mediaMetadata.artworkUri.toString())
        assertEquals(CoverSource.Index, shown.mediaMetadata.coverSource())
        assertEquals(item.mediaId, shown.mediaId)
        assertEquals(item.localConfiguration, shown.localConfiguration)
        assertEquals(item.requestMetadata, shown.requestMetadata)
        assertEquals("track", shown.queueTrackGuid())
        assertEquals("feed", shown.queueFeedGuid())
        assertNull(shown.withEpisodeSong(episode, true, song.copy()))

        val back = requireNotNull(shown.withEpisodeSong(episode, true, null))
        assertEquals(item.mediaMetadata.title, back.mediaMetadata.title)
        assertEquals(item.mediaMetadata.artist, back.mediaMetadata.artist)
        assertEquals(item.mediaMetadata.artworkUri, back.mediaMetadata.artworkUri)
        assertNull(back.withEpisodeSong(episode, true, null))
    }

    @Test fun aSongWithNoArtistAndNoImageKeepsOnlyTheEpisodeCover() {
        val private = episode.copy(feedGuid = "private:feed")
        for (item in listOf(episode, private)) {
            val base = queueMediaItem(item)
            val shown = requireNotNull(base.withEpisodeSong(item, true, EpisodeSongDisplay("First", null, null)))
            assertEquals("", shown.mediaMetadata.artist.toString())
            assertEquals(base.mediaMetadata.artworkUri, shown.mediaMetadata.artworkUri)
            assertEquals(base.mediaMetadata.coverSource(), shown.mediaMetadata.coverSource())
        }
        // A song image is an address of the index, also in a private episode.
        val shown = requireNotNull(queueMediaItem(private).withEpisodeSong(private, true, song))
        assertEquals(CoverSource.Index, shown.mediaMetadata.coverSource())
    }

    @Test fun theSongsValueGivesNextAndPreviousAndNoSkips() {
        val plain = queueMediaItem(episode)
        assertNull(plain.withEpisodeSong(episode, false, null))
        assertEquals(TransportSource.EPISODE, source(plain))
        assertEquals(listOf(LockCommand.SKIP_BACKWARD, LockCommand.SKIP_FORWARD),
            transportLockCommands(source(plain)).filter { it.name.startsWith("SKIP") })

        val songs = requireNotNull(plain.withEpisodeSong(episode, true, null))
        assertEquals(TransportSource.EPISODE_WITH_SONGS, source(songs))
        val commands = transportLockCommands(source(songs))
        assertTrue(LockCommand.NEXT_TRACK in commands && LockCommand.PREVIOUS_TRACK in commands)
        assertTrue(mediaButtons(RuntimeEnvironment.getApplication(), source(songs)).isEmpty())

        val music = episode.copy(group = MediumGroup.MUSIC)
        assertEquals(TransportSource.TRACK,
            source(requireNotNull(queueMediaItem(music).withEpisodeSong(music, true, null))))

        val engine = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        try {
            engine.setMediaItem(songs)
            val player = QueuePlayer(engine, {}, {}, libraryTrack = { _, _ -> null })
            assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
            assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS))
            assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_BACK))
            assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_FORWARD))
        } finally {
            engine.release()
        }
    }

    @Test fun theInfoMenuTitleStaysTheEpisodeTitle() {
        assertEquals("Episode 164", queueItemTitle("queue:one", episode))
        assertNull(queueItemTitle("station", episode))
        assertNull(queueItemTitle("queue:two", episode))
        assertNull(queueItemTitle(null, null))
    }
}
