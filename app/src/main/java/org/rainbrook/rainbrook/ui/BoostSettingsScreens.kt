package org.rainbrook.rainbrook.ui

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.*
import uniffi.musicindex_ffi.boostSettingsConstants

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoostPage(@StringRes title: Int, onBack: () -> Unit, inSheet: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            if (inSheet) CenterAlignedTopAppBar(title = { SmallBarTitle(stringResource(title)) }, navigationIcon = {
                TextButton(onClick = onBack) { Text(stringResource(R.string.done)) }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
            else PageBar(stringResource(title), onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), content = content)
        }
    }
}

@Composable
internal fun BoostFieldRow(
    @StringRes label: Int,
    field: BoostField,
    enabled: Boolean,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    @StringRes unit: Int? = null,
    hint: String? = null,
    onCommit: (() -> Unit)? = null,
) {
    val error = field.error?.text(stringResource(R.string.language_tag))
    val focusManager = LocalFocusManager.current
    var wasFocused by remember { mutableStateOf(false) }
    if (onCommit != null) DisposableEffect(Unit) { onDispose { onCommit() } }
    OutlinedTextField(value = field.text, onValueChange = onEdit, enabled = enabled,
        modifier = modifier.fillMaxWidth().onFocusChanged {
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
            CardRow(last = false) {
                Box(Modifier.cardRowContent(), contentAlignment = Alignment.CenterStart) {
                    Text(stringResource(R.string.boost_wallet_notice))
                }
            }
            CardRow(first = false) {
                CardLinkRow(stringResource(R.string.connect_a_wallet), onWallet)
            }
        }
        CardRow(modifier = Modifier.padding(top = if (connected) 0.dp else 8.dp)) {
            BoostFieldRow(R.string.boost_your_name, state.senderName, connected, model::editSenderName,
                modifier = Modifier.cardRowContent())
        }
        CardFooter(stringResource(R.string.boost_name_notice))
        CardRow(modifier = Modifier.padding(top = 8.dp)) {
            CardLinkRow(stringResource(R.string.auto_boost), onAutoBoost, enabled = connected,
                value = stringResource(if (state.isEnabled) R.string.boost_on else R.string.boost_off))
        }
        CardHeader(stringResource(R.string.each_boost), Modifier.padding(top = 8.dp))
        CardRow(last = false) {
            BoostFieldRow(R.string.boost_amount, state.amountSats, connected, model::editAmountSats, unit = R.string.boost_sats,
                onCommit = model::commitAmountSats, modifier = Modifier.cardRowContent())
        }
        CardRow(first = false) {
            BoostFieldRow(R.string.boost_message, state.message, connected, model::editMessage,
                modifier = Modifier.cardRowContent())
        }
        CardFooter(stringResource(R.string.boost_text_notice))
        if (lastBoost != null) {
            CardHeader(stringResource(R.string.last_boost), Modifier.padding(top = 8.dp))
            CardText(lastBoost, color = MaterialTheme.colorScheme.onSurface)
        }
        CardRow(modifier = Modifier.padding(top = 8.dp)) {
            CardLinkRow(stringResource(R.string.boost_history), onHistory, enabled = connected)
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
        CardHeader(stringResource(R.string.auto_boost))
        CardRow(last = false) {
            SettingsSwitchRow(stringResource(R.string.auto_boost), state.isEnabled, enabled = connected, onChange = model::setIsEnabled)
        }
        CardRow(first = false, last = false) {
            BoostFieldRow(R.string.boost_minimum_play, state.minimumPlaySeconds, connected, model::editMinimumPlaySeconds,
                unit = R.string.boost_seconds, onCommit = model::commitMinimumPlaySeconds, modifier = Modifier.cardRowContent())
        }
        CardRow(first = false) {
            SettingsSwitchRow(stringResource(R.string.boost_once_each_day), state.oncePerSongEachDay,
                enabled = connected, onChange = model::setOncePerSongEachDay)
        }
        CardFooter(stringResource(R.string.boost_amount_help, boostSatsText(state.storedAmountSats)))
        CardHeader(stringResource(R.string.boost_limit), Modifier.padding(top = 8.dp))
        CardRow(last = false) {
            Box(Modifier.cardRowContent(), contentAlignment = Alignment.CenterStart) {
                Text(stringResource(R.string.boost_daily_limit))
            }
        }
        Column(Modifier.selectableGroup()) {
            val options = model.choices.map { LimitChoice.Amount(it) } + listOf(LimitChoice.Custom, LimitChoice.NoLimit)
            options.forEach { choice ->
                CardRow(first = false, last = false) {
                    Row(Modifier.selectable(
                        selected = state.limitChoice == choice, enabled = connected, role = Role.RadioButton,
                        onClick = { model.selectLimit(choice) }).cardRowContent(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = state.limitChoice == choice, enabled = connected, onClick = null)
                        Text(when (choice) {
                            is LimitChoice.Amount -> boostSatsText(choice.sats)
                            LimitChoice.Custom -> stringResource(R.string.boost_custom)
                            LimitChoice.NoLimit -> stringResource(R.string.boost_no_limit)
                        }, Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
        if (state.limitChoice == LimitChoice.Custom) CardRow(first = false, last = false) {
            BoostFieldRow(R.string.boost_sats_each_day, state.customLimit, connected, model::editCustomLimit,
                unit = R.string.boost_sats, onCommit = model::commitCustomLimit, modifier = Modifier.cardRowContent())
        }
        CardRow(first = false) {
            Row(Modifier.cardRowContent(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.boost_sent_today), Modifier.weight(1f))
                Text(boostSatsText(state.spentSats), Modifier.weight(1f), textAlign = TextAlign.End)
            }
        }
        CardFooter(stringResource(R.string.boost_limit_help))
        CardHeader(stringResource(R.string.boost_where), Modifier.padding(top = 8.dp))
        val blocksEnabled = connected && state.stationsAndLiveItems
        CardRow(last = false) {
            SettingsSwitchRow(stringResource(R.string.boost_stations_live), state.stationsAndLiveItems,
                enabled = connected, onChange = model::setStationsAndLiveItems)
        }
        CardRow(first = false, last = false) {
            SettingsSwitchRow(stringResource(R.string.boost_episodes_without_songs), state.episodesWithoutSongs,
                enabled = connected, onChange = model::setEpisodesWithoutSongs)
        }
        CardRow(first = false, last = false) {
            Box(Modifier.cardRowContent(), contentAlignment = Alignment.CenterStart) {
                Text(stringResource(R.string.boost_live_blocks), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleSmall)
            }
        }
        CardRow(first = false, last = false) {
            SettingsSwitchRow(stringResource(R.string.boost_songs), state.music, enabled = blocksEnabled, onChange = model::setMusic)
        }
        CardRow(first = false, last = false) {
            SettingsSwitchRow(stringResource(R.string.boost_chapters), state.chapter, enabled = blocksEnabled, onChange = model::setChapter)
        }
        CardRow(first = false, last = false) {
            SettingsSwitchRow(stringResource(R.string.boost_show), state.podcast, enabled = blocksEnabled, onChange = model::setPodcast)
        }
        CardRow(first = false) {
            SettingsSwitchRow(stringResource(R.string.boost_other), state.other, enabled = blocksEnabled, onChange = model::setOther)
        }
        if (!state.stationsAndLiveItems) CardFooter(stringResource(R.string.boost_blocks_help))
        if (state.overrides.isNotEmpty()) {
            CardHeader(stringResource(R.string.boost_overrides), Modifier.padding(top = 8.dp))
            state.overrides.forEachIndexed { index, override ->
                CardRow(first = index == 0, last = index == state.overrides.lastIndex) {
                    CardLinkRow(override.name, onClick = { model.openOverride(override.target, override.name) },
                        value = when (val choice = override.choice) {
                            is uniffi.musicindex_ffi.BoostOverrideChoice.Amount -> boostSatsText(choice.sats)
                            uniffi.musicindex_ffi.BoostOverrideChoice.Never -> stringResource(R.string.boost_off)
                        })
                }
            }
        }
    }
}

@Composable
private fun boostSatsText(sats: Long): String = boostSatsText(sats, stringResource(R.string.language_tag))
