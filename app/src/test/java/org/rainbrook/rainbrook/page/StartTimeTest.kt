package org.rainbrook.rainbrook.page

import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.push.objects
import org.rainbrook.rainbrook.push.readPushCases
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.StartTime
import uniffi.musicindex_ffi.startTimeText
import uniffi.musicindex_ffi.stationLiveNowText
import uniffi.musicindex_ffi.stationNextText
import uniffi.musicindex_ffi.stationStreamText

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StartTimeTest {
    @Test fun bindingCases() {
        for (case in readPushCases("musicindex.startTimeCases").getJSONArray("cases").objects()) {
            val language = case.getString("language")
            val start = case.optJSONObject("start")?.let {
                StartTime(it.getLong("start_unix"), it.getLong("now_unix"), it.getInt("start_offset_seconds"),
                    it.getInt("now_offset_seconds"), it.getString("clock"), it.getString("date"))
            }
            val actual = when (val text = case.optString("text")) {
                "" -> startTimeText(requireNotNull(start), language)
                "live_now" -> stationLiveNowText(language)
                "next" -> stationNextText(requireNotNull(start), language)
                "stream" -> stationStreamText(language)
                else -> error("Unknown text $text")
            }
            assertEquals(case.getString("name"), case.getString("expected"), actual)
        }
    }

    @Test fun startTimeFormatsTheClockAndDateForTheLocale() {
        val utc = TimeZone.getTimeZone("UTC")
        val start = Instant.parse("2027-01-02T21:00:00Z").epochSecond
        val now = Instant.parse("2026-12-31T12:00:00Z").epochSecond
        assertEquals(StartTime(start, now, 0, 0, "21:00", "Sat, 2 Jan"), PageDates.startTime(start, now, Locale.UK, utc))
        assertEquals(StartTime(start, now, 0, 0, "21:00", "sam. 2 janv."),
            PageDates.startTime(start, now, Locale.FRENCH, utc))
        assertEquals("21\u00A0h\u00A000", PageDates.startTime(start, now, Locale.CANADA_FRENCH, utc).clock)
    }

    @Test fun startAndNowUseTheirOwnOffsetsAcrossSummerTime() {
        val london = TimeZone.getTimeZone("Europe/London")
        val now = Instant.parse("2027-03-28T00:45:00Z").epochSecond
        val start = Instant.parse("2027-03-28T01:15:00Z").epochSecond
        val input = PageDates.startTime(start, now, Locale.UK, london)
        assertEquals(StartTime(start, now, 3600, 0, "02:15", "Sun, 28 Mar"), input)
        assertEquals("Today 02:15 · in 30 min", startTimeText(input, "en"))
    }
}
