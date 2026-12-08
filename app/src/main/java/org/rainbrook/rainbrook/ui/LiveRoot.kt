package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.Station

@Composable
fun LiveRoot(station: Station, listState: LazyListState, onStation: (Station) -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.destination_live, onSettings)
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            item { Text(stringResource(R.string.stations), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium) }
            items(Station.all, key = { it.id }) { item ->
                ListItem(
                    trailingContent = { RadioButton(selected = item == station, onClick = null) },
                    modifier = Modifier.selectable(selected = item == station, role = Role.RadioButton, onClick = { onStation(item) }),
                ) { Text(item.name) }
            }
        }
    }
}
