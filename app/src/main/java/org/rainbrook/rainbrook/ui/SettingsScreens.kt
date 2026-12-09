package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.ValueProbe
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.SettingsRows

@Composable
fun SettingsRoot(listState: LazyListState, onDiagnostics: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.settings)
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            items(SettingsRows.rows) { row ->
                if (row == Page.Diagnostics) ListItem(
                    trailingContent = { Icon(painterResource(R.drawable.chevron_right_default), null) },
                    modifier = Modifier.clickable(onClick = onDiagnostics),
                ) { Text(stringResource(R.string.diagnostics)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnostics)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
                },
            )
            Text(remember { ValueProbe.line() }, Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
