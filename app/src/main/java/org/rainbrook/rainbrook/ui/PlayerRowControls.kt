package org.rainbrook.rainbrook.ui

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.TrackRowPlace
import uniffi.musicindex_ffi.playerItemTap

/**
 * The route control of the player row (Rainbrook ADR 0048 item 39). It opens the output switcher of the system, the
 * Android function for the iPhone route picker. Before Android 11 the call opens no switcher on a phone, so the
 * control does not show there.
 */
@Composable
internal fun AudioOutputButton() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val context = LocalContext.current
    AccentIconButton(onClick = { SystemOutputSwitcherDialogController.showDialog(context) },
        modifier = Modifier.size(48.dp).testTag("audioOutputButton")) {
        Icon(painterResource(R.drawable.media_output_default), stringResource(R.string.audio_output))
    }
}

/**
 * The Library state control of the player row (Rainbrook ADR 0048 items 39 and 51). With no song, it shows the state
 * Not in Library with no tap, as the iPhone does. A tap opens a menu in each state (musicindex ADR 0126 R-LIBRARY-6).
 * The crate gives the tap and the entries. [title] is the shown title of the song.
 */
@Composable
internal fun PlayerLibraryState(item: LibraryItem.Track?, title: String, block: PlayBlock? = null) {
    val control = rememberRowState(item, ::playerItemTap)
    val state = control.state
    if (item == null || state == null || control.model == null) {
        LibraryStateIcon(LibraryItemState.NotInLibrary, null)
        return
    }
    val controls = trackRowControls(item, playable = true, title = title, place = TrackRowPlace.PLAYER, control = control,
        playBlock = block)
    Box {
        LibraryStateIcon(state, control.click, playerItemTap(state))
        TrackActionMenu(control.menu, { control.menu = false }, controls.actions, controls.privateItem, controls.run)
    }
}
