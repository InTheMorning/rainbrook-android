package org.rainbrook.rainbrook.boost

import uniffi.musicindex_ffi.BoostResult
import uniffi.musicindex_ffi.BoostSkipReason
import uniffi.musicindex_ffi.boostNoWalletText
import uniffi.musicindex_ffi.boostRetryText
import uniffi.musicindex_ffi.boostSkipText
import uniffi.musicindex_ffi.boostStatusText

sealed interface BoostText {
    data class Status(val result: BoostResult) : BoostText
    data class Retry(val result: BoostResult) : BoostText
    data class Skip(val reason: BoostSkipReason) : BoostText
    data object NoWallet : BoostText
    data class Line(val text: String) : BoostText
    data class Titled(val title: String, val text: BoostText) : BoostText

    fun text(language: String): String? = when (this) {
        is Status -> boostStatusText(result, language)
        is Retry -> boostRetryText(result, language)
        is Skip -> boostSkipText(reason, language)
        NoWallet -> boostNoWalletText(language)
        is Line -> text
        is Titled -> text.text(language)?.let { "$title. $it" }
    }
}
