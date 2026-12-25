@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.TransportSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueuePlayerTest {
    private class Source {
        var item: MediaItem = MediaItem.Builder().setMediaId("queue:one").build()
        var state = Player.STATE_READY
        var live = false
        var position = 0L
        var duration = C.TIME_UNSET
        val calls = mutableListOf<String>()
        val listeners = mutableListOf<Player.Listener>()
        var commands: Player.Commands = Player.Commands.Builder().addAll(Player.COMMAND_PLAY_PAUSE,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_STOP, Player.COMMAND_PREPARE).build()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> item
                "getPlaybackState" -> state
                "getCurrentPosition" -> position
                "getDuration" -> duration
                "seekTo" -> { position = args!![0] as Long; Unit }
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
        LimitsDriver({ now }, { _, _ -> }, {}, { source.player.stop() }, { fail(it.name) }, { false }).use { driver ->
            driver.pause()
            now = 400.0
            QueuePlayer(source.player, {}, {}, driver::time).play()
            assertEquals(listOf("release", "prepare", "play"), source.calls)
        }
    }

    @Test fun icecastPauseStopsAndPlayPreparesAgain() {
        val source = Source()
        source.item = stationMediaItem(
            uniffi.musicindex_ffi.StationPlay(id = "station", candidates = emptyList(), liveValues = emptyList(),
                trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Station", "en")
        val player = QueuePlayer(source.player, {}, {})
        player.pause()
        player.play()
        player.playWhenReady = false
        assertEquals(listOf("pause", "release", "prepare", "play", "pause", "release"), source.calls)
    }

    /** On 2026-12-24 Play after a failed quality kept the usual quality, because the session prepares the player first. */
    @Test fun playAfterThePrepareOfTheSessionStartsAStoppedPlayer() {
        val source = Source()
        val stopped = mutableListOf<Boolean>()
        val player = QueuePlayer(source.player, {}, {}, reloadStation = { stopped.add(it); false })
        source.state = Player.STATE_IDLE
        Util.handlePlayButtonAction(player)
        source.state = Player.STATE_READY
        player.pause()
        player.play()
        source.state = Player.STATE_IDLE
        player.play()
        player.pause()
        player.play()
        assertEquals(listOf(true, false, true, false), stopped)
    }

    @Test fun trackAndHlsPauseKeepTheirItemsReady() {
        val source = Source()
        val player = QueuePlayer(source.player, {}, {})
        player.pause()
        source.item = stationMediaItem(
            uniffi.musicindex_ffi.StationPlay(id = "station", candidates = emptyList(), liveValues = emptyList(),
                trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Station", "en")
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

    @Test fun theIndexGroupGivesTheTransportSource() {
        val source = Source()
        source.item = queueMediaItem(item(MediumGroup.PODCAST))
        assertEquals(TransportSource.EPISODE, transportSource(source.player))
        source.item = queueMediaItem(item(MediumGroup.MUSIC))
        assertEquals(TransportSource.TRACK, transportSource(source.player))
    }

    @Test fun aPrivateItemUsesTheMediumOfItsLibraryTrack() {
        val source = Source()
        source.item = queueMediaItem(item(privateTrack.group).copy(feedGuid = privateTrack.feedGuid))
        assertEquals(TransportSource.EPISODE, transportSource(source.player) { _, _ -> null })
        assertEquals(TransportSource.TRACK, transportSource(source.player) { feedGuid, trackGuid ->
            assertEquals(privateTrack.feedGuid, feedGuid)
            assertEquals(privateTrack.trackGuid, trackGuid)
            privateTrack
        })
    }

    @Test fun theSessionExposesTheCommandsOfTheSource() {
        val source = Source()
        val player = QueuePlayer(source.player, {}, {})
        val skips = listOf(Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD)
        val trackControls = listOf(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        source.commands = source.commands.buildUpon().addAll(*(skips + trackControls).toIntArray()).build()
        source.item = queueMediaItem(item(MediumGroup.PODCAST))
        assertTrue(skips.all(player::isCommandAvailable))
        assertFalse(trackControls.any(player::isCommandAvailable))
        source.item = queueMediaItem(item(MediumGroup.MUSIC))
        assertTrue(trackControls.all(player::isCommandAvailable))
        assertFalse(skips.any(player::isCommandAvailable))
        assertTrue(player.isCommandAvailable(Player.COMMAND_STOP))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        source.item = queueMediaItem(item(MediumGroup.PODCAST))
        source.commands = source.commands.buildUpon().remove(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM).build()
        assertFalse(skips.any(player::isCommandAvailable))
        source.item = queueMediaItem(item(MediumGroup.MUSIC))
        assertTrue(trackControls.all(player::isCommandAvailable))
    }

    @Test fun episodeSkipsStayInsideTheItem() {
        val source = Source()
        source.item = queueMediaItem(item(MediumGroup.PODCAST))
        val player = QueuePlayer(source.player, {}, {})
        assertEquals(15_000L, player.seekBackIncrement)
        assertEquals(30_000L, player.seekForwardIncrement)
        source.duration = 25_000
        source.position = 10_000
        player.seekForward()
        assertEquals(25_000L, source.position)
        source.position = 10_000
        player.seekBack()
        assertEquals(0L, source.position)
        source.duration = 90_000
        source.position = 60_000
        player.seekBack()
        assertEquals(45_000L, source.position)
        source.duration = C.TIME_UNSET
        player.seekForward()
        assertEquals(75_000L, source.position)
    }

    @Test fun aChangeOfMediumPublishesCommandsOneTimeWithTheSameItem() {
        val source = Source()
        val item = queueMediaItem(item(privateTrack.group).copy(feedGuid = privateTrack.feedGuid))
        source.item = item
        var track: LibraryTrack? = null
        val player = QueuePlayer(source.player, {}, {}, libraryTrack = { _, _ -> track })
        val changes = mutableListOf<Player.Commands>()
        var events = 0
        player.addListener(object : Player.Listener {
            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                changes.add(availableCommands)
            }

            override fun onEvents(player: Player, observed: Player.Events) {
                if (observed.contains(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)) events++
            }
        })

        track = privateTrack
        player.refreshCommands()
        player.refreshCommands()
        source.listeners.single().onEvents(source.player, Player.Events(FlagSet.Builder().build()))

        assertSame(item, player.currentMediaItem)
        assertTrue(changes.single().contains(Player.COMMAND_SEEK_TO_NEXT))
        assertFalse(changes.single().contains(Player.COMMAND_SEEK_FORWARD))
        assertEquals(1, events)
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

    /**
     * On 2026-12-25 Next of the app did nothing in the release build. R8 changed the method names that the listener
     * compared, so the activity got the commands of the source player.
     */
    @Test fun theListenerDeclaresEachCallbackAndComparesNoMethodName() {
        val source = Source()
        QueuePlayer(source.player, {}, {}).addListener(object : Player.Listener {})
        val wrapper = source.listeners.single()
        val field = wrapper.javaClass.declaredFields.single { Player.Listener::class.java.isAssignableFrom(it.type) }
        field.isAccessible = true
        val type = requireNotNull(field.get(wrapper)).javaClass
        assertFalse("R8 changes the method names in the release build. Do not use a Proxy that compares names. " +
            "Write the callback in QueueListener.", Proxy.isProxyClass(type))
        for (method in Player.Listener::class.java.methods) {
            assertEquals("QueueListener must forward ${method.name}.", type,
                type.getMethod(method.name, *method.parameterTypes).declaringClass)
        }
    }

    private fun item(group: MediumGroup) = QueueItem(group = group, id = "one", feedGuid = "feed", trackGuid = "track", title = "Item",
        artist = null, imageUrl = null, audioUrl = "https://example.com/audio.mp3", candidates = emptyList(),
            durationSeconds = null, isExplicit = false, versions = emptyList())

    private val privateTrack = LibraryTrack(
        group = MediumGroup.MUSIC,
        feedGuid = "private:00000000-0000-0000-0000-000000000003",
        trackGuid = "track",
        title = "Item",
        artist = "",
        artistInputs = null,
        releaseTitle = "Feed",
        typeWord = "",
        releaseKind = null,
        trackCount = null,
        source = null,
        medium = "music",
        podcastGuid = null,
        valueBlocks = null,
        releaseDate = null,
        artworkUrl = null,
        durationSeconds = null,
        audioUrl = "https://example.com/audio.mp3",
        candidates = emptyList(),
        match = null,
        itemGuid = null,
        channelValueBlocks = null,
        pubDate = null,
        isExplicit = false,
        versions = emptyList(),
    )
}
