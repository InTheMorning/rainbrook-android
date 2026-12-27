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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.AutoBoostModel
import org.rainbrook.rainbrook.page.PageDates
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
    val tag = stringResource(R.string.language_tag)
    val locale = labelLocale()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (closedRow) 8.dp else 0.dp)) {
        if (entries.isEmpty()) {
            val empty = stringResource(R.string.boost_history_empty)
            if (closedRow) Text(empty, color = secondary) else CardText(empty)
        }
        for ((index, entry) in entries.withIndex()) {
            key(entry.id) {
                val open = entry.id in openEntries
                val row: @Composable () -> Unit = {
                    HistoryDisclosure(open, {
                        openEntries = if (open) openEntries - entry.id else openEntries + entry.id
                    }, inCard = !closedRow) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        entry.artist?.let { Text(it, color = secondary) }
                        Text(PageDates.dateTime(entry.dateSeconds, locale), color = secondary)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(when (entry.kind) {
                                BoostEntryKind.AUTO -> R.string.boost_history_auto
                                BoostEntryKind.MANUAL -> R.string.boost_history_manual
                            }), if (closedRow) Modifier else Modifier.weight(1f))
                            Text(boostSatsText(entry.amountSats, tag), Modifier.padding(start = 8.dp)
                                .then(if (closedRow) Modifier else Modifier.weight(1f, fill = false)))
                        }
                        val result = boostEntryResult(entry)
                        HistoryResult(boostHistoryEntryMark(result), boostHistoryResultWords(entry, tag), historyResultColor(result))
                    }
                    if (open) BoostHistoryParts(entry, entry.id in retrying, inCard = !closedRow) { onRetry(entry.id) }
                }
                if (closedRow) {
                    row()
                    HorizontalDivider()
                } else CardRow(first = index == 0, last = index == entries.lastIndex, content = row)
            }
        }
        if (closedRow) Text(boostHistoryFooter(tag), color = secondary, style = MaterialTheme.typography.bodySmall)
    }
    if (!closedRow) CardFooter(boostHistoryFooter(tag))
}

@Composable
private fun HistoryDisclosure(open: Boolean, onClick: () -> Unit, inCard: Boolean = false, label: @Composable ColumnScope.() -> Unit) {
    val state = stringResource(if (open) R.string.state_open else R.string.state_closed)
    val layout = if (inCard) Modifier.cardRowContent()
        else Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp)
    Row(
        Modifier.clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = state }.then(layout),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), content = label)
        Icon(painterResource(R.drawable.chevron_right_default), null, Modifier.rotate(if (open) 90f else 0f))
    }
}

@Composable
private fun BoostHistoryParts(entry: BoostHistoryEntry, retrying: Boolean, inCard: Boolean, onRetry: () -> Unit) {
    val tag = stringResource(R.string.language_tag)
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val inset = if (inCard) Modifier.padding(horizontal = CARD_INSET) else Modifier.padding(start = 16.dp)
    Column(inset.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (part in entry.parts) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(part.name ?: stringResource(R.string.boost_history_recipient), style = MaterialTheme.typography.titleSmall)
                Text(boostSatsLabel(part.msat, tag))
                val color = historyResultColor(when (part.result) {
                    BoostPaymentResult.CONFIRMED -> BoostEntryResult.CONFIRMED
                    BoostPaymentResult.FAILED -> BoostEntryResult.FAILED
                    BoostPaymentResult.UNKNOWN -> BoostEntryResult.NOT_KNOWN_YET
                })
                HistoryResult(boostHistoryPartMark(part.result), boostHistoryPartLabel(part.result, tag), color)
                Text(boostHistoryPathText(part, tag), color = secondary)
                boostHistoryReasonText(part, tag)?.let { Text(it, color = secondary) }
                if (part.attempts > 1) {
                    Text(pluralStringResource(R.plurals.boost_history_attempts, part.attempts.toInt(), part.attempts),
                        color = secondary)
                }
            }
        }
        entry.message?.takeIf { it.isNotEmpty() }?.let { Text(it) }
        if (boostEntryHasRetryableParts(entry)) {
            val size = if (inCard) Modifier.fillMaxWidth().heightIn(min = 52.dp)
                else Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            TextButton(onClick = onRetry, enabled = !retrying, modifier = size) {
                Text(stringResource(R.string.retry), if (inCard) Modifier.fillMaxWidth() else Modifier)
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
