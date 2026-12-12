package org.rainbrook.rainbrook.ui

import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import org.rainbrook.rainbrook.player.PlaybackCenter
import uniffi.musicindex_ffi.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.ValueProbe
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.SettingsRows
import org.rainbrook.rainbrook.search.SavedFilterEditor
import org.rainbrook.rainbrook.search.savedFilterRowValue

@Composable
fun SettingsRoot(
    listState: LazyListState,
    savedFilterText: String,
    onPlayback: () -> Unit,
    onSavedFilter: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.settings)
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            items(SettingsRows.rows) { row ->
                if (row == Page.Playback) ListItem(
                    trailingContent = { Icon(painterResource(R.drawable.chevron_right_default), null) },
                    modifier = Modifier.clickable(onClick = onPlayback),
                ) { Text(stringResource(R.string.playback)) }
                if (row == Page.SavedFilter) ListItem(
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                savedFilterRowValue(savedFilterText) ?: stringResource(R.string.saved_filter_off),
                                modifier = Modifier.widthIn(max = 180.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(painterResource(R.drawable.chevron_right_default), null)
                        }
                    },
                    modifier = Modifier.clickable(onClick = onSavedFilter),
                ) { Text(stringResource(R.string.saved_filter)) }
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
fun DiagnosticsScreen(onBack: () -> Unit, onPlaybackLog: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnostics)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
                },
            )
            Text(remember { ValueProbe.line() }, Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
            ListItem(trailingContent = { Icon(painterResource(R.drawable.chevron_right_default), null) },
                modifier = Modifier.clickable(onClick = onPlaybackLog)) { Text(stringResource(R.string.playback_log)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedFilterScreen(editor: SavedFilterEditor, onBack: () -> Unit) {
    val state by editor.state.collectAsState()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    DisposableEffect(editor) { onDispose { editor.save() } }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.saved_filter)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
                },
            )
            OutlinedTextField(
                value = state.text,
                onValueChange = editor::edit,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.saved_filter_example)) },
                isError = state.errors.isNotEmpty(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                // Done closes the keyboard after a save. An error keeps it open for a correction (R-FILTER-2 item 3).
                keyboardActions = KeyboardActions(onDone = {
                    if (editor.save()) {
                        focus.clearFocus()
                        keyboard?.hide()
                    }
                }),
            )
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.errors.forEach { error ->
                    Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                // The warning color with an icon, so the color is not the only sign (musicindex ADR 0068 R-STATUS-1).
                val warningColor = SuiteColors.warning(isSystemInDarkTheme())
                state.warnings.forEach { warning ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            painterResource(R.drawable.warning_default),
                            stringResource(R.string.warning),
                            Modifier.size(20.dp),
                            tint = warningColor,
                        )
                        Text(warning, style = MaterialTheme.typography.bodyMedium, color = warningColor)
                    }
                }
                Text(
                    stringResource(R.string.saved_filter_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val selected by PlaybackCenter.endAction.collectAsState()
    val context = LocalContext.current
    val settings = remember(context) { org.rainbrook.rainbrook.player.QueueSettingsStore(context) }
    var automatic by remember { mutableStateOf(settings.downloadWhatYouAdd()) }
    val downloadLabel = stringResource(R.string.download_what_you_add)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.playback)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            })
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(downloadLabel, Modifier.weight(1f))
                    Switch(modifier = Modifier.semantics { contentDescription = downloadLabel }, checked = automatic, onCheckedChange = { automatic = it; settings.setDownloadWhatYouAdd(it) })
                }
                Text(stringResource(R.string.queue_end_action), style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    QueueEndAction.entries.forEach { action ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected == action, role = Role.RadioButton, onClick = { PlaybackCenter.setEndAction(action) }),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected == action, onClick = null)
                            Text(queueEndActionLabel(action), Modifier.padding(start = 16.dp))
                        }
                    }
                }
                Text(stringResource(R.string.queue_end_help), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackLogScreen(onBack: () -> Unit) {
    val entries by PlaybackCenter.log.collectAsState()
    val text = remember(entries) { PlaybackCenter.logText() }
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.playback_log)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            }, actions = {
                TextButton(enabled = entries.isNotEmpty(), onClick = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }, null))
                }) { Text(stringResource(R.string.share)) }
                TextButton(enabled = entries.isNotEmpty(), onClick = PlaybackCenter::clearLog) {
                    Text(stringResource(R.string.clear))
                }
            })
            if (entries.isEmpty()) Text(stringResource(R.string.no_events), Modifier.padding(16.dp))
            else SelectionContainer(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(text, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
