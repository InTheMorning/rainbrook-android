package org.rainbrook.rainbrook.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.*
import uniffi.musicindex_ffi.BoostOverrideChoice
import uniffi.musicindex_ffi.CountUnit
import uniffi.musicindex_ffi.boostCountText

internal fun boostOverrideMenuLabel(resources: Resources, choice: BoostOverrideChoice?, language: String): String = when (choice) {
    null -> resources.getString(R.string.auto_boost)
    BoostOverrideChoice.Never -> resources.getString(R.string.boost_override_menu_off)
    is BoostOverrideChoice.Amount -> resources.getString(R.string.boost_override_menu,
        boostSatsText(choice.sats, language))
}

/** The count text of the binding, for example "5,000 sats" (lib `boostCountText`). */
internal fun boostSatsText(sats: Long, language: String): String =
    boostCountText(sats, CountUnit.SAT, language)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoostOverrideSheet(model: BoostSettingsModel) {
    val state by model.state.collectAsState()
    val sheet = state.overrideSheet ?: return
    ModalBottomSheet(onDismissRequest = model::cancelOverride) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .imePadding().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.auto_boost), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(sheet.name)
            Column(Modifier.selectableGroup()) {
                OverrideSelection.entries.forEach { choice ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = sheet.selection == choice, role = Role.RadioButton,
                        onClick = { model.selectOverride(choice) }), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = sheet.selection == choice, onClick = null)
                        Text(stringResource(when (choice) {
                            OverrideSelection.Default -> R.string.boost_override_default
                            OverrideSelection.Amount -> R.string.boost_override_amount
                            OverrideSelection.Never -> R.string.boost_override_never
                        }), Modifier.padding(start = 16.dp))
                    }
                }
            }
            if (sheet.selection == OverrideSelection.Amount)
                OverrideAmountField(sheet.amount, model::editOverrideAmount)
            if (sheet.saveError) Text(stringResource(R.string.boost_override_save_error), Modifier.politeLiveRegion(), color = MaterialTheme.colorScheme.error)
            Button(onClick = model::saveOverride, enabled = sheet.canSave, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.boost_override_save))
            }
            TextButton(onClick = model::cancelOverride, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.boost_override_cancel))
            }
        }
    }
}

@Composable
private fun OverrideAmountField(field: BoostField, onEdit: (String) -> Unit) {
    val error = field.error?.text(stringResource(R.string.language_tag))
    OutlinedTextField(value = field.text, onValueChange = onEdit, modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.boost_amount)) },
        suffix = { Text(stringResource(R.string.boost_sats)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = error != null,
        supportingText = error?.let { { Text(it) } })
}
