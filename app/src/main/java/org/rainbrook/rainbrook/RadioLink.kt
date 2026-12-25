package org.rainbrook.rainbrook

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.Player
import org.rainbrook.rainbrook.player.isStationItem
import uniffi.musicindex_ffi.PlaybackState

/** The actions of the links `rainbrook://play` and `rainbrook://stop` (Rainbrook ADR 0029 Decision 3). */
internal enum class RadioLink {
    PLAY, STOP;

    companion object {
        fun parse(uri: Uri): RadioLink? {
            if (!uri.scheme.equals("rainbrook", ignoreCase = true) || uri.encodedQuery != null ||
                uri.encodedFragment != null || uri.encodedPath !in listOf("", "/")) return null
            // The authority is equal to the host only with no user, password and port.
            val host = uri.encodedAuthority ?: return null
            return entries.find { it.name.equals(host, ignoreCase = true) }
        }
    }
}

/** Keeps the action of a link until the media controller connects, then runs it one time. */
internal class RadioLinkRunner(
    private val player: () -> Player?,
    private val extras: () -> Bundle?,
    private val selected: () -> String?,
    private val mainPlay: () -> Unit,
    private val playStation: (String) -> Unit,
    private val cancelPlay: () -> Unit,
    private val openLive: () -> Unit,
) {
    private var waiting: RadioLink? = null

    /** A restored activity and a start from the list of recent apps have an old intent. */
    fun read(intent: Intent, restored: Boolean) {
        if (restored || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 ||
            intent.action != Intent.ACTION_VIEW) return
        waiting = intent.data?.let(RadioLink::parse) ?: return
    }

    fun run() {
        val player = player() ?: return
        val action = waiting ?: return
        waiting = null
        when (action) {
            RadioLink.PLAY -> play(player)
            RadioLink.STOP -> {
                cancelPlay()
                // Stop alone keeps the play request of a queue item.
                player.pause()
                player.stop()
            }
        }
    }

    private fun play(player: Player) {
        val id = selected() ?: return openLive()
        val item = player.currentMediaItem
        if (!isStationItem(item) || item?.mediaId != id) return playStation(id)
        val state = playbackState(player, extras())
        if (state != PlaybackState.Playing && state != PlaybackState.Connecting) mainPlay()
    }
}
