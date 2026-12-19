package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.AutoBoostModel
import uniffi.musicindex_ffi.*

@Composable
fun BoostHistoryScreen(model: AutoBoostModel, onBack: () -> Unit) {
    val entries by model.history.collectAsState()
    val retrying by model.retrying.collectAsState()
    BoostPage(R.string.boost_history, onBack) {
        BoostHistoryList(entries, retrying, model::launchRetry)
    }
}

@Composable
fun BoostHistoryList(
    entries: List<BoostHistoryEntry>,
    retrying: Set<String>,
    onRetry: (String) -> Unit,
    openedEntryId: String? = null,
    closedRow: Boolean = false,
) {
    var listOpen by rememberSaveable { mutableStateOf(openedEntryId != null) }
    var openEntries by rememberSaveable { mutableStateOf(listOfNotNull(openedEntryId)) }
    var lastOpenedId by rememberSaveable { mutableStateOf(openedEntryId) }
    LaunchedEffect(openedEntryId) {
        if (openedEntryId != null && openedEntryId != lastOpenedId) {
            listOpen = true
            openEntries = openEntries + openedEntryId
        }
        lastOpenedId = openedEntryId
    }

    if (closedRow) {
        HistoryDisclosure(listOpen, { listOpen = !listOpen }) {
            Text(stringResource(R.string.boost_history), style = MaterialTheme.typography.titleMedium)
        }
        if (!listOpen) return
    }

    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (entries.isEmpty()) Text(stringResource(R.string.boost_history_empty), color = secondary)
        for (entry in entries) {
            key(entry.id) {
                val open = entry.id in openEntries
                HistoryDisclosure(open, {
                    openEntries = if (open) openEntries - entry.id else openEntries + entry.id
                }) {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall)
                    entry.artist?.let { Text(it, color = secondary) }
                    Text(dateFormat.format(Date(entry.dateSeconds * 1000)), color = secondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(when (entry.kind) {
                            BoostEntryKind.AUTO -> R.string.boost_history_auto
                            BoostEntryKind.MANUAL -> R.string.boost_history_manual
                        }))
                        Text(boostSatsText(LocalResources.current, entry.amountSats), Modifier.padding(start = 8.dp))
                    }
                    val result = boostEntryResult(entry)
                    HistoryResult(boostHistoryEntryMark(result), boostHistoryResultWords(entry), historyResultColor(result))
                }
                if (open) BoostHistoryParts(entry, entry.id in retrying) { onRetry(entry.id) }
                HorizontalDivider()
            }
        }
        Text(boostHistoryFooter(), color = secondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HistoryDisclosure(open: Boolean, onClick: () -> Unit, label: @Composable ColumnScope.() -> Unit) {
    val state = stringResource(if (open) R.string.boost_history_open else R.string.boost_history_closed)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = state }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), content = label)
        Icon(painterResource(R.drawable.chevron_right_default), null, Modifier.rotate(if (open) 90f else 0f))
    }
}

@Composable
private fun BoostHistoryParts(entry: BoostHistoryEntry, retrying: Boolean, onRetry: () -> Unit) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(start = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (part in entry.parts) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(part.name ?: stringResource(R.string.boost_history_recipient), style = MaterialTheme.typography.titleSmall)
                Text(boostSatsLabel(part.msat))
                val color = historyResultColor(when (part.result) {
                    BoostPaymentResult.CONFIRMED -> BoostEntryResult.CONFIRMED
                    BoostPaymentResult.FAILED -> BoostEntryResult.FAILED
                    BoostPaymentResult.UNKNOWN -> BoostEntryResult.NOT_KNOWN_YET
                })
                HistoryResult(boostHistoryPartMark(part.result), boostHistoryPartLabel(part.result), color)
                Text(historyPartKind(part), color = secondary)
                boostHistoryReasonText(part)?.let { Text(it, color = secondary) }
                if (part.attempts > 1) {
                    Text(pluralStringResource(R.plurals.boost_history_attempts, part.attempts.toInt(), part.attempts),
                        color = secondary)
                }
            }
        }
        entry.message?.takeIf { it.isNotEmpty() }?.let { Text(it) }
        if (boostEntryHasRetryableParts(entry)) {
            TextButton(onClick = onRetry, enabled = !retrying, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

@Composable
private fun HistoryResult(mark: String, words: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(mark, Modifier.clearAndSetSemantics {}, color = color)
        Text(words)
    }
}

@Composable
private fun historyResultColor(result: BoostEntryResult): Color = when (result) {
    BoostEntryResult.CONFIRMED -> MaterialTheme.colorScheme.onSurface
    BoostEntryResult.PARTLY_FAILED -> SuiteColors.warning(isSystemInDarkTheme())
    BoostEntryResult.FAILED -> SuiteColors.value("danger", isSystemInDarkTheme())
    BoostEntryResult.NOT_KNOWN_YET -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun historyPartKind(part: BoostPartResult): String = when (part.kind) {
    BoostPartKind.KEYSEND -> stringResource(R.string.boost_history_keysend)
    BoostPartKind.LIGHTNING_ADDRESS -> {
        val path = boostHistoryPathText(part)
        if (path == null) stringResource(R.string.boost_history_lightning_address)
        else stringResource(R.string.boost_history_lightning_address_path, path.lowercase())
    }
}
