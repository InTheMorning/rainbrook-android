package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.cover.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.MainControl
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.relay.ShownTrack

/** A filled circle of 36 dp in a target of 52 dp, in the colors of the player button (ADR 0012 R-LOOK-6 item 3). */
@Composable
fun MainControl(state: PlayerScreenView, onMainAction: () -> Unit) {
    val colors = IconButtonDefaults.filledIconButtonColors()
    val enabled = state.isControlEnabled
    IconButton(onClick = onMainAction, enabled = enabled, modifier = Modifier.size(52.dp)) {
        Box(Modifier.size(36.dp).testTag("mini-control-circle")
            .background(if (enabled) colors.containerColor else colors.disabledContainerColor, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(controlIcon(state.control)), controlLabel(state.control), Modifier.size(22.dp),
                tint = if (enabled) colors.contentColor else colors.disabledContentColor)
        }
    }
}

@Composable
fun MiniPlayer(station: String, state: PlayerScreenView, track: ShownTrack?, onOpen: () -> Unit, onMainAction: () -> Unit, stationSource: Boolean = true, walletConnected: Boolean = false, hasManualTarget: Boolean = false, onBoost: () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.open_player), onClick = onOpen),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrackArtwork(track?.cover, CoverUse.Playback, size = 48.dp, animate = false)
                Column {
                    Text(if (stationSource) track?.title?.takeIf { it.isNotBlank() } ?: station else track?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    track?.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            MiniBoostButton(walletConnected, hasManualTarget, onBoost)
            MainControl(state, onMainAction)
        }
    }
}

@Composable
fun controlLabel(control: MainControl): String = stringResource(when (control) {
    MainControl.PLAY -> R.string.action_play
    MainControl.PAUSE -> R.string.action_pause
    MainControl.STOP -> R.string.action_stop
})

fun controlIcon(control: MainControl): Int = when (control) {
    MainControl.PLAY -> R.drawable.play_arrow_fill1
    MainControl.PAUSE -> R.drawable.pause_fill1
    MainControl.STOP -> R.drawable.stop_fill1
}

/** The boost heart with no fill, no amount and no word, as on the iPhone (ADR 0012 R-LOOK-6 item 2). */
@Composable
fun MiniBoostButton(walletConnected: Boolean, hasManualTarget: Boolean, onBoost: () -> Unit) {
    val label = stringResource(R.string.boost)
    val setUp = stringResource(R.string.boost_set_up_wallet)
    val colors = MaterialTheme.colorScheme
    // With no wallet, the button is active but gray, as the heart of the player.
    IconButton(onClick = onBoost, enabled = boostTapActive(walletConnected, hasManualTarget),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = if (walletConnected) colors.primary else colors.onSurfaceVariant,
            disabledContentColor = colors.onSurface.copy(alpha = 0.38f)),
        modifier = Modifier.size(48.dp).semantics {
            contentDescription = label
            if (!walletConnected) stateDescription = setUp
        }) {
        BoostHeartSymbol(LocalContentColor.current, Modifier.size(32.dp), strokeWidth = 3f)
    }
}
