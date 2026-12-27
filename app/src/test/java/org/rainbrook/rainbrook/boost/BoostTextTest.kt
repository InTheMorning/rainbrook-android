package org.rainbrook.rainbrook.boost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.musicindex_ffi.AutoBoostAmount
import uniffi.musicindex_ffi.BoostOverrideTarget
import uniffi.musicindex_ffi.BoostResult
import uniffi.musicindex_ffi.BoostSkipReason
import uniffi.musicindex_ffi.autoBoostLineAfter
import uniffi.musicindex_ffi.autoBoostLineBefore
import uniffi.musicindex_ffi.boostNoWalletText
import uniffi.musicindex_ffi.boostRetryText
import uniffi.musicindex_ffi.boostSkipText
import uniffi.musicindex_ffi.boostStatusText

class BoostTextTest {
    private val language = "en"
    private val result = BoostResult(paidMsat = 1_000, unknownMsat = 0, paidParts = 1, unknownParts = 0, totalParts = 1)

    @Test fun statusAndRetryUseTheBindingResult() {
        assertEquals(boostStatusText(result, language), BoostText.Status(result).text(language))
        assertEquals(boostRetryText(result, language), BoostText.Retry(result).text(language))
    }

    @Test fun skipUsesTheBindingReason() {
        val reason = BoostSkipReason.TooShort(10)
        assertEquals(requireNotNull(boostSkipText(reason, language)), BoostText.Skip(reason).text(language))
    }

    @Test fun skipWithoutTextReturnsNull() {
        val skip = BoostText.Skip(BoostSkipReason.NoTrack)
        assertNull(skip.text(language))
        assertNull(BoostText.Titled("Track title", skip).text(language))
    }

    // On 2026-12-27 the playback log had the class name and the object hash of the reason.
    @Test fun eachSkipReasonHasItsLogName() {
        assertEquals(
            listOf("disabled", "noTrack", "noPayload", "alreadyPaid", "outOfScope", "songPaidToday", "tooShort",
                "overDailyLimit", "nothingToPay", "never"),
            listOf(BoostSkipReason.Disabled, BoostSkipReason.NoTrack, BoostSkipReason.NoPayload,
                BoostSkipReason.AlreadyPaid, BoostSkipReason.OutOfScope, BoostSkipReason.SongPaidToday,
                BoostSkipReason.TooShort(10), BoostSkipReason.OverDailyLimit(0), BoostSkipReason.NothingToPay,
                BoostSkipReason.Never(BoostOverrideTarget.Station("id"))).map(::boostSkipLogName),
        )
    }

    @Test fun noWalletUsesTheBindingText() {
        assertEquals(boostNoWalletText(language), BoostText.NoWallet.text(language))
    }

    @Test fun beforeAndAfterUseTheBindingText() {
        val amount = AutoBoostAmount.Amount(100)
        val recipients = listOf("Artist")
        val before = BoostText.Before(true, amount, true, 4.0, 8.0)
        val after = BoostText.After("Track title", 100, recipients, result)
        for (tag in listOf("en", "fr-CA")) {
            assertEquals(requireNotNull(autoBoostLineBefore(true, amount, true, 4.0, 8.0, tag)), before.text(tag))
            assertEquals(autoBoostLineAfter("Track title", 100, recipients, result, tag), after.text(tag))
        }
    }

    @Test fun beforeWithoutTextReturnsNull() {
        assertNull(BoostText.Before(true, AutoBoostAmount.Amount(100), null, 4.0, 8.0).text(language))
    }

    @Test fun titledJoinsTheTitleAndText() {
        val text = boostNoWalletText(language)
        assertEquals("Track title. $text", BoostText.Titled("Track title", BoostText.NoWallet).text(language))
    }
}
