package org.rainbrook.rainbrook.ui

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.InfoMenuAction
import uniffi.musicindex_ffi.InfoMenuState

/**
 * True when the app shows its own copy confirmation. From Android 13 (API 33) the system shows a standard confirmation,
 * and the Android guide "Copy and paste" tells apps to remove a second one (docs/tasks/walk-fixes-task-001.md §A).
 */
internal fun showsInAppCopyFeedback(sdk: Int): Boolean = sdk <= Build.VERSION_CODES.S_V2

/**
 * The Info button of the player and its menu (Rainbrook ADR 0048 items 39 and 49 to 51). The lib gives the groups,
 * the entries and their sequence. The view only draws them and gives the action of an entry to [onAction].
 */
@Composable
fun PlayerInfoMenu(state: InfoMenuState, onAction: (InfoMenuAction) -> Unit,
    inAppCopyFeedback: Boolean = showsInAppCopyFeedback(Build.VERSION.SDK_INT)) {
    var open by remember { mutableStateOf(false) }
    var copies by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copies) {
        if (copies == 0) return@LaunchedEffect
        copied = true
        delay(2_000)
        copied = false
    }
    val copiedText = stringResource(R.string.copied)
    Box(contentAlignment = Alignment.BottomCenter) {
        IconButton(onClick = { open = true }, enabled = state.active,
            modifier = Modifier.size(48.dp).testTag("infoButton").semantics { if (copied) stateDescription = copiedText }) {
            Icon(painterResource(R.drawable.info_i_default), stringResource(R.string.info))
        }
        // The button state gives the copy result to TalkBack, so the text has no semantics of its own.
        if (copied && inAppCopyFeedback) Text(copiedText, Modifier.offset(y = 18.dp).clearAndSetSemantics { testTag = "copiedLabel" },
            style = MaterialTheme.typography.labelSmall)
        DropdownMenu(expanded = open && state.active, onDismissRequest = { open = false }) {
            state.groups.forEach { group ->
                Text(group.title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                group.entries.forEach { entry ->
                    DropdownMenuItem(text = { Text(entry.label) }, onClick = {
                        open = false
                        if (entry.action is InfoMenuAction.CopyText) copies += 1
                        onAction(entry.action)
                    })
                }
            }
        }
    }
}
