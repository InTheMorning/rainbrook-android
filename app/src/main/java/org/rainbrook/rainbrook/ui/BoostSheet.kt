package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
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
import org.rainbrook.rainbrook.boost.EpisodeBoostSheet
import org.rainbrook.rainbrook.boost.ManualBoostOutcome
import org.rainbrook.rainbrook.boost.OnDemandBoostRecord
import uniffi.musicindex_ffi.*

class BoostSheetState(
    target: ManualBoostTarget?,
    initialAmount: String,
    initialName: String,
    val overrideTargets: List<Pair<BoostOverrideTarget, String>> = emptyList(),
    /** The target that preview and Send use. It keeps the payload of the moment that the sheet opened. */
    payTarget: ManualBoostTarget? = target,
    val episode: EpisodeBoostSheet? = null,
    private val onDemandRecord: OnDemandBoostRecord? = null,
) {
    private val initialTarget = target
    private val initialPayTarget = payTarget
    val target: ManualBoostTarget? get() = episode?.state?.value?.target ?: initialTarget
    val payTarget: ManualBoostTarget? get() = episode?.state?.value?.target ?: initialPayTarget
    /** The record inputs of the moment that the sheet opened. Null for a station and a live item. */
    val record: OnDemandBoostRecord? get() = if (episode != null) episode.state.value.record else onDemandRecord
    var amountText by mutableStateOf(initialAmount)
    var message by mutableStateOf("")
        private set
    /** The name of this boost only. The stored name does not change. */
    val name = TextFieldState(initialName)
    val nameLimit = InputTransformation {
        val text = asCharSequence().toString()
        val cut = boostCutName(text)
        // Only the end goes away, so the cursor stays in its position.
        if (cut != text) replace(cut.length, length, "")
    }
    val senderName: String get() = name.text.toString()
    var sending by mutableStateOf(false)
        private set
    internal var outcome by mutableStateOf<ManualBoostOutcome?>(null)
        private set
    val entryId: String? get() = outcome?.entryId
    val amount: Long? get() = boostParseAmount(amountText)
    val amountError: Boolean get() = amount == null
    val canSend: Boolean get() = payTarget != null && amount != null && !sending && outcome == null
    val closeLabel: Int get() = if (outcome == null) R.string.boost_override_cancel else R.string.close

    fun editMessage(text: String) { message = boostCutMessage(text) }

    suspend fun send(pay: suspend (ManualBoostTarget, Long, String, String) -> ManualBoostOutcome) {
        if (!canSend) return
        val sats = amount ?: return
        val target = payTarget ?: return
        sending = true
        try { outcome = pay(target, sats, message, senderName) } finally { sending = false }
    }
}

class ManualBoostSheetModel : ViewModel() {
    var state by mutableStateOf<BoostSheetState?>(null)
        private set
    var settingsOpen by mutableStateOf(false)
        private set
    fun openSettings() { settingsOpen = state != null }
    fun closeSettings() { settingsOpen = false }
    fun open(target: ManualBoostTarget, amount: String, name: String, overrides: List<Pair<BoostOverrideTarget, String>>, payTarget: ManualBoostTarget,
        record: OnDemandBoostRecord? = null) {
        close()
        state = BoostSheetState(target, amount, name, overrides, payTarget, onDemandRecord = record)
    }
    fun open(episode: EpisodeBoostSheet, amount: String, name: String) {
        close()
        state = BoostSheetState(null, amount, name, episode.overrideTargets, episode = episode)
    }
    fun close() {
        state?.episode?.close()
        state = null
        closeSettings()
    }
    override fun onCleared() = close()

    fun send(model: AutoBoostModel) {
        val sheet = state ?: return
        model.launchManual {
            sheet.send { target, sats, message, name ->
                model.sendManualBoost(target, sats, message, name, sheet.record)
            }
        }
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
    val heart by model.heart.collectAsState()
    val tag = stringResource(R.string.language_tag)
    val line = autoBoostLine?.text(tag)
    val songLine = heart.songLine(tag)?.takeIf { it != line }
    val history by model.history.collectAsState()
    val retrying by model.retrying.collectAsState()
    val episode = state.episode?.state?.collectAsState()?.value
    val preview = model.manualPreview(episode?.target ?: state.payTarget, state.amount ?: 0)
    ModalBottomSheet(onDismissRequest = onClose) {
        BoostSheetContent(state, settings, onClose, onSettings, onSend, preview, line, songLine) {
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
    songLine: String? = null,
    history: @Composable () -> Unit = {},
) {
    val tag = stringResource(R.string.language_tag)
    val settingsState by settings.state.collectAsState()
    val episode = state.episode?.state?.collectAsState()?.value
    val target = episode?.target ?: state.target
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onClose) { Text(stringResource(state.closeLabel)) }
        Text(stringResource(R.string.boost), style = MaterialTheme.typography.headlineSmall)
        when (target) {
            is ManualBoostTarget.Station -> BoostTargetText(target.track.title.orEmpty(), target.track.artist.orEmpty())
            is ManualBoostTarget.OnDemand -> BoostTargetText(target.title, target.artist)
            null -> if (episode?.loading == true) CircularProgressIndicator(Modifier.size(20.dp).loadingLabel())
        }
        state.episode?.note(tag)?.let { Text(it, Modifier.politeLiveRegion()) }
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
            // Only this overload keeps the label and the prompt of an empty field together with no focus.
            OutlinedTextField(state.name, enabled = !state.sending,
                label = { Text(stringResource(R.string.boost_your_name)) },
                labelPosition = TextFieldLabelPosition.Attached(alwaysMinimize = true),
                placeholder = { Text(stringResource(R.string.boost_name_prompt)) },
                inputTransformation = state.nameLimit,
                lineLimits = TextFieldLineLimits.SingleLine)
            Text(stringResource(R.string.boost_sheet_message_notice), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (target != null) Text(boostRoutingFeeEstimate(preview, tag))
            Button(onClick = onSend, enabled = state.canSend) {
                if (state.sending) CircularProgressIndicator(Modifier.size(20.dp).loadingLabel())
                Text(boostSendButton(state.amount ?: 0, tag))
            }
        }
        Text(stringResource(R.string.auto_boost), style = MaterialTheme.typography.titleMedium)
        songLine?.let { Text(it, Modifier.politeLiveRegion()) }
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
        if (target != null) BoostRoutes(preview, target, state.amount ?: 0)
        history()
    }
}

/** An empty artist has no line. */
@Composable
private fun BoostTargetText(title: String, artist: String) {
    Text(title)
    if (artist.isNotEmpty()) Text(artist)
}
