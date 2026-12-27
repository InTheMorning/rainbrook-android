package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.wallet.text
import uniffi.musicindex_ffi.nwcKeysendWarning
import androidx.lifecycle.viewmodel.initializer
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import org.rainbrook.rainbrook.player.PlaybackCenter
import uniffi.musicindex_ffi.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.BuildValues
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.SettingsRows
import org.rainbrook.rainbrook.player.QueueSettingsStore
import org.rainbrook.rainbrook.search.SavedFilterEditor
import org.rainbrook.rainbrook.search.savedFilterRowValue
import uniffi.musicindex_ffi.liveStatement

@Composable
fun SettingsRoot(
    listState: LazyListState,
    savedFilterText: String,
    walletState: org.rainbrook.rainbrook.wallet.WalletState,
    autoBoostEnabled: Boolean,
    downloadWhatYouAdd: Boolean,
    onLibrary: () -> Unit,
    onBoosts: () -> Unit,
    onPlayback: () -> Unit,
    onWallet: () -> Unit,
    onSavedFilter: () -> Unit,
    nodeAddress: String,
    onNode: () -> Unit,
    onDiagnostics: () -> Unit,
    onAbout: () -> Unit,
    showExplicit: Boolean = false,
    onShowExplicit: (Boolean) -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.settings)
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            items(SettingsRows.groups) { group ->
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    val count = group.size + if (Page.SavedFilter in group) 1 else 0
                    group.forEachIndexed { index, page ->
                        when (page) {
                            Page.LibrarySettings -> SettingsRow(index, count, R.drawable.library_music_default,
                                R.string.destination_library, onLibrary,
                                stringResource(if (downloadWhatYouAdd) R.string.auto_download_on else R.string.auto_download_off))
                            Page.Playback -> SettingsRow(index, count, R.drawable.play_arrow_default,
                                R.string.playback, onPlayback, stringResource(R.string.playback_quality_medium))
                            Page.SavedFilter -> {
                                SettingsRow(index, count, R.drawable.filter_list_default, R.string.saved_filter,
                                    onSavedFilter, savedFilterRowValue(savedFilterText) ?: stringResource(R.string.saved_filter_off))
                                Surface(shape = ListItemDefaults.segmentedShapes(index + 1, count).shape,
                                    color = MaterialTheme.colorScheme.surfaceContainer) {
                                    SettingsSwitchRow(stringResource(R.string.show_explicit_content), showExplicit,
                                        icon = R.drawable.visibility_default, onChange = onShowExplicit)
                                }
                            }
                            Page.Wallet -> SettingsRow(index, count, R.drawable.account_balance_wallet_default,
                                R.string.wallet, onWallet, stringResource(walletState.rowValue))
                            Page.Boosts -> SettingsRow(index, count, R.drawable.bolt_default, R.string.boosts, onBoosts,
                                stringResource(if (autoBoostEnabled) R.string.auto_boost_on else R.string.auto_boost_off))
                            Page.Node -> SettingsRow(index, count, R.drawable.language_default, R.string.node, onNode,
                                nodeHost(nodeAddress))
                            Page.Diagnostics -> SettingsRow(index, count, R.drawable.troubleshoot_default,
                                R.string.diagnostics, onDiagnostics)
                            Page.About -> SettingsRow(index, count, R.drawable.info_default, R.string.about, onAbout)
                            else -> error("The Settings root has no row for $page.")
                        }
                    }
                    if (Page.SavedFilter in group) {
                        // The statement shows with each value of the setting (musicindex ADR 0164 R-EXPLICIT-7).
                        Text(liveStatement(stringResource(R.string.language_tag)),
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Text(stringResource(R.string.settings_footer), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { VersionLine() }
        }
    }
}

/** One row of a group of the Settings root (ADR 0012 R-LOOK-2 item 7). The icon is decoration, so TalkBack does not read it. */
@Composable
private fun SettingsRow(index: Int, count: Int, icon: Int, title: Int, onClick: () -> Unit, value: String? = null) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = { SettingsIcon(icon) },
        supportingContent = value?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
    ) { Text(stringResource(title)) }
}

