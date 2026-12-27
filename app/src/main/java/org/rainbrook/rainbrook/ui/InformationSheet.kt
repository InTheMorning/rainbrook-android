package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import uniffi.musicindex_ffi.*

internal val LocalTrackInformation = staticCompositionLocalOf<(String, String, MediumGroup) -> Unit> { { _, _, _ -> } }
internal val LocalInformationTarget = staticCompositionLocalOf<(SearchListRowTarget) -> Unit> { {} }

/**
 * A bottom sheet with a centered title, a text button that closes it and content that scrolls, as on the iPhone
 * (ADR 0012 R-LOOK-8 item 2). [closeLabel] is **Done** for information and **Close** for the description of a page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TextSheet(title: String, closeLabel: Int, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        CenterAlignedTopAppBar(title = { SmallBarTitle(title, Modifier.semantics { heading() }) },
            actions = { TextButton(onClick = onClose) { Text(stringResource(closeLabel)) } },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun TrackInformationSheet(
    view: TrackInformationView,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onTarget: (SearchListRowTarget) -> Unit,
) {
    TextSheet(view.title, R.string.done, onClose) {
        when (val state = view.state) {
            is ListState.Failed -> {
                Text(state.text, Modifier.politeLiveRegion(), color = MaterialTheme.colorScheme.error)
                view.retryText?.let { TextButton(onClick = onRetry) { Text(it) } }
            }
            ListState.Idle -> {
                view.sheet?.let { InformationContent(it, onTarget) }
                view.emptyText?.let { Text(it, Modifier.politeLiveRegion()) }
            }
            ListState.Loading, is ListState.Paused -> {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).loadingLabel())
            }
        }
    }
}

@Composable
internal fun InformationContent(sheet: InformationSheet, onTarget: (SearchListRowTarget) -> Unit) {
    val uriHandler = LocalUriHandler.current
    val openUrl: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) }.getOrDefault(Unit) }
    Text(sheet.subjectTitle, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    sheet.links?.let { links ->
        InformationHeading(links.title)
        Column {
            for (link in links.rows) InformationLinkRow(link.label, link.url, link.copyText, openUrl, showsCopy = true)
            links.supportTitle?.let { InformationHeading(it, small = true) }
            for (link in links.supportLinks) InformationLinkRow(link.shownText, link.url, link.url, openUrl)
        }
    }
    sheet.payments?.let { InformationPaymentSection(it, onTarget) }
    sheet.credits?.let { credits ->
        InformationHeading(credits.title)
        for (credit in credits.rows) InformationCreditRow(credit, onTarget, openUrl)
    }
}

@Composable
private fun InformationHeading(title: String, small: Boolean = false) {
    Text(title, Modifier.padding(top = if (small) 0.dp else 8.dp).semantics { heading() },
        style = if (small) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge)
}

@Composable
private fun SecondaryText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun InformationLinkRow(
    label: String,
    url: String,
    copyText: String,
    openUrl: (String) -> Unit,
    showsCopy: Boolean = false,
) {
    val copy = rememberCopyText()
    val copyLabel = stringResource(R.string.copy)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp)
            .combinedClickable(role = Role.Button, onClick = { openUrl(url) }, onLongClick = { copy(copyText) })
            .semantics {
                customActions = listOf(CustomAccessibilityAction(copyLabel) {
                    copy(copyText)
                    true
                })
            }, contentAlignment = Alignment.CenterStart) {
            Text(label, color = MaterialTheme.colorScheme.primary)
        }
        if (showsCopy) {
            // Each row has a Copy button, so TalkBack also reads the link of the row.
            TextButton(onClick = { copy(copyText) }) {
                Text(copyLabel, Modifier.semantics { contentDescription = "$copyLabel, $label" })
            }
        }
    }
}

@Composable
private fun InformationPaymentSection(payments: InformationPayments, onTarget: (SearchListRowTarget) -> Unit) {
    InformationHeading(payments.title)
    payments.note?.let { SecondaryText(it) }
    payments.fromRelease?.let { SecondaryText(it) }
    for (block in payments.blocks) InformationPaymentBlock(block.label, block.routes, block.emptyText, payments)
    payments.timeSplitsTitle?.let { InformationHeading(it, small = true) }
    for (split in payments.timeSplits) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(split.rangeText, style = MaterialTheme.typography.labelLarge)
            when (val recipients = split.recipients) {
                is InformationSplitRecipients.Local ->
                    InformationPaymentBlock(split.blockLabel, recipients.routes, null, payments)
                is InformationSplitRecipients.Remote -> {
                    split.blockLabel?.let { SecondaryText(it) }
                    InformationRemoteSplit(recipients, onTarget)
                }
            }
        }
    }
}

@Composable
private fun InformationPaymentBlock(
    label: String?,
    routes: PaymentRoutes,
    emptyText: String?,
    payments: InformationPayments,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        label?.let { InformationHeading(it, small = true) }
        if (emptyText != null) SecondaryText(emptyText) else InformationRoutes(routes, payments)
    }
}

@Composable
private fun InformationRemoteSplit(split: InformationSplitRecipients.Remote, onTarget: (SearchListRowTarget) -> Unit) {
    val target = split.target
    val click = if (target == null) Modifier else Modifier.clickable(role = Role.Button) { onTarget(target) }
    Row(Modifier.fillMaxWidth().then(click).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        InformationArtwork(split.imageUrl, RowDotColor.TRACK)
        Column(Modifier.weight(1f)) {
            Text(split.title)
            split.artist?.let { SecondaryText(it) }
            SecondaryText(split.percentageText)
            split.remoteStartText?.let { SecondaryText(it) }
            split.statusText?.takeIf { it != split.title }?.let { SecondaryText(it) }
        }
    }
}

@Composable
private fun InformationCreditRow(
    credit: InformationCredit,
    onTarget: (SearchListRowTarget) -> Unit,
    openUrl: (String) -> Unit,
) {
    val target = credit.target
    val click = if (target == null) Modifier else Modifier.clickable(role = Role.Button) { onTarget(target) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).then(click).heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            credit.imageUrl?.let { InformationArtwork(it, RowDotColor.ARTIST) }
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // The binding puts the state word in the role text. A name with no link has no marker.
                    LinkStateMarker(LinkMarkerPresentation(credit.marker, credit.label, credit.helpText),
                        MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(credit.name)
                }
                credit.roleText?.let { SecondaryText(it) }
            }
        }
        val label = credit.npubLabel
        val url = credit.npubUrl
        if (label != null && url != null) TextButton(onClick = { openUrl(url) }) { Text(label) }
    }
}

@Composable
private fun InformationArtwork(url: String?, entity: RowDotColor) {
    TrackArtwork(url?.let { Cover(it, CoverSource.Index) }, CoverUse.Page, size = 48.dp,
        shape = MaterialTheme.shapes.small) {
        MarkPlaceholder(EntityColors.color(entity, androidx.compose.foundation.isSystemInDarkTheme()))
    }
}
