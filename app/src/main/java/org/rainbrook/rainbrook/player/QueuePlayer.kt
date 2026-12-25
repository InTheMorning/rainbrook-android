@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.MimeTypes
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.LockCommand
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.skipBackwardSeconds
import uniffi.musicindex_ffi.skipForwardSeconds
import uniffi.musicindex_ffi.transportLockCommands

class QueuePlayer(
    private val sourcePlayer: Player,
    private val next: () -> Unit,
    private val previous: () -> Unit,
    private val beforePlay: () -> Unit = {},
    /** Loads the station again when that is necessary. The argument tells if this Play starts a stopped player. */
    private val reloadStation: (Boolean) -> Boolean = { false },
    private val cancelStationReload: () -> Unit = {},
    private val targetDuration: () -> Double = { 0.0 },
    private val libraryTrack: (String, String) -> LibraryTrack? = PlaybackCenter::libraryTrack,
) : ForwardingPlayer(sourcePlayer) {
    private class Registration(
        val forwarding: Player.Listener,
        val publishCommands: (Player.Commands) -> Boolean,
    )

    private val listeners = mutableMapOf<Player.Listener, Registration>()

    /** The media session calls [prepare] before [play], so [play] cannot find the stopped state in the player. */
    private var preparedFromStop = false

    internal fun source(): TransportSource = transportSource(sourcePlayer, libraryTrack)

    override fun addListener(listener: Player.Listener) {
        if (listeners.containsKey(listener)) return
        // Kotlin interface delegation ("by listener") does not forward the Java default methods of Player.Listener.
        // A proxy forwards each callback, and only replaces the available commands.
        var commands = availableCommands
        fun publishCommands(current: Player.Commands): Boolean {
            if (current == commands) return false
            commands = current
            listener.onAvailableCommandsChanged(current)
            return true
        }
        val forwarding = Proxy.newProxyInstance(Player.Listener::class.java.classLoader,
            arrayOf(Player.Listener::class.java)) { proxy, method, args ->
            when (method.name) {
                "onAvailableCommandsChanged" -> Unit
                "onEvents" -> {
                    val events = args!![1] as Player.Events
                    val current = this@QueuePlayer.availableCommands
                    val flags = FlagSet.Builder()
                    for (index in 0 until events.size()) {
                        val event = events.get(index)
                        if (event != Player.EVENT_AVAILABLE_COMMANDS_CHANGED) flags.add(event)
                    }
                    if (publishCommands(current)) {
                        flags.add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
                    }
                    listener.onEvents(this@QueuePlayer, Player.Events(flags.build()))
                }
                "equals" -> proxy === args!![0]
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "QueuePlayer listener of $listener"
                else -> try {
                    method.invoke(listener, *(args ?: emptyArray()))
                } catch (error: InvocationTargetException) {
                    throw error.targetException
                }
            }
        } as Player.Listener
        listeners[listener] = Registration(forwarding, ::publishCommands)
        super.addListener(forwarding)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)?.let { super.removeListener(it.forwarding) }
    }

    internal fun refreshCommands() {
        val current = availableCommands
        val events = Player.Events(FlagSet.Builder().add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED).build())
        for ((listener, registration) in listeners.toList()) {
            if (listeners[listener] === registration && registration.publishCommands(current)) {
                listener.onEvents(this, events)
            }
        }
    }

    override fun setMediaItems(items: List<MediaItem>, resetPosition: Boolean) {
        val index = if (resetPosition) 0 else currentMediaItemIndex
        stopBeforeUnplayableItem(items.getOrNull(index))
        super.setMediaItems(items, resetPosition)
    }

    override fun setMediaItems(items: List<MediaItem>) = setMediaItems(items, true)

    override fun setMediaItem(item: MediaItem) = setMediaItem(item, true)

    override fun setMediaItem(item: MediaItem, resetPosition: Boolean) =
        setMediaItems(listOf(item), resetPosition)

    override fun setMediaItem(item: MediaItem, startPositionMs: Long) =
        setMediaItems(listOf(item), 0, startPositionMs)

    override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        stopBeforeUnplayableItem(items.getOrNull(startIndex))
        super.setMediaItems(items, startIndex, startPositionMs)
    }

    private fun stopBeforeUnplayableItem(item: MediaItem?) {
        if (item?.isUnplayableQueueItem() != true) return
        super.pause()
        super.stop()
    }

    override fun prepare() {
        if (currentMediaItem?.isUnplayableQueueItem() == true) return
        if (playbackState == Player.STATE_IDLE) preparedFromStop = true
        super.prepare()
    }

    override fun play() {
        if (currentMediaItem?.isUnplayableQueueItem() == true) return
        beforePlay()
        val stopped = preparedFromStop || playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED
        preparedFromStop = false
        if (!reloadStation(stopped)) {
            if (playbackState == Player.STATE_IDLE && currentMediaItem != null) super.prepare()
            super.play()
        }
    }

    override fun pause() {
        cancelStationReload()
        val item = currentMediaItem
        if (isStationItem(item) && source() == TransportSource.ICECAST_STATION &&
            item?.localConfiguration?.mimeType != MimeTypes.APPLICATION_M3U8) {
            super.pause()
            super.stop()
        } else {
            super.pause()
        }
    }

    override fun stop() {
        cancelStationReload()
        if (isStationItem(currentMediaItem)) super.pause()
        super.stop()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) play() else pause()
    }

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        val canSeek = commands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
        val lock = transportLockCommands(source())
        // Next and Previous act on the queue, so a track that loads or failed also has them.
        return commands.buildUpon()
            .setAvailability(Player.COMMAND_SEEK_TO_NEXT, LockCommand.NEXT_TRACK in lock)
            .setAvailability(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, LockCommand.NEXT_TRACK in lock)
            .setAvailability(Player.COMMAND_SEEK_TO_PREVIOUS, LockCommand.PREVIOUS_TRACK in lock)
            .setAvailability(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, LockCommand.PREVIOUS_TRACK in lock)
            .setAvailability(Player.COMMAND_SEEK_BACK, canSeek && LockCommand.SKIP_BACKWARD in lock)
            .setAvailability(Player.COMMAND_SEEK_FORWARD, canSeek && LockCommand.SKIP_FORWARD in lock)
            .build()
    }

    private fun Player.Commands.Builder.setAvailability(command: Int, allowed: Boolean): Player.Commands.Builder =
        if (allowed) add(command) else remove(command)

    override fun getSeekBackIncrement(): Long = (skipBackwardSeconds() * 1000).toLong()
    override fun getSeekForwardIncrement(): Long = (skipForwardSeconds() * 1000).toLong()

    override fun seekBack() {
        if (!isCommandAvailable(Player.COMMAND_SEEK_BACK)) return
        if (source() == TransportSource.HLS_STATION) {
            hlsWindow(sourcePlayer, targetDuration())?.use { window ->
                seekTo((window.backPosition(currentPosition / 1000.0) * 1000).toLong())
            }
        } else {
            seekTo((currentPosition - seekBackIncrement).coerceAtLeast(0))
        }
    }

    override fun seekForward() {
        if (!isCommandAvailable(Player.COMMAND_SEEK_FORWARD)) return
        val position = currentPosition + seekForwardIncrement
        val end = duration
        seekTo(if (end == C.TIME_UNSET) position else position.coerceAtMost(end))
    }

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
    override fun seekToNext() = next()
    override fun seekToNextMediaItem() = next()
    override fun seekToPrevious() = previous()
    override fun seekToPreviousMediaItem() = previous()
}

