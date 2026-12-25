package org.rainbrook.rainbrook

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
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

/**
 * Receives a Play or Stop link, gives its action to the app in memory and closes.
 *
 * Android can start a task again with its first intent, for example after an update of the app. A Play link there would
 * start the station again with no action of the user, so it must not start [MainActivity].
 */
class RadioLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent.takeIf { it.action == Intent.ACTION_VIEW }?.data?.let(RadioLink::parse)
        if (action != null) (application as RainbrookApplication).radioLink.value = action
        startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}

/** Runs the action of a link one time, after the media controller connects. */
internal class RadioLinkRunner(
    private val waiting: () -> MutableStateFlow<RadioLink?>,
    private val player: () -> Player?,
    private val extras: () -> Bundle?,
    private val selected: () -> String?,
    private val mainPlay: () -> Unit,
    private val playStation: (String) -> Unit,
    private val cancelPlay: () -> Unit,
    private val openLive: () -> Unit,
) {
    fun run() {
        val player = player() ?: return
        val action = waiting().getAndUpdate { null } ?: return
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
