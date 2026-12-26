package org.rainbrook.rainbrook.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.*
import uniffi.musicindex_ffi.boostSettingsConstants

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoostPage(@StringRes title: Int, onBack: () -> Unit, inSheet: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(title)) }, navigationIcon = {
                if (inSheet) {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.done)) }
                } else {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                    }
                }
            })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
internal fun BoostHeading(@StringRes label: Int) {
    Text(stringResource(label), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun BoostFieldRow(
    @StringRes label: Int,
    field: BoostField,
    enabled: Boolean,
    onEdit: (String) -> Unit,
    @StringRes unit: Int? = null,
    hint: String? = null,
    onCommit: (() -> Unit)? = null,
) {
    val error = field.error?.text(stringResource(R.string.language_tag))
    val focusManager = LocalFocusManager.current
    var wasFocused by remember { mutableStateOf(false) }
    if (onCommit != null) DisposableEffect(Unit) { onDispose { onCommit() } }
    OutlinedTextField(value = field.text, onValueChange = onEdit, enabled = enabled,
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (wasFocused && !it.isFocused) onCommit?.invoke()
            wasFocused = it.isFocused
        }, label = { Text(stringResource(label)) },
        placeholder = hint?.let { { Text(it) } },
        suffix = unit?.let { { Text(stringResource(it)) } },
        singleLine = label != R.string.boost_message,
        keyboardOptions = KeyboardOptions(keyboardType = if (unit != null) KeyboardType.Number else KeyboardType.Text,
            imeAction = if (onCommit != null) ImeAction.Done else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        isError = field.error != null,
        supportingText = error?.let { { Text(it) } })
}

@Composable
private fun BoostSwitch(@StringRes label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val text = stringResource(label)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled,
            modifier = Modifier.semantics { contentDescription = text })
    }
}

@Composable
fun BoostsScreen(
    model: BoostSettingsModel,
    connected: Boolean,
    onBack: () -> Unit,
    onWallet: () -> Unit,
    onAutoBoost: () -> Unit,
    onHistory: () -> Unit,
    lastBoost: String? = null,
) {
    val state by model.state.collectAsState()
    BoostPage(R.string.boosts, onBack) {
        if (!connected) {
            Text(stringResource(R.string.boost_wallet_notice))
            TextButton(onClick = onWallet) { Text(stringResource(R.string.connect_a_wallet)) }
        }
        BoostFieldRow(R.string.boost_your_name, state.senderName, connected, model::editSenderName)
        Text(stringResource(R.string.boost_name_notice), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val rowColor = if (connected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = connected, onClick = onAutoBoost),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.auto_boost), Modifier.weight(1f), color = rowColor)
            Text(stringResource(if (state.isEnabled) R.string.boost_on else R.string.boost_off), color = rowColor)
            Icon(painterResource(R.drawable.chevron_right_default), null, tint = rowColor)
        }
        BoostHeading(R.string.each_boost)
        BoostFieldRow(R.string.boost_amount, state.amountSats, connected, model::editAmountSats, R.string.boost_sats, onCommit = model::commitAmountSats)
        BoostFieldRow(R.string.boost_message, state.message, connected, model::editMessage)
        Text(stringResource(R.string.boost_text_notice), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (lastBoost != null) {
            BoostHeading(R.string.last_boost)
            Text(lastBoost)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(enabled = connected, role = Role.Button, onClick = onHistory),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.boost_history), Modifier.weight(1f), color = rowColor)
            Icon(painterResource(R.drawable.chevron_right_default), null, tint = rowColor)
        }
    }
}

