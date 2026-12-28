package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.push.PushCenter
import org.rainbrook.rainbrook.push.PushPermission
import org.rainbrook.rainbrook.push.PushState
import uniffi.musicindex_ffi.PushBell
import uniffi.musicindex_ffi.pushBellRemoveLabel

@Composable
internal fun NotificationsScreen(center: PushCenter, permission: PushPermission?, onBack: () -> Unit,
    onBellOff: (String) -> Unit) {
    val state by center.state.collectAsState()
    NotificationsScreen(state, onBack, onStations = { on ->
        permission?.change(on, state.hasPushService) { center.setStations(on) }
    }, onArtists = { on ->
        permission?.change(on, state.hasPushService) { center.setArtists(on) }
    }, onRemove = { bell ->
        permission?.change(false, state.hasPushService) {
            if (center.removeBell(bell.feedGuid)) onBellOff(bell.feedGuid)
        }
    })
}

@Composable
internal fun NotificationsScreen(state: PushState, onBack: () -> Unit, onStations: (Boolean) -> Unit,
    onArtists: (Boolean) -> Unit, onRemove: (PushBell) -> Unit) {
    val enabled = state.nodeKnown && state.view.nodeHasPush && state.hasPushService
    val note = when {
        !state.nodeKnown -> null
        !state.view.nodeHasPush -> R.string.notifications_no_node
        !state.hasPushService -> R.string.notifications_no_service
        else -> null
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            PageBar(stringResource(R.string.notifications), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                if (note != null) CardFooter(stringResource(note), Modifier.padding(bottom = 8.dp))
                CardRow(last = false) {
                    SettingsSwitchRow(stringResource(R.string.notifications_stations), state.view.stationsOn,
                        enabled = enabled, onChange = onStations)
                }
                CardRow(first = false) {
                    SettingsSwitchRow(stringResource(R.string.notifications_artists), state.view.artistsOn,
                        enabled = enabled, onChange = onArtists)
                }
                val bells = state.view.bells
                if (bells.isNotEmpty()) {
                    CardHeader(stringResource(R.string.notifications_bells), Modifier.padding(top = 8.dp))
                    bells.forEachIndexed { index, bell ->
                        CardRow(first = index == 0, last = index == bells.lastIndex) {
                            Row(Modifier.cardRowContent(), verticalAlignment = Alignment.CenterVertically) {
                                Text(bell.title, Modifier.weight(1f).padding(end = 8.dp))
                                val name = pushBellRemoveLabel(bell.title, stringResource(R.string.language_tag))
                                TextButton(onClick = { onRemove(bell) },
                                    modifier = Modifier.semantics { contentDescription = name }) {
                                    Text(stringResource(R.string.notifications_remove), Modifier.clearAndSetSemantics {})
                                }
                            }
                        }
                    }
                }
                CardFooter(stringResource(R.string.notifications_footer))
            }
        }
    }
}
