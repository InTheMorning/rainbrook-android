package org.rainbrook.rainbrook.boost

import uniffi.musicindex_ffi.BoostResult
import uniffi.musicindex_ffi.BoostSkipReason
import uniffi.musicindex_ffi.AutoBoostAmount
import uniffi.musicindex_ffi.autoBoostLineAfter
import uniffi.musicindex_ffi.autoBoostLineBefore
import uniffi.musicindex_ffi.boostNoWalletText
import uniffi.musicindex_ffi.boostRetryText
import uniffi.musicindex_ffi.boostSkipText
import uniffi.musicindex_ffi.boostStatusText

sealed interface BoostText {
    data class Status(val result: BoostResult) : BoostText
    data class Retry(val result: BoostResult) : BoostText
    data class Skip(val reason: BoostSkipReason) : BoostText
    data object NoWallet : BoostText
    data class Before(
        val enabled: Boolean,
        val amount: AutoBoostAmount,
        val hasValue: Boolean?,
        val playedSeconds: Double,
        val thresholdSeconds: Double,
    ) : BoostText
    data class After(val title: String, val sats: Long, val recipients: List<String>, val result: BoostResult) : BoostText
    data class Titled(val title: String, val text: BoostText) : BoostText

    fun text(language: String): String? = when (this) {
        is Status -> boostStatusText(result, language)
        is Retry -> boostRetryText(result, language)
        is Skip -> boostSkipText(reason, language)
        NoWallet -> boostNoWalletText(language)
        is Before -> autoBoostLineBefore(enabled, amount, hasValue, playedSeconds, thresholdSeconds, language)
        is After -> autoBoostLineAfter(title, sats, recipients, result, language)
        is Titled -> text.text(language)?.let { "$title. $it" }
    }
}
