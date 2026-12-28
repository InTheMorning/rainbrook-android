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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

@Composable
fun StationEditorScreen(id: String?, model: StationsModel, onDeleted: (StationDeletion) -> Unit, onBack: () -> Unit) {
    // The row gives the fields, as the editor of Rainbrook does (StationEditorView.swift).
    val station = remember(id, model) { model.views.value.rows.find { it.id == id } }
    val newId = rememberSaveable { UUID.randomUUID().toString() }
    var name by rememberSaveable { mutableStateOf(station?.name.orEmpty()) }
    var stream by rememberSaveable { mutableStateOf(station?.stream.orEmpty()) }
    var alternate by rememberSaveable { mutableStateOf(station?.alternateStream.orEmpty()) }
    var trackInfo by rememberSaveable { mutableStateOf(station?.trackInfo.orEmpty()) }
    var error by rememberSaveable(stateSaver = StationErrorSaver) { mutableStateOf<StationError?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorCount by rememberSaveable { mutableIntStateOf(0) }
    val fieldsScroll = rememberScrollState()
    LaunchedEffect(errorCount) {
        if (error != null) fieldsScroll.scrollTo(0)
    }
    fun submit(event: StationEvent) {
        if (busy) return
        busy = true
        model.send(event, onError = {
            error = it
            errorCount++
        }) { result ->
            if (result.error == null) {
                result.deletion?.let(onDeleted)
                onBack()
            } else {
                busy = false
            }
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().keyboardPadding()) {
            PageBar(stringResource(if (id == null) R.string.add_station else R.string.edit_station), onBack, actions = {
                TextButton(enabled = !busy, onClick = {
                    submit(if (id == null) StationEvent.AddTyped(newId, name, stream, alternate, trackInfo)
                        else StationEvent.UpdateTyped(id, name, stream, alternate, trackInfo))
                }) { Text(stringResource(R.string.save_station)) }
            })
            Column(Modifier.weight(1f).verticalScroll(fieldsScroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                error?.let { Text(stationErrorText(it, stringResource(R.string.language_tag)), Modifier.politeLiveRegion(), color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.station_name)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                StationUrlField(stream, { stream = it }, R.string.station_stream, R.string.station_stream_example)
                StationUrlField(alternate, { alternate = it }, R.string.alternate_stream, R.string.station_optional)
                StationUrlField(trackInfo, { trackInfo = it }, R.string.live_value_address, R.string.station_optional,
                    R.string.live_value_help)
                if (station != null) {
                    TextButton(
                        onClick = { submit(StationEvent.Delete(station.id)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        enabled = !busy,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.delete_station))
                    }
                }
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
