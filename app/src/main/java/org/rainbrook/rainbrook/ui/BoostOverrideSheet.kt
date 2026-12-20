package org.rainbrook.rainbrook.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.*
import uniffi.musicindex_ffi.BoostOverrideChoice
import uniffi.musicindex_ffi.boostCountText

internal fun boostOverrideMenuLabel(resources: Resources, choice: BoostOverrideChoice?): String = when (choice) {
    null -> resources.getString(R.string.auto_boost)
    BoostOverrideChoice.Never -> resources.getString(R.string.boost_override_menu,
        resources.getString(R.string.boost_off))
    is BoostOverrideChoice.Amount -> resources.getString(R.string.boost_override_menu,
        boostSatsText(resources, choice.sats))
}

/** The count text of the binding, for example "5,000 sats" (lib `boostCountText`). */
internal fun boostSatsText(resources: Resources, sats: Long): String =
    boostCountText(sats, resources.getString(R.string.boost_sat), resources.getString(R.string.boost_sats))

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
                BoostFieldRow(R.string.boost_amount, sheet.amount, true, model::editOverrideAmount, R.string.boost_sats)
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
