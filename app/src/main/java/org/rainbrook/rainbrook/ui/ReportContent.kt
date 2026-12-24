package org.rainbrook.rainbrook.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.BuildValues
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.about.AboutLinks
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.ReportKind
import uniffi.musicindex_ffi.ReportMessage
import uniffi.musicindex_ffi.ReportSubject
import uniffi.musicindex_ffi.StationKind
import uniffi.musicindex_ffi.StationRow
import uniffi.musicindex_ffi.StationState
import uniffi.musicindex_ffi.contentConcernLabel
import uniffi.musicindex_ffi.reportLabel
import uniffi.musicindex_ffi.reportMessage

internal val LocalReportContent = staticCompositionLocalOf<(ReportSubject) -> Unit> { {} }

/** Opens an email to the contact address with no prepared text (musicindex ADR 0164 R-EXPLICIT-8 item 3). */
internal val LocalContentConcern = staticCompositionLocalOf<() -> Unit> { {} }

/** The text of the dialog for a phone with no email app. */
private data class EmailFallback(val title: String, val text: String)

internal fun reportIntent(message: ReportMessage): Intent {
    val address = AboutLinks.REPORT_ADDRESS
    val subject = Uri.encode(message.subject)
    val body = Uri.encode(message.text)
    return Intent(Intent.ACTION_SENDTO, "mailto:$address?subject=$subject&body=$body".toUri())
}

internal fun contentConcernIntent() = Intent(Intent.ACTION_SENDTO, "mailto:${AboutLinks.REPORT_ADDRESS}".toUri())

internal fun LibraryItem.Track.reportSubject(title: String) =
    ReportSubject(if (group == MediumGroup.PODCAST) ReportKind.EPISODE else ReportKind.TRACK,
        title, feedGuid, trackGuid)

/** Gives the live item of a station from a feed. A typed station is not in the index, so it gives null. */
internal fun StationRow.reportSubject(): ReportSubject? = (kind as? StationKind.Feed)?.let { feed ->
    ReportSubject(ReportKind.LIVE_ITEM, name, feed.feedGuid, (state as? StationState.Ready)?.liveItemGuid)
}

@Composable
internal fun rememberCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text -> scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(text, text))) } }
    }
}

@Composable
internal fun ReportContent(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val language = stringResource(R.string.language_tag)
    var fallback by remember { mutableStateOf<EmailFallback?>(null) }
    val send = { intent: Intent, noEmailApp: EmailFallback ->
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            fallback = noEmailApp
        }
    }
    val report: (ReportSubject) -> Unit = { subject ->
        reportMessage(subject, BuildValues.current.version.orEmpty(), language)?.let { message ->
            send(reportIntent(message), EmailFallback(reportLabel(language),
                "${AboutLinks.REPORT_ADDRESS}\n\n${message.subject}\n\n${message.text}"))
        }
    }
    val contentConcern = {
        send(contentConcernIntent(), EmailFallback(contentConcernLabel(language), AboutLinks.REPORT_ADDRESS))
    }
    CompositionLocalProvider(LocalReportContent provides report, LocalContentConcern provides contentConcern,
        content = content)
    fallback?.let { (title, text) ->
        val copy = rememberCopyText()
        AlertDialog(
            onDismissRequest = { fallback = null },
            title = { Text(title) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { copy(text) }) { Text(stringResource(R.string.copy)) } },
            dismissButton = { TextButton(onClick = { fallback = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}
