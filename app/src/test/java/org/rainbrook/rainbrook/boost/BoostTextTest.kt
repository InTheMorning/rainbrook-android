package org.rainbrook.rainbrook.boost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.musicindex_ffi.BoostResult
import uniffi.musicindex_ffi.BoostSkipReason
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

    @Test fun noWalletUsesTheBindingText() {
        assertEquals(boostNoWalletText(language), BoostText.NoWallet.text(language))
    }

    @Test fun lineKeepsTheText() {
        assertEquals("Paid", BoostText.Line("Paid").text(language))
    }

    @Test fun titledJoinsTheTitleAndText() {
        val text = boostNoWalletText(language)
        assertEquals("Track title. $text", BoostText.Titled("Track title", BoostText.NoWallet).text(language))
    }
}
