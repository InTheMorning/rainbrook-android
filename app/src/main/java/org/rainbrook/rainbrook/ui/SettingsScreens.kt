package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.wallet.text
import uniffi.musicindex_ffi.nwcKeysendWarning
import androidx.lifecycle.viewmodel.initializer
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayButtonAction
import org.rainbrook.rainbrook.player.SeekBarStyle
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.BuildValues
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.SettingsRows
import org.rainbrook.rainbrook.player.DownloadSettingsStore
import org.rainbrook.rainbrook.player.QueueSettingsStore
import org.rainbrook.rainbrook.player.StreamQuality
import org.rainbrook.rainbrook.search.SavedFilterEditor
import org.rainbrook.rainbrook.search.savedFilterRowValue
import uniffi.musicindex_ffi.DownloadSettings
import uniffi.musicindex_ffi.downloadSettingsView
import uniffi.musicindex_ffi.liveStatement

@Composable
fun SettingsRoot(
    listState: LazyListState,
    savedFilterText: String,
    walletState: org.rainbrook.rainbrook.wallet.WalletState,
    autoBoostEnabled: Boolean,
    downloadSettings: DownloadSettings,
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
    onNotifications: () -> Unit = {},
) {
    val context = LocalContext.current
    val settings = remember(context) { QueueSettingsStore(context) }
    val streamQuality = selectedStreamQuality(settings)
    val libraryValue = downloadSettingsView(downloadSettings, stringResource(R.string.language_tag)).libraryValue
    Column(Modifier.fillMaxSize()) {
        RootBar(Destination.Settings)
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
                                libraryValue)
                            Page.Playback -> SettingsRow(index, count, R.drawable.play_arrow_default,
                                R.string.playback, onPlayback, streamQualityLabel(streamQuality))
                            Page.SavedFilter -> {
                                SettingsRow(index, count, R.drawable.filter_list_default, R.string.saved_filter,
                                    onSavedFilter, savedFilterRowValue(savedFilterText) ?: stringResource(R.string.saved_filter_off))
                                Surface(shape = ListItemDefaults.segmentedShapes(index + 1, count).shape,
                                    color = MaterialTheme.colorScheme.surfaceContainer) {
                                    SettingsSwitchRow(stringResource(R.string.show_explicit_content), showExplicit,
                                        icon = R.drawable.visibility_default, onChange = onShowExplicit)
                                }
                            }
                            Page.Notifications -> SettingsRow(index, count, R.drawable.notifications_default,
                                R.string.notifications, onNotifications)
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

@Composable
fun DiagnosticsScreen(onBack: () -> Unit, onPlaybackLog: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            PageBar(stringResource(R.string.diagnostics), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                CardRow { CardLinkRow(stringResource(R.string.playback_log), onPlaybackLog) }
            }
        }
    }
}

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
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            PageBar(stringResource(R.string.saved_filter), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                CardRow(last = errors.isEmpty() && warnings.isEmpty()) {
                    CardTextField(
                        value = state.text,
                        onValueChange = editor::edit,
                        modifier = Modifier.semantics {
                            if (errors.isNotEmpty()) error(errors.joinToString("\n"))
                        },
                        placeholder = example,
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
                }
                errors.forEachIndexed { index, error ->
                    CardRow(first = false, last = index == errors.lastIndex && warnings.isEmpty()) {
                        Box(Modifier.cardRowContent(), contentAlignment = Alignment.CenterStart) {
                            Text(error, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                // The warning color with an icon, so the color is not the only sign (musicindex ADR 0068 R-STATUS-1).
                val warningColor = SuiteColors.warning(isSystemInDarkTheme())
                warnings.forEachIndexed { index, warning ->
                    CardRow(first = false, last = index == warnings.lastIndex) {
                        Row(Modifier.cardRowContent(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painterResource(R.drawable.warning_default),
                                stringResource(R.string.warning),
                                Modifier.size(20.dp),
                                tint = warningColor,
                            )
                            Text(warning, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium, color = warningColor)
                        }
                    }
                }
                CardFooter(stringResource(R.string.saved_filter_help))
                if (savedFilterRowValue(savedText) != null) {
                    CardRow {
                        SettingsSwitchRow(stringResource(R.string.saved_filter_public_playlists),
                            publicPlaylists, onChange = editor::setPublicPlaylists)
                    }
                }
            }
        }
    }
}

/** A switch row. With [icon], the row has the space and the icon of a row of the Settings root. */
@Composable
internal fun SettingsSwitchRow(label: String, checked: Boolean, help: String? = null, icon: Int? = null,
    enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val rowLayout = if (icon == null) Modifier.cardRowContent()
        else Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp)
    val color = MaterialTheme.colorScheme.onSurface
    Row(Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange).then(rowLayout),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            SettingsIcon(icon)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = if (icon == null) 8.dp else 0.dp)) {
            Text(label, color = if (enabled) Color.Unspecified else color.copy(alpha = 0.38f))
            if (help != null) Text(help, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(modifier = Modifier.clearAndSetSemantics {}, checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

@Composable
fun LibrarySettingsScreen(store: DownloadSettingsStore, onBack: () -> Unit) {
    val settings by store.settings.collectAsState()
    val view = downloadSettingsView(settings, stringResource(R.string.language_tag))
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            PageBar(stringResource(R.string.destination_library), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                listOf(false to view.music, true to view.podcasts).forEach { (podcasts, group) ->
                    ReleaseSectionHeading(group.heading)
                    CardRow(last = false) {
                        SettingsSwitchRow(group.autoDownloadLabel, group.autoDownload, group.autoDownloadHelp) {
                            store.set(podcasts, autoDownload = it)
                        }
                    }
                    CardRow(first = false) {
                        SettingsSwitchRow(group.wifiOnlyLabel, group.wifiOnly) {
                            store.set(podcasts, wifiOnly = it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val endAction by PlaybackCenter.endAction.collectAsState()
    val playButtonAction by PlaybackCenter.playButtonAction.collectAsState()
    val seekBarStyle by PlaybackCenter.seekBarStyle.collectAsState()
    val context = LocalContext.current
    val language = stringResource(R.string.language_tag)
    val settings = remember(context) { QueueSettingsStore(context) }
    val quality = selectedStreamQuality(settings)
    var chime by remember(settings) { mutableStateOf(settings.chimeWhileConnecting()) }
    var bufferSeconds by remember(settings) { mutableStateOf(settings.hlsBufferSeconds()) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            PageBar(stringResource(R.string.playback), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                CardRow(last = false) {
                    SettingsSwitchRow(stringResource(R.string.chime_while_connecting), chime,
                        stringResource(R.string.chime_while_connecting_help)) {
                        chime = it
                        settings.setChimeWhileConnecting(it)
                    }
                }
                CardRow(first = false, last = false) {
                    CardMenuRow(stringResource(R.string.queue_end_action), endAction, QueueEndAction.entries,
                        choiceLabel = { queueEndActionLabel(it, language) },
                        help = stringResource(R.string.queue_end_help), onSelect = PlaybackCenter::setEndAction)
                }
                CardRow(first = false, last = false) {
                    CardMenuRow(stringResource(R.string.play_button), playButtonAction, PlayButtonAction.entries,
                        choiceLabel = { it.label() }, help = stringResource(R.string.play_button_help),
                        onSelect = PlaybackCenter::setPlayButtonAction)
                }
                CardRow(first = false, last = false) {
                    CardMenuRow(stringResource(R.string.seek_bar), seekBarStyle, SeekBarStyle.entries,
                        choiceLabel = { seekBarStyleLabel(it) }, help = stringResource(R.string.seek_bar_help),
                        onSelect = PlaybackCenter::setSeekBarStyle)
                }
                CardRow(first = false, last = false) {
                    CardMenuRow(stringResource(R.string.playback_stream_quality), quality, StreamQuality.entries,
                        choiceLabel = { streamQualityLabel(it) }, help = stringResource(R.string.playback_stream_quality_help),
                        onSelect = settings::setStreamQuality)
                }
                CardRow(first = false) {
                    CardMenuRow(stringResource(R.string.playback_hls_buffer), bufferSeconds, QueueSettingsStore.HLS_BUFFER_CHOICES,
                        choiceLabel = { pluralStringResource(R.plurals.playback_buffer_seconds, it, it) },
                        help = stringResource(R.string.playback_hls_buffer_help)) {
                        settings.setHlsBufferSeconds(it)
                        bufferSeconds = it
                    }
                }
            }
        }
    }
}

@Composable
private fun seekBarStyleLabel(style: SeekBarStyle): String = stringResource(when (style) {
    SeekBarStyle.COLORS -> R.string.seek_bar_colors
    SeekBarStyle.PLAIN -> R.string.seek_bar_plain
})

@Composable
private fun selectedStreamQuality(settings: QueueSettingsStore): StreamQuality {
    var quality by remember(settings) { mutableStateOf(settings.streamQuality()) }
    DisposableEffect(settings) {
        val stopObserving = settings.observeStreamQuality { quality = it }
        onDispose(stopObserving)
    }
    return quality
}

@Composable
private fun streamQualityLabel(quality: StreamQuality): String = stringResource(when (quality) {
    StreamQuality.HIGH -> R.string.playback_quality_high
    StreamQuality.MEDIUM -> R.string.playback_quality_medium
    StreamQuality.LOW -> R.string.playback_quality_low
})

@Composable
fun PlaybackLogScreen(onBack: () -> Unit) {
    val entries by PlaybackCenter.log.collectAsState()
    val text = remember(entries) { PlaybackCenter.logText() }
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PageBar(stringResource(R.string.playback_log), onBack, actions = {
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
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            PageBar(stringResource(R.string.wallet), onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                if (state.busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().loadingLabel())
                val summary = state.summary
                val keysendWarning = state.testedMethods?.let { nwcKeysendWarning(it, language) }
                val hasError = state.error != null || cameraDenied
                val actionColor = if (state.busy) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    else MaterialTheme.colorScheme.primary
                if (summary == null) {
                    CardRow(last = !hasCamera && !hasError) {
                        CardActionRow(enabled = !state.busy, onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = clipboard.primaryClip
                            val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context).toString() else ""
                            model.connect(text)
                        }) { Text(stringResource(R.string.wallet_paste), color = actionColor) }
                    }
                    if (hasCamera) CardRow(first = false, last = !hasError) {
                        CardActionRow(enabled = !state.busy, onClick = {
                            cameraDenied = false
                            if (androidx.core.content.ContextCompat.checkSelfPermission(context,
                                    android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                model.clearScanError()
                                scanning = true
                            } else {
                                cameraPermission.launch(android.Manifest.permission.CAMERA)
                            }
                        }) { Text(stringResource(R.string.wallet_scan), color = actionColor) }
                    }
                } else {
                    CardRow(last = false) {
                        WalletSummaryRow(stringResource(R.string.wallet_relay), summary.relayHost)
                    }
                    CardRow(first = false, last = false) {
                        WalletSummaryRow(stringResource(R.string.wallet), summary.walletKeyPrefix + "…")
                    }
                    summary.lud16?.let { address ->
                        CardRow(first = false, last = false) {
                            WalletSummaryRow(stringResource(R.string.wallet_address), address)
                        }
                    }
                    CardRow(first = false, last = state.testResult == null && keysendWarning == null && !hasError) {
                        CardActionRow(enabled = !state.busy && !state.testing, onClick = { model.test() }) {
                            if (state.testing) androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(20.dp).loadingLabel(), strokeWidth = 2.dp)
                            val color = if (state.testing) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else actionColor
                            Text(stringResource(R.string.wallet_test), color = color)
                        }
                    }
                    state.testResult?.let {
                        CardRow(first = false, last = keysendWarning == null && !hasError) {
                            WalletStatusRow(it.text(language), MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    keysendWarning?.let {
                        CardRow(first = false, last = !hasError) {
                            val warningColor = SuiteColors.warning(isSystemInDarkTheme())
                            Row(Modifier.cardRowContent(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(R.drawable.warning_default), stringResource(R.string.warning), tint = warningColor)
                                Text(it, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium, color = warningColor)
                            }
                        }
                    }
                }
                state.error?.let {
                    CardRow(first = false, last = !cameraDenied) {
                        WalletStatusRow(it.text(language), MaterialTheme.colorScheme.error)
                    }
                }
                if (cameraDenied) CardRow(first = false) {
                    WalletStatusRow(stringResource(R.string.wallet_camera_access), MaterialTheme.colorScheme.error)
                }
                CardFooter(stringResource(when {
                    summary != null -> R.string.wallet_connected_help
                    hasCamera -> R.string.wallet_connect_scan_help
                    else -> R.string.wallet_connect_help
                }))
                if (summary != null) CardRow(modifier = Modifier.padding(top = 8.dp)) {
                    CardActionRow(enabled = !state.busy, onClick = { confirming = true }) {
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
private fun WalletSummaryRow(label: String, value: String) {
    Column(Modifier.cardRowContent(), verticalArrangement = Arrangement.Center) {
        Text(label)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WalletStatusRow(text: String, color: Color) {
    Box(Modifier.cardRowContent(), contentAlignment = Alignment.CenterStart) {
        Text(text, Modifier.politeLiveRegion(), style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
fun boostSettingsModel(create: () -> org.rainbrook.rainbrook.boost.BoostSettingsModel): org.rainbrook.rainbrook.boost.BoostSettingsModel =
    androidx.lifecycle.viewmodel.compose.viewModel(factory = androidx.lifecycle.viewmodel.viewModelFactory {
        initializer { create() }
    })
