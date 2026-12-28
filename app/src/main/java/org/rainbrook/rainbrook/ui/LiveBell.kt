package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.map
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.push.LocalPushPermission
import org.rainbrook.rainbrook.push.LocalPushNotReady
import org.rainbrook.rainbrook.push.PushCenter
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.pushBellLabel

@Composable
internal fun LiveBell(title: String, on: Boolean, offColor: Color, change: (Boolean) -> Unit) {
    val name = pushBellLabel(title, stringResource(R.string.language_tag))
    Box(Modifier.size(48.dp).toggleable(on, role = Role.Switch, onValueChange = change)
        .semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Icon(painterResource(if (on) R.drawable.notifications_fill1 else R.drawable.notifications_default),
            contentDescription = null,
            tint = if (on) MaterialTheme.colorScheme.primary else offColor)
    }
}

@Composable
internal fun LiveFeedBell(center: PushCenter, feedGuid: String, group: MediumGroup, title: String,
    onNoService: () -> Unit, onBellChange: (String, String, (suspend () -> Unit)?) -> Unit,
    offColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val permission = LocalPushPermission.current
    val onNotReady = LocalPushNotReady.current
    val bell = remember(center, feedGuid) { center.state.map { center.bell(feedGuid) } }
    val on by bell.collectAsState(initial = null)
    on?.let { checked ->
        LiveBell(title, checked, offColor) { next ->
            val state = center.state.value
            permission?.change(next, state.hasPushService, onNoService, onNotReady.takeIf { state.needsSetup }) {
                if (center.setBell(feedGuid, next, group, title)) {
                    val putBack: (suspend () -> Unit)? = if (next) {
                        { center.undoBell(feedGuid) }
                    } else null
                    onBellChange(feedGuid, title, putBack)
                }
            }
        }
    }
}