@Composable
fun AutoBoostScreen(model: BoostSettingsModel, connected: Boolean, onBack: () -> Unit, inSheet: Boolean = false) {
    val state by model.state.collectAsState()
    LaunchedEffect(model) { model.observeSpent() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(model, lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) model.refreshSpent()
        }
        lifecycle.addObserver(observer)
        model.refreshSpent()
        onDispose { lifecycle.removeObserver(observer) }
    }
    BoostPage(R.string.auto_boost, onBack, inSheet) {
        BoostHeading(R.string.auto_boost)
        BoostSwitch(R.string.auto_boost, state.isEnabled, connected, model::setIsEnabled)
        BoostFieldRow(R.string.boost_minimum_play, state.minimumPlaySeconds, connected, model::editMinimumPlaySeconds, R.string.boost_seconds, onCommit = model::commitMinimumPlaySeconds)
        BoostSwitch(R.string.boost_once_each_day, state.oncePerSongEachDay, connected, model::setOncePerSongEachDay)
        Text(stringResource(R.string.boost_amount_help, boostSatsText(state.storedAmountSats)), style = MaterialTheme.typography.bodySmall)
        BoostHeading(R.string.boost_limit)
        Text(stringResource(R.string.boost_daily_limit))
        Column(Modifier.selectableGroup()) {
            val options = model.choices.map { LimitChoice.Amount(it) } + listOf(LimitChoice.Custom, LimitChoice.NoLimit)
            options.forEach { choice ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                    selected = state.limitChoice == choice, enabled = connected, role = Role.RadioButton,
                    onClick = { model.selectLimit(choice) }), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = state.limitChoice == choice, enabled = connected, onClick = null)
                    Text(when (choice) {
                        is LimitChoice.Amount -> boostSatsText(choice.sats)
                        LimitChoice.Custom -> stringResource(R.string.boost_custom)
                        LimitChoice.NoLimit -> stringResource(R.string.boost_no_limit)
                    }, Modifier.padding(start = 16.dp))
                }
            }
        }
        if (state.limitChoice == LimitChoice.Custom)
            BoostFieldRow(R.string.boost_sats_each_day, state.customLimit, connected, model::editCustomLimit, R.string.boost_sats, onCommit = model::commitCustomLimit)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.boost_sent_today), Modifier.weight(1f))
            Text(boostSatsText(state.spentSats))
        }
        Text(stringResource(R.string.boost_limit_help), style = MaterialTheme.typography.bodySmall)
        BoostHeading(R.string.boost_where)
        BoostSwitch(R.string.boost_stations_live, state.stationsAndLiveItems, connected, model::setStationsAndLiveItems)
        BoostSwitch(R.string.boost_episodes_without_songs, state.episodesWithoutSongs, connected, model::setEpisodesWithoutSongs)
        Text(stringResource(R.string.boost_live_blocks), style = MaterialTheme.typography.titleSmall)
        val blocksEnabled = connected && state.stationsAndLiveItems
        BoostSwitch(R.string.boost_songs, state.music, blocksEnabled, model::setMusic)
        BoostSwitch(R.string.boost_chapters, state.chapter, blocksEnabled, model::setChapter)
        BoostSwitch(R.string.boost_show, state.podcast, blocksEnabled, model::setPodcast)
        BoostSwitch(R.string.boost_other, state.other, blocksEnabled, model::setOther)
        if (!state.stationsAndLiveItems) Text(stringResource(R.string.boost_blocks_help), style = MaterialTheme.typography.bodySmall)
        if (state.overrides.isNotEmpty()) {
            BoostHeading(R.string.boost_overrides)
            state.overrides.forEach { override ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable { model.openOverride(override.target, override.name) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(override.name, Modifier.weight(1f))
                    Text(when (val choice = override.choice) {
                        is uniffi.musicindex_ffi.BoostOverrideChoice.Amount -> boostSatsText(choice.sats)
                        uniffi.musicindex_ffi.BoostOverrideChoice.Never -> stringResource(R.string.boost_off)
                    })
                    Icon(painterResource(R.drawable.chevron_right_default), null)
                }
            }
        }
    }
}

@Composable
private fun boostSatsText(sats: Long): String = boostSatsText(sats, stringResource(R.string.language_tag))
