package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.station.StationErrorSaver
import uniffi.musicindex_ffi.stationErrorText
import uniffi.musicindex_ffi.StationError
import java.util.UUID
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationEditorScreen(id: String?, model: StationsModel, onBack: () -> Unit) {
    // The row gives the fields, as the editor of Rainbrook does (StationEditorView.swift).
    val station = remember(id, model) { model.views.value.rows.find { it.id == id } }
    val newId = rememberSaveable { UUID.randomUUID().toString() }
    var name by rememberSaveable { mutableStateOf(station?.name.orEmpty()) }
    var stream by rememberSaveable { mutableStateOf(station?.candidates?.flatMap { it.sources }?.firstOrNull().orEmpty()) }
    var alternate by rememberSaveable { mutableStateOf(station?.candidates?.flatMap { it.sources }?.getOrNull(1).orEmpty()) }
    var trackInfo by rememberSaveable { mutableStateOf(station?.trackInfo.orEmpty()) }
    var error by rememberSaveable(stateSaver = StationErrorSaver) { mutableStateOf<StationError?>(null) }
    var saving by remember { mutableStateOf(false) }
    var errorCount by rememberSaveable { mutableIntStateOf(0) }
    val fieldsScroll = rememberScrollState()
    LaunchedEffect(errorCount) {
        if (error != null) fieldsScroll.scrollTo(0)
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().keyboardPadding()) {
            TopAppBar(title = { Text(stringResource(if (id == null) R.string.add_station else R.string.edit_station)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                    }
                }, actions = {
                    TextButton(enabled = !saving, onClick = {
                        saving = true
                        val event = if (id == null) StationEvent.AddTyped(newId, name, stream, alternate, trackInfo)
                            else StationEvent.UpdateTyped(id, name, stream, alternate, trackInfo)
                        model.send(event, onError = {
                            error = it
                            errorCount++
                        }) { result ->
                            saving = false
                            if (result.error == null) onBack()
                        }
                    }) { Text(stringResource(R.string.save_station)) }
                })
            Column(Modifier.weight(1f).verticalScroll(fieldsScroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                error?.let { Text(stationErrorText(it, stringResource(R.string.language_tag)), Modifier.politeLiveRegion(), color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.station_name)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                StationUrlField(stream, { stream = it }, R.string.station_stream, R.string.station_stream_example)
                // No help text: the app does not play the alternate stream yet (ADR 0008 R-LIVE-4 item 1).
                StationUrlField(alternate, { alternate = it }, R.string.alternate_stream, R.string.station_optional)
                StationUrlField(trackInfo, { trackInfo = it }, R.string.live_value_address, R.string.station_optional,
                    R.string.live_value_help)
            }
        }
    }
}

@Composable
private fun StationUrlField(value: String, onValue: (String) -> Unit, label: Int, placeholder: Int, help: Int? = null) {
    OutlinedTextField(value, onValue, label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(placeholder)) }, singleLine = true,
        supportingText = help?.let { { Text(stringResource(it)) } },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth())
}
