@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.FlagSet
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueuePlayerTest {
    private class Source {
        var item: MediaItem = MediaItem.Builder().setMediaId("queue:one").build()
        var state = Player.STATE_READY
        var live = false
        val calls = mutableListOf<String>()
        val listeners = mutableListOf<Player.Listener>()
        val commands: Player.Commands = Player.Commands.Builder().add(Player.COMMAND_PLAY_PAUSE).build()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> item
                "getPlaybackState" -> state
                "stop" -> { calls.add("release"); state = Player.STATE_IDLE; Unit }
                "prepare" -> { calls.add("prepare"); state = Player.STATE_BUFFERING; Unit }
                "play" -> { calls.add("play"); Unit }
                "pause" -> { calls.add("pause"); Unit }
                "isCurrentMediaItemLive", "isCurrentMediaItemSeekable" -> live
                "getAvailableCommands" -> commands
                "addListener" -> { listeners.add(args!![0] as Player.Listener); Unit }
                "removeListener" -> { listeners.remove(args!![0] as Player.Listener); Unit }
                else -> error(method.name)
            }
        } as Player
    }

    @Test fun beforePlayReleasesAnExpiredPauseBeforePrepareAndPlay() {
        val source = Source()
        var now = 0.0
        LimitsDriver({ now }, { _, _ -> }, {}, { source.player.stop() }, { fail(it) }, { false }).use { driver ->
            driver.pause()
            now = 400.0
            QueuePlayer(source.player, {}, {}, driver::time).play()
            assertEquals(listOf("release", "prepare", "play"), source.calls)
        }
    }

    @Test fun icecastPauseStopsAndPlayPreparesAgain() {
        val source = Source()
        source.item = stationMediaItem(
            uniffi.musicindex_ffi.StationPlay("station", emptyList(), emptyList(), null), "Station")
        val player = QueuePlayer(source.player, {}, {})
        player.pause()
        player.play()
        player.playWhenReady = false
        assertEquals(listOf("pause", "release", "prepare", "play", "pause", "release"), source.calls)
    }

    @Test fun trackAndHlsPauseKeepTheirItemsReady() {
        val source = Source()
        val player = QueuePlayer(source.player, {}, {})
        player.pause()
        source.item = stationMediaItem(
            uniffi.musicindex_ffi.StationPlay("station", emptyList(), emptyList(), null), "Station")
        source.live = true
        player.playWhenReady = false
        assertEquals(listOf("pause", "pause"), source.calls)
        assertEquals(Player.STATE_READY, source.state)
    }

    @Test fun bothNextAndPreviousCommandsReachTheQueue() {
        val source = Source()
        var next = 0
        var previous = 0
        val player = QueuePlayer(source.player, { next++ }, { previous++ })
        for (command in listOf(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) {
            assertTrue(player.availableCommands.contains(command))
            assertTrue(player.isCommandAvailable(command))
        }
        player.seekToNext()
        player.seekToNextMediaItem()
        player.seekToPrevious()
        player.seekToPreviousMediaItem()
        assertEquals(2, next)
        assertEquals(2, previous)
    }

    @Test fun aStationTransitionPublishesTheChangedCommandsToSessionListeners() {
        val source = Source()
        val player = QueuePlayer(source.player, {}, {})
        var commands: Player.Commands? = null
        var changed = false
        val listener = object : Player.Listener {
            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) { commands = availableCommands }
            override fun onEvents(observed: Player, events: Player.Events) {
                assertSame(player, observed)
                changed = events.contains(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
            }
        }
        player.addListener(listener)
        source.item = MediaItem.Builder().setMediaId("station").build()
        source.listeners.single().onEvents(source.player,
            Player.Events(FlagSet.Builder().add(Player.EVENT_MEDIA_ITEM_TRANSITION).build()))
        assertTrue(changed)
        assertEquals(source.commands, commands)
        assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        player.removeListener(listener)
        assertTrue(source.listeners.isEmpty())
    }

    /** On 2026-12-11 the emulator walk showed no state on the screen: the wrapper sent only onEvents. */
    @Test fun eachOtherCallbackReachesTheSessionListener() {
        val source = Source()
        val player = QueuePlayer(source.player, {}, {})
        var state = -1
        var title: CharSequence? = null
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) { state = playbackState }
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) { title = mediaMetadata.title }
        })
        val forwarded = source.listeners.single()
        forwarded.onPlaybackStateChanged(Player.STATE_READY)
        forwarded.onMediaMetadataChanged(MediaMetadata.Builder().setTitle("Space Witch").build())
        assertEquals(Player.STATE_READY, state)
        assertEquals("Space Witch", title)
    }
}
