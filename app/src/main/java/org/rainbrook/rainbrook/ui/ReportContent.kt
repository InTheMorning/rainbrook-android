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
import uniffi.musicindex_ffi.reportLabel
import uniffi.musicindex_ffi.reportMessage

internal val LocalReportContent = staticCompositionLocalOf<(ReportSubject) -> Unit> { {} }

internal fun reportIntent(message: ReportMessage): Intent {
    val address = AboutLinks.REPORT_ADDRESS
    val subject = Uri.encode(message.subject)
    val body = Uri.encode(message.text)
    return Intent(Intent.ACTION_SENDTO, "mailto:$address?subject=$subject&body=$body".toUri())
}

internal fun LibraryItem.Track.reportSubject(title: String) =
    ReportSubject(if (group == MediumGroup.PODCAST) ReportKind.EPISODE else ReportKind.TRACK,
        title, feedGuid, trackGuid)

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
    var fallback by remember { mutableStateOf<ReportMessage?>(null) }
    val report: (ReportSubject) -> Unit = { subject ->
        reportMessage(subject, BuildValues.current.version.orEmpty(), language)?.let { message ->
            try {
                context.startActivity(reportIntent(message))
            } catch (_: ActivityNotFoundException) {
                fallback = message
            }
        }
    }
    CompositionLocalProvider(LocalReportContent provides report, content = content)
    fallback?.let { message ->
        val text = "${AboutLinks.REPORT_ADDRESS}\n\n${message.subject}\n\n${message.text}"
        val copy = rememberCopyText()
        AlertDialog(
            onDismissRequest = { fallback = null },
            title = { Text(reportLabel(language)) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { copy(text) }) { Text(stringResource(R.string.copy)) } },
            dismissButton = { TextButton(onClick = { fallback = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}
