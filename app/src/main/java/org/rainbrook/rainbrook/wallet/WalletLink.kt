package org.rainbrook.rainbrook.wallet

import uniffi.musicindex_ffi.NwcWalletSummary

/** The step of a connection link that the app shows. No step holds the connection text, because it has the secret. */
sealed interface WalletLink {
    /** Asks to connect the wallet of the link. */
    data class Connect(val wallet: NwcWalletSummary) : WalletLink

    /** Asks to delete the connection to [stored]. */
    data class Replace(val stored: NwcWalletSummary) : WalletLink
    data object Connected : WalletLink
    data class NotConnected(val error: WalletError) : WalletLink

    val isQuestion: Boolean get() = this is Connect || this is Replace
}
