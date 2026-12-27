package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().keyboardPadding()) {
            PageBar(stringResource(R.string.node), onBack)
            Column(Modifier.verticalScroll(scroll).padding(vertical = 8.dp)) {
                if (result is NodeResult.Cause) {
                    CardText(nodeResultText(result), Modifier.padding(bottom = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                        textModifier = Modifier.testTag("nodeResult").politeLiveRegion())
                }
                CardRow {
                    NodeField(R.string.node_address, fields.address, default, "nodeAddress", enabled) {
                        model.edit(fields.copy(address = it))
                    }
                }
                CardFooter(stringResource(R.string.node_address_help))
                CardHeader(stringResource(R.string.node_overrides), Modifier.padding(top = 8.dp))
                CardRow(last = false) {
                    NodeField(R.string.node_index, fields.index, services.index, "nodeIndex", enabled) {
                        model.edit(fields.copy(index = it))
                    }
                }
                CardRow(first = false) {
                    NodeField(R.string.node_image_cache, fields.imageCache, services.imageCache ?: none, "nodeImageCache", enabled) {
                        model.edit(fields.copy(imageCache = it))
                    }
                }
                CardFooter(stringResource(R.string.node_overrides_help))
                val actionColor = if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                CardRow(last = false, modifier = Modifier.padding(top = 8.dp)) {
                    CardActionRow(model::save, Modifier.testTag("nodeSave"), enabled) {
                        Text(stringResource(if (state.checking) R.string.node_checking else R.string.node_save),
                            if (state.checking) Modifier.politeLiveRegion() else Modifier, color = actionColor)
                    }
                }
                CardRow(first = false) {
                    CardActionRow(model::reset, Modifier.testTag("nodeReset"), enabled) {
                        Text(stringResource(R.string.node_reset, nodeHost(default)), color = actionColor)
                    }
                }
                if (result == NodeResult.Saved) {
                    CardFooter(nodeResultText(result), Modifier.testTag("nodeResult").politeLiveRegion())
                }
            }
        }
    }
}

@Composable
private fun NodeField(label: Int, text: String, placeholder: String, tag: String, enabled: Boolean, edit: (String) -> Unit) {
    val name = stringResource(label)
    Column(Modifier.cardRowContent(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = text, onValueChange = edit,
            modifier = Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = name },
            placeholder = { Text(placeholder) }, enabled = enabled, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
    }
}

@Composable
private fun nodeResultText(result: NodeResult): String = when (result) {
    NodeResult.Saved -> stringResource(R.string.node_saved)
    is NodeResult.Cause.InvalidAddress -> stringResource(when (result.error) {
        is NodeAddressException.Scheme -> R.string.node_invalid_address_scheme
        is NodeAddressException.Form -> R.string.node_invalid_address_form
        is NodeAddressException.NotPrivate -> R.string.node_invalid_address_not_private
    })
    NodeResult.Cause.InvalidList -> stringResource(R.string.node_invalid_list)
    NodeResult.Cause.Connection -> stringResource(R.string.node_connection)
    is NodeResult.Cause.IndexStatus -> stringResource(R.string.node_index_status, result.status)
}
