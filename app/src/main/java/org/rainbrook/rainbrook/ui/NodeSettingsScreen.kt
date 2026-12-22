package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.node.NodeResult
import org.rainbrook.rainbrook.node.NodeSettingsModel
import uniffi.musicindex_ffi.NodeAddressException
import uniffi.musicindex_ffi.defaultNode

internal fun nodeHost(address: String): String = address.toUri().host ?: address

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeSettingsScreen(model: NodeSettingsModel, onBack: () -> Unit) {
    val state by model.state.collectAsState()
    val services by model.services.collectAsState()
    val fields = state.fields
    val focus = LocalFocusManager.current
    val enabled = !state.checking
    val scroll = rememberScrollState()
    val result = state.result
    LaunchedEffect(result) {
        when (result) {
            is NodeResult.Cause -> scroll.animateScrollTo(0)
            NodeResult.Saved -> focus.clearFocus()
            null -> Unit
        }
    }
    val default = defaultNode()
    val none = stringResource(R.string.node_none)
    Surface(Modifier.fillMaxSize()) {
        Column {
            TopAppBar(title = { Text(stringResource(R.string.node)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            })
            Column(
                Modifier.imePadding().verticalScroll(scroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (result is NodeResult.Cause) {
                    Text(nodeResultText(result), Modifier.testTag("nodeResult").politeLiveRegion(),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                NodeField(R.string.node_address, fields.address, default, "nodeAddress", enabled) {
                    model.edit(fields.copy(address = it))
                }
                NodeFooter(R.string.node_address_help)
                Text(stringResource(R.string.node_overrides),
                    Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                NodeField(R.string.node_index, fields.index, services.index, "nodeIndex", enabled) {
                    model.edit(fields.copy(index = it))
                }
                NodeField(R.string.node_image_cache, fields.imageCache, services.imageCache ?: none, "nodeImageCache", enabled) {
                    model.edit(fields.copy(imageCache = it))
                }
                NodeField(R.string.node_lyrics, fields.lyrics, services.lyrics ?: none, "nodeLyrics", enabled) {
                    model.edit(fields.copy(lyrics = it))
                }
                NodeFooter(R.string.node_overrides_help)
                Button(onClick = model::save, enabled = enabled,
                    modifier = Modifier.testTag("nodeSave")) {
                    Text(stringResource(if (state.checking) R.string.node_checking else R.string.node_save),
                        if (state.checking) Modifier.politeLiveRegion() else Modifier)
                }
                TextButton(onClick = model::reset, enabled = enabled,
                    modifier = Modifier.testTag("nodeReset")) {
                    Text(stringResource(R.string.node_reset, nodeHost(default)))
                }
                if (result == NodeResult.Saved) {
                    Text(nodeResultText(result), Modifier.testTag("nodeResult").politeLiveRegion(),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun NodeField(label: Int, text: String, placeholder: String, tag: String, enabled: Boolean, edit: (String) -> Unit) {
    val name = stringResource(label)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = text, onValueChange = edit,
            modifier = Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = name },
            placeholder = { Text(placeholder) }, enabled = enabled, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
    }
}

@Composable
private fun NodeFooter(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun nodeResultText(result: NodeResult): String = when (result) {
    NodeResult.Saved -> stringResource(R.string.node_saved)
    is NodeResult.Cause.InvalidAddress -> {
        // UniFFI can give an empty message for an address error.
        val reason = result.error.message?.takeIf { it.isNotBlank() }?.removeSuffix(".") ?: stringResource(when (result.error) {
            is NodeAddressException.Scheme -> R.string.node_address_scheme
            is NodeAddressException.Form -> R.string.node_address_form
            is NodeAddressException.NotPrivate -> R.string.node_address_not_private
        })
        stringResource(R.string.node_invalid_address, reason)
    }
    NodeResult.Cause.InvalidList -> stringResource(R.string.node_invalid_list)
    NodeResult.Cause.Connection -> stringResource(R.string.node_connection)
    is NodeResult.Cause.IndexStatus -> stringResource(R.string.node_index_status, result.status)
}
