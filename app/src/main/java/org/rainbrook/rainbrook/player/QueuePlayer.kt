@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.MimeTypes
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import uniffi.musicindex_ffi.PreviousNext
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.transportPreviousNext

class QueuePlayer(
    private val sourcePlayer: Player,
    private val next: () -> Unit,
    private val previous: () -> Unit,
    private val beforePlay: () -> Unit = {},
    private val reloadStation: () -> Boolean = { false },
    private val cancelStationReload: () -> Unit = {},
) : ForwardingPlayer(sourcePlayer) {
    private val listeners = mutableMapOf<Player.Listener, Player.Listener>()

    override fun addListener(listener: Player.Listener) {
        if (listeners.containsKey(listener)) return
        // Kotlin interface delegation ("by listener") does not forward the Java default methods of Player.Listener.
        // A proxy forwards each callback, and only replaces the available commands.
        var commands = availableCommands
        val forwarding = Proxy.newProxyInstance(Player.Listener::class.java.classLoader,
            arrayOf(Player.Listener::class.java)) { proxy, method, args ->
            when (method.name) {
                "onAvailableCommandsChanged" -> Unit
                "onEvents" -> {
                    val events = args!![1] as Player.Events
                    val current = this@QueuePlayer.availableCommands
                    val flags = FlagSet.Builder()
                    for (index in 0 until events.size()) flags.add(events.get(index))
                    if (current != commands) {
                        commands = current
                        listener.onAvailableCommandsChanged(current)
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
        listeners[listener] = forwarding
        super.addListener(forwarding)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)?.let { super.removeListener(it) }
    }

    override fun play() {
        beforePlay()
        if (!reloadStation()) {
            if (playbackState == Player.STATE_IDLE && currentMediaItem != null) prepare()
            super.play()
        }
    }

    override fun pause() {
        cancelStationReload()
        val item = currentMediaItem
        if (isStationItem(item) && transportSource(sourcePlayer) == TransportSource.ICECAST_STATION &&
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
        val builder = super.getAvailableCommands().buildUpon()
        if (transportPreviousNext(transportSource(sourcePlayer)) == PreviousNext.QUEUE_TRACKS) {
            builder.addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        } else {
            builder.removeAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        }
        return builder.build()
    }
    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
    override fun seekToNext() = next()
    override fun seekToNextMediaItem() = next()
    override fun seekToPrevious() = previous()
    override fun seekToPreviousMediaItem() = previous()
}

