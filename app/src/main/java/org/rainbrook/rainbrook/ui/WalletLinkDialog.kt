package org.rainbrook.rainbrook.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.wallet.WalletError
import org.rainbrook.rainbrook.wallet.WalletLink

/** The questions and the result of a connection link. Only [onAccept] can change the stored wallet. */
@Composable
fun WalletLinkDialog(link: WalletLink, onAccept: (WalletLink) -> Unit, onClose: () -> Unit) {
    val title = when (link) {
        is WalletLink.Connect -> R.string.wallet_link_connect_question
        is WalletLink.Replace -> R.string.wallet_link_replace_question
        WalletLink.Connected -> R.string.wallet_link_connected
        is WalletLink.NotConnected ->
            if (link.error is WalletError.Connection) R.string.wallet_link_incorrect
            else R.string.wallet_link_not_connected
    }
    val text = when (link) {
        is WalletLink.Connect ->
            stringResource(R.string.wallet_link_connect_text, link.wallet.relayHost, link.wallet.walletKeyPrefix)
        is WalletLink.Replace ->
            stringResource(R.string.wallet_link_replace_text, link.stored.walletKeyPrefix, link.stored.relayHost)
        WalletLink.Connected -> null
        is WalletLink.NotConnected -> link.error.text(stringResource(R.string.language_tag))
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            when (link) {
                is WalletLink.Connect -> LinkButton(R.string.wallet_link_connect) { onAccept(link) }
                is WalletLink.Replace ->
                    LinkButton(R.string.wallet_link_replace, MaterialTheme.colorScheme.error) { onAccept(link) }
                WalletLink.Connected, is WalletLink.NotConnected -> LinkButton(android.R.string.ok, onClick = onClose)
            }
        },
        dismissButton = if (link.isQuestion) {
            { LinkButton(android.R.string.cancel, onClick = onClose) }
        } else null,
    )
}

@Composable
private fun LinkButton(text: Int, color: Color = Color.Unspecified, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(text), color = color) }
}
