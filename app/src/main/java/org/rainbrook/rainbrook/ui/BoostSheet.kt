package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.AutoBoostModel
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.boost.ManualBoostOutcome
import uniffi.musicindex_ffi.*

class BoostSheetState(
    val target: ManualBoostTarget,
    initialAmount: String,
    val overrideTargets: List<Pair<BoostOverrideTarget, String>> = emptyList(),
    /** The target that preview and Send use. It keeps the payload of the moment that the sheet opened. */
    val payTarget: ManualBoostTarget = target,
) {
    var amountText by mutableStateOf(initialAmount)
    var message by mutableStateOf("")
        private set
    var sending by mutableStateOf(false)
        private set
    internal var outcome by mutableStateOf<ManualBoostOutcome?>(null)
        private set
    val entryId: String? get() = outcome?.entryId
    val amount: Long? get() = boostParseAmount(amountText)
    val amountError: Boolean get() = amount == null
    val canSend: Boolean get() = amount != null && !sending && outcome == null
    val closeLabel: Int get() = if (outcome == null) R.string.boost_override_cancel else R.string.close

    fun editMessage(text: String) { message = boostCutMessage(text) }

    suspend fun send(pay: suspend (ManualBoostTarget, Long, String) -> ManualBoostOutcome) {
        if (!canSend) return
        val sats = amount ?: return
        sending = true
        try { outcome = pay(payTarget, sats, message) } finally { sending = false }
    }
}

class ManualBoostSheetModel : ViewModel() {
    var state by mutableStateOf<BoostSheetState?>(null)
        private set
    var settingsOpen by mutableStateOf(false)
        private set
    fun openSettings() { settingsOpen = state != null }
    fun closeSettings() { settingsOpen = false }
    fun open(target: ManualBoostTarget, amount: String, overrides: List<Pair<BoostOverrideTarget, String>>, payTarget: ManualBoostTarget) {
        state = BoostSheetState(target, amount, overrides, payTarget)
    }
    fun close() { state = null; closeSettings() }
    fun send(model: AutoBoostModel) {
        val sheet = state ?: return
        model.launchManual { sheet.send(model::sendManualBoost) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoostSheet(
    state: BoostSheetState,
    model: AutoBoostModel,
    settings: BoostSettingsModel,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onSend: () -> Unit,
) {
    val autoBoostLine by model.autoBoostLine.collectAsState()
    val line = autoBoostLine?.text(stringResource(R.string.language_tag))
    val history by model.history.collectAsState()
    val retrying by model.retrying.collectAsState()
    val preview = model.manualPreview(state.payTarget, state.amount ?: 0)
    ModalBottomSheet(onDismissRequest = onClose) {
        BoostSheetContent(state, settings, onClose, onSettings, onSend, preview, line) {
            BoostHistoryList(history, retrying, model::launchRetry, openedEntryId = state.entryId, closedRow = true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoBoostSettingsSheet(model: BoostSettingsModel, connected: Boolean, onDone: () -> Unit) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = onDone, sheetState = sheetState) {
        AutoBoostScreen(model, connected, onDone, inSheet = true)
    }
}

@Composable
internal fun BoostSheetContent(
    state: BoostSheetState,
    settings: BoostSettingsModel,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onSend: () -> Unit,
    preview: ManualBoostPreview,
    autoBoostLine: String?,
    history: @Composable () -> Unit = {},
) {
    val tag = stringResource(R.string.language_tag)
    val settingsState by settings.state.collectAsState()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onClose) { Text(stringResource(state.closeLabel)) }
        Text(stringResource(R.string.boost), style = MaterialTheme.typography.headlineSmall)
        when (val target = state.target) {
            is ManualBoostTarget.Station -> { Text(target.track.title.orEmpty()); Text(target.track.artist.orEmpty()) }
            is ManualBoostTarget.OnDemand -> { Text(target.title); Text(target.artist) }
        }
        val outcome = state.outcome
        if (outcome != null) {
            val text = outcome.text?.text(tag)
            Text(text ?: stringResource(R.string.boost_no_track), Modifier.politeLiveRegion())
        } else {
            OutlinedTextField(state.amountText, { state.amountText = it }, enabled = !state.sending,
                label = { Text(stringResource(R.string.amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = state.amountError)
            if (state.amountError) {
                Text(boostAmountRangeText(tag), Modifier.politeLiveRegion(), color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(state.message, state::editMessage, enabled = !state.sending,
                label = { Text(stringResource(R.string.message)) })
            Text(stringResource(R.string.boost_sheet_message_notice), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(boostRoutingFeeEstimate(preview, tag))
            Button(onClick = onSend, enabled = state.canSend) {
                if (state.sending) CircularProgressIndicator(Modifier.size(20.dp).loadingLabel())
                Text(boostSendButton(state.amount ?: 0, tag))
            }
        }
        Text(stringResource(R.string.auto_boost), style = MaterialTheme.typography.titleMedium)
        autoBoostLine?.let { Text(it, Modifier.politeLiveRegion()) }
        for ((target, name) in state.overrideTargets) {
            val choice = settingsState.overrides.firstOrNull { it.target == target }
            TextButton(onClick = { settings.openOverride(target, name) }) {
                Text(boostOverrideTitle(target, tag))
                Spacer(Modifier.weight(1f))
                Text(boostOverrideValue(choice?.choice, tag))
            }
        }
        TextButton(onClick = onSettings) {
            Column {
                Text(stringResource(R.string.auto_boost_settings))
                Text(boostAutoBoostSettingsValue(settingsState.isEnabled, settingsState.storedAmountSats, tag))
            }
        }
        Text(boostAutoBoostFooter(tag))
        BoostRoutes(preview, state.target, state.amount ?: 0)
        history()
    }
}
