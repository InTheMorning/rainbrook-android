package org.rainbrook.rainbrook.boost

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.rainbrook.rainbrook.push.objects
import org.rainbrook.rainbrook.push.readPushCases
import uniffi.musicindex_ffi.AutoBoostAmount
import uniffi.musicindex_ffi.BoostOverrideTarget
import uniffi.musicindex_ffi.BoostResult
import uniffi.musicindex_ffi.BoostSkipReason
import uniffi.musicindex_ffi.autoBoostLineAfter
import uniffi.musicindex_ffi.autoBoostLineBefore
import uniffi.musicindex_ffi.boostNoWalletText
import uniffi.musicindex_ffi.boostRetryText
import uniffi.musicindex_ffi.boostSkipLogName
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

    @Test fun skipLogNameCases() {
        for (case in readPushCases("musicindex.boostStatusTextCases").getJSONArray("cases").objects()) {
            for (step in case.getJSONArray("steps").objects()) {
                val event = step.getJSONObject("event")
                if (event.getString("op") != "skip_log_name") continue
                assertEquals(case.getString("name"), step.getString("expected"),
                    boostSkipLogName(skipReason(event.getJSONObject("reason"))))
            }
        }
    }

    private fun skipReason(reason: JSONObject): BoostSkipReason = when (reason.getString("type")) {
        "disabled" -> BoostSkipReason.Disabled
        "no_track" -> BoostSkipReason.NoTrack
        "no_payload" -> BoostSkipReason.NoPayload
        "already_paid" -> BoostSkipReason.AlreadyPaid
        "out_of_scope" -> BoostSkipReason.OutOfScope
        "song_paid_today" -> BoostSkipReason.SongPaidToday
        "too_short" -> BoostSkipReason.TooShort(reason.getLong("minimum_seconds"))
        "over_daily_limit" -> BoostSkipReason.OverDailyLimit(reason.getLong("remaining_sats"))
        "nothing_to_pay" -> BoostSkipReason.NothingToPay
        "never" -> {
            val target = reason.getJSONObject("target")
            BoostSkipReason.Never(when (target.getString("type")) {
                "release" -> BoostOverrideTarget.Release(target.getString("feed_guid"))
                "station" -> BoostOverrideTarget.Station(target.getString("id"))
                else -> error("Unknown boost override target.")
            })
        }
        else -> error("Unknown BoostSkipReason type.")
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