@Composable
private fun SettingsIcon(icon: Int) {
    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/**
 * musicindex ADR 0083 R-VERSION-4: one line with the build values at the end of the Settings root, below the footer
 * (musicindex ADR 0145 R-ABOUT-1 item 2). The text can be selected, and Copy copies the line for a bug report.
 */
@Composable
private fun VersionLine() {
    val line = BuildValues.current.versionLine
    val copy = rememberCopyText()
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SelectionContainer(Modifier.weight(1f).testTag("versionLine")) {
            Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        TextButton(
            onClick = { copy(line) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("copyVersionLine"),
        ) { Text(stringResource(R.string.copy)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit, onPlaybackLog: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnostics)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
                },
            )
            ListItem(trailingContent = { Icon(painterResource(R.drawable.chevron_right_default), null) },
                modifier = Modifier.clickable(onClick = onPlaybackLog)) { Text(stringResource(R.string.playback_log)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedFilterScreen(editor: SavedFilterEditor, onBack: () -> Unit) {
    val state by editor.state.collectAsState()
    val savedText by editor.savedText.collectAsState()
    val publicPlaylists by editor.publicPlaylists.collectAsState()
    val language = stringResource(R.string.language_tag)
    val check = state.feedback(language)
    val errors = check?.errors.orEmpty()
    val warnings = check?.warnings.orEmpty()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val example = stringResource(R.string.saved_filter_example)
    DisposableEffect(editor) { onDispose { editor.save() } }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.saved_filter)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
                },
            )
            OutlinedTextField(
                value = state.text,
                onValueChange = editor::edit,
                modifier = Modifier.fillMaxWidth().padding(16.dp).semantics { contentDescription = example },
                singleLine = true,
                placeholder = { Text(example) },
                isError = errors.isNotEmpty(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                // Done closes the keyboard after a save. An error keeps it open for a correction (R-FILTER-2 item 3).
                keyboardActions = KeyboardActions(onDone = {
                    if (editor.save()) {
                        focus.clearFocus()
                        keyboard?.hide()
                    }
                }),
            )
            // The texts scroll, so a large text size does not hide the switch below them.
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                errors.forEach { error ->
                    Text(error, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                // The warning color with an icon, so the color is not the only sign (musicindex ADR 0068 R-STATUS-1).
                val warningColor = SuiteColors.warning(isSystemInDarkTheme())
                warnings.forEach { warning ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            painterResource(R.drawable.warning_default),
                            stringResource(R.string.warning),
                            Modifier.size(20.dp),
                            tint = warningColor,
                        )
                        Text(warning, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium, color = warningColor)
                    }
                }
                Text(
                    stringResource(R.string.saved_filter_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (savedFilterRowValue(savedText) != null) {
                    SettingsSwitchRow(stringResource(R.string.saved_filter_public_playlists),
                        publicPlaylists, onChange = editor::setPublicPlaylists)
                }
            }
        }
    }
}

/** A switch row. With [icon], the row has the space and the icon of a row of the Settings root. */
@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, help: String? = null, icon: Int? = null,
    onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .then(if (icon == null) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 10.dp)),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            SettingsIcon(icon)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall)
        }
        Switch(modifier = Modifier.clearAndSetSemantics {}, checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember(context) { QueueSettingsStore(context) }
    var automatic by remember(settings) { mutableStateOf(settings.downloadWhatYouAdd()) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.destination_library)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            })
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                SettingsSwitchRow(stringResource(R.string.download_what_you_add), automatic,
                    stringResource(R.string.download_what_you_add_help)) {
                    automatic = it
                    settings.setDownloadWhatYouAdd(it)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val selected by PlaybackCenter.endAction.collectAsState()
    val context = LocalContext.current
    val settings = remember(context) { QueueSettingsStore(context) }
    var chime by remember { mutableStateOf(settings.chimeWhileConnecting()) }
    val chimeLabel = stringResource(R.string.chime_while_connecting)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.playback)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            })
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                // The row is the switch for TalkBack. The label and the help text are the name of the row.
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(chime, role = Role.Switch, onValueChange = { chime = it; settings.setChimeWhileConnecting(it) }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(chimeLabel)
                        Text(stringResource(R.string.chime_while_connecting_help), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(modifier = Modifier.clearAndSetSemantics {}, checked = chime, onCheckedChange = null)
                }
                Text(stringResource(R.string.queue_end_action), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    QueueEndAction.entries.forEach { action ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected == action, role = Role.RadioButton, onClick = { PlaybackCenter.setEndAction(action) }),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected == action, onClick = null)
                            Text(queueEndActionLabel(action, stringResource(R.string.language_tag)), Modifier.padding(start = 16.dp))
                        }
                    }
                }
                Text(stringResource(R.string.queue_end_help), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackLogScreen(onBack: () -> Unit) {
    val entries by PlaybackCenter.log.collectAsState()
    val text = remember(entries) { PlaybackCenter.logText() }
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.playback_log)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            }, actions = {
                AccentIconButton(enabled = entries.isNotEmpty(), onClick = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }, null))
                }) { Icon(painterResource(R.drawable.share_default), stringResource(R.string.share)) }
                TextButton(enabled = entries.isNotEmpty(), onClick = PlaybackCenter::clearLog) {
                    Text(stringResource(R.string.clear))
                }
            })
            if (entries.isEmpty()) Text(stringResource(R.string.no_events), Modifier.padding(16.dp))
            else SelectionContainer(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(text, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
// Gives the wallet model of the activity. The ViewModel store keeps it through a configuration change, so load runs
// once, and the test text, the warning and a running test stay.
@Composable
fun walletModel(create: () -> org.rainbrook.rainbrook.wallet.WalletModel): org.rainbrook.rainbrook.wallet.WalletModel =
    androidx.lifecycle.viewmodel.compose.viewModel(factory = androidx.lifecycle.viewmodel.viewModelFactory {
        initializer { create().also { it.load() } }
    })

@Composable
fun WalletScreen(model: org.rainbrook.rainbrook.wallet.WalletModel, onBack: () -> Unit) {
    val state by model.state.collectAsState()
    val language = stringResource(R.string.language_tag)
    val context = LocalContext.current
    var confirming by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var scanning by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var cameraDenied by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val hasCamera = remember(context) {
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)
    }
    val cameraPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraDenied = !granted
        if (granted) {
            model.clearScanError()
            scanning = true
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.wallet)) }, navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                }
            })
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (state.busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().loadingLabel())
                val summary = state.summary
                if (summary == null) {
                    TextButton(enabled = !state.busy, modifier = Modifier.padding(horizontal = 16.dp), onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        val clip = clipboard.primaryClip
                        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context).toString() else ""
                        model.connect(text)
                    }) { Text(stringResource(R.string.wallet_paste)) }
                    if (hasCamera) TextButton(enabled = !state.busy,
                        modifier = Modifier.padding(horizontal = 16.dp), onClick = {
                            cameraDenied = false
                            if (androidx.core.content.ContextCompat.checkSelfPermission(context,
                                    android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                model.clearScanError()
                                scanning = true
                            } else {
                                cameraPermission.launch(android.Manifest.permission.CAMERA)
                            }
                        }) { Text(stringResource(R.string.wallet_scan)) }
                } else {
                    ListItem(supportingContent = { Text(summary.relayHost) }) {
                        Text(stringResource(R.string.wallet_relay))
                    }
                    ListItem(supportingContent = { Text(summary.walletKeyPrefix + "…") }) {
                        Text(stringResource(R.string.wallet))
                    }
                    summary.lud16?.let { address ->
                        ListItem(supportingContent = { Text(address) }) {
                            Text(stringResource(R.string.wallet_address))
                        }
                    }
                }
                if (summary != null) {
                    TextButton(enabled = !state.busy && !state.testing,
                        modifier = Modifier.padding(horizontal = 16.dp), onClick = { model.test() }) {
                        if (state.testing) androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(20.dp).loadingLabel(), strokeWidth = 2.dp)
                        Text(stringResource(R.string.wallet_test), if (state.testing) Modifier.padding(start = 8.dp) else Modifier)
                    }
                    state.testResult?.let { Text(it.text(language), Modifier.padding(16.dp).politeLiveRegion(), style = MaterialTheme.typography.bodyMedium) }
                    state.testedMethods?.let { nwcKeysendWarning(it, language) }?.let {
                        val warningColor = SuiteColors.warning(isSystemInDarkTheme())
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painterResource(R.drawable.warning_default), stringResource(R.string.warning), tint = warningColor)
                            Text(it, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium, color = warningColor)
                        }
                    }
                }
                state.error?.let {
                    Text(it.text(language), Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.error)
                }
                if (cameraDenied) Text(stringResource(R.string.wallet_camera_access), Modifier.padding(16.dp).politeLiveRegion(),
                    color = MaterialTheme.colorScheme.error)
                Text(stringResource(when {
                    summary != null -> R.string.wallet_connected_help
                    hasCamera -> R.string.wallet_connect_scan_help
                    else -> R.string.wallet_connect_help
                }),
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (summary != null) {
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 16.dp))
                    TextButton(enabled = !state.busy, modifier = Modifier.padding(horizontal = 16.dp),
                        onClick = { confirming = true }) {
                        Text(stringResource(R.string.wallet_disconnect), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (scanning) org.rainbrook.rainbrook.wallet.QrScanner(
        error = state.scanError?.text(language),
        onText = { text ->
            model.connectScanned(text) { scanning = false }.await()
        },
        onCancel = { scanning = false },
        onCameraFailure = { scanning = false; cameraDenied = true },
    )
    if (confirming) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.wallet_disconnect_question)) },
        confirmButton = {
            TextButton(onClick = { confirming = false; model.disconnect() }) {
                Text(stringResource(R.string.wallet_disconnect), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
fun boostSettingsModel(create: () -> org.rainbrook.rainbrook.boost.BoostSettingsModel): org.rainbrook.rainbrook.boost.BoostSettingsModel =
    androidx.lifecycle.viewmodel.compose.viewModel(factory = androidx.lifecycle.viewmodel.viewModelFactory {
        initializer { create() }
    })
