package org.rainbrook.rainbrook.ui

import java.net.URI
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

@Composable
fun LiveRoot(model: StationsModel, listState: LazyListState, onStation: (StationRow) -> Unit,
    onEditor: (String?) -> Unit, onDeleted: (StationDeletion) -> Unit) {
    val stations by model.views.collectAsState()
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(model) { model.open() }
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.destination_live)
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            item { Text(stringResource(R.string.stations), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium) }
            items(stations.rows, key = { it.id }) { item ->
                var menu by remember { mutableStateOf(false) }
                val selected = item.id == stations.selected
                ListItem(
                    supportingContent = {
                        when (val state = item.state) {
                            StationState.OffAir -> Text(stringResource(R.string.off_air))
                            is StationState.Failed -> Text(state.text)
                            else -> if (item.kind == StationKind.Typed) {
                                Text(runCatching { URI(item.streams.first()).host }.getOrNull().orEmpty())
                            }
                        }
                    },
                    leadingContent = if (item.kind is StationKind.Feed) ({
                        TrackArtwork(item.imageUrl?.let { Cover(it, CoverSource.Index) }, CoverUse.Page, size = 48.dp)
                    }) else null,
                    trailingContent = {
                        Row {
                            RadioButton(selected = selected, onClick = null)
                            Box {
                                IconButton(onClick = { menu = true }) {
                                    Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more))
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    if (item.kind == StationKind.Typed) DropdownMenuItem(
                                        text = { Text(stringResource(R.string.edit_station_action)) },
                                        onClick = { menu = false; onEditor(item.id) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.delete_station)) }, onClick = {
                                        menu = false
                                        model.send(StationEvent.Delete(item.id), onError = { error = it }) { result ->
                                            result.deletion?.let(onDeleted)
                                        }
                                    })
                                }
                            }
                        }
                    },
                    modifier = Modifier.selectable(selected = selected, enabled = item.canPlay,
                        role = Role.RadioButton, onClick = { onStation(item) }),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.showsLiveDot) {
                            val color = EntityColors.live(isSystemInDarkTheme())
                            Canvas(Modifier.padding(top = 6.dp).size(EntityColors.dotSize.dp)) { drawCircle(color) }
                        }
                        Text(item.name)
                    }
                }
            }
            item {
                ListItem(leadingContent = { Icon(painterResource(R.drawable.add_default), null) },
                    modifier = Modifier.clickable { onEditor(null) }) { Text(stringResource(R.string.add_station)) }
            }
            error?.let { text -> item {
                Text(text, Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error)
            } }
        }
    }
}
