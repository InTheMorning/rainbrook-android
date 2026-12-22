package org.rainbrook.rainbrook.boost

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.core.content.edit
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoostSettingsStoreTest {
    @Test fun constructionRemovesTheStoredAppName() {
        val prefs = preferences()
        prefs.edit { putString("rainbrook.autoBoost.appName", "Old client") }
        BoostSettingsStore(prefs)
        assertFalse(prefs.contains("rainbrook.autoBoost.appName"))
    }

    private fun preferences() = RuntimeEnvironment.getApplication().getSharedPreferences("boost-test", Context.MODE_PRIVATE)
        .also { it.edit().clear().commit() }

    @Test fun emptyPreferencesGiveEveryBindingDefault() {
        val settings = BoostSettingsStore(preferences())
        val constants = boostSettingsConstants()
        val blocks = RelayBlockSelection()
        assertEquals(constants.defaultEnabled, settings.isEnabled)
        assertEquals(boostStoredAmountSats(null), settings.amountSats)
        assertEquals(boostStoredMinimumPlaySeconds(null), settings.minimumPlaySeconds)
        assertEquals("", settings.message)
        assertEquals("", settings.senderName)
        assertEquals(constants.defaultStationsAndLiveItems, settings.stationsAndLiveItems)
        assertEquals(constants.defaultEpisodesWithoutSongs, settings.episodesWithoutSongs)
        assertEquals(constants.defaultOncePerSongEachDay, settings.oncePerSongEachDay)
        assertEquals(blocks.music, settings.music)
        assertEquals(blocks.chapter, settings.chapter)
        assertEquals(blocks.podcast, settings.podcast)
        assertEquals(blocks.other, settings.other)
    }

    @Test fun storedNumbersAndNamesUseTheBindingAndWritesCutGraphemes() {
        val prefs = preferences()
        val settings = BoostSettingsStore(prefs)
        prefs.edit { putLong("rainbrook.autoBoost.amountSats", 0); putLong("rainbrook.autoBoost.minimumPlaySeconds", 601) }
        assertEquals(boostStoredAmountSats(0), settings.amountSats)
        assertEquals(boostStoredMinimumPlaySeconds(601), settings.minimumPlaySeconds)
        val text = "👩🏽‍🚀".repeat(205)
        settings.message = text
        settings.senderName = text
        assertEquals(boostCutMessage(text), settings.message)
        assertEquals(boostCutName(text), settings.senderName)
    }

    @Test fun switchAndFieldWritesSurviveANewStore() {
        val prefs = preferences()
        BoostSettingsStore(prefs).apply {
            isEnabled = true; amountSats = 250; minimumPlaySeconds = 42
            message = "Hello"; senderName = "Listener"
            stationsAndLiveItems = false; oncePerSongEachDay = false; episodesWithoutSongs = true
            music = false; chapter = true; podcast = true; other = true
        }
        val stored = BoostSettingsStore(prefs)
        assertTrue(stored.isEnabled)
        assertEquals(250L, stored.amountSats)
        assertEquals(42L, stored.minimumPlaySeconds)
        assertEquals("Hello", stored.message)
        assertEquals("Listener", stored.senderName)
        assertFalse(stored.stationsAndLiveItems)
        assertFalse(stored.oncePerSongEachDay)
        assertTrue(stored.episodesWithoutSongs)
        assertFalse(stored.music)
        assertTrue(stored.chapter)
        assertTrue(stored.podcast)
        assertTrue(stored.other)
    }

    @Test fun storeReplaysEachStoredLimitCase() {
        var count = 0
        caseSteps("limit").forEach { step ->
            val e = step.getJSONObject("event")
            if (e.getString("op") != "stored_limit") return@forEach
            val prefs = preferences()
            prefs.edit {
                if (!e.isNull("daily_sats")) putLong("rainbrook.dailyLimitSats", e.getLong("daily_sats"))
                putBoolean("rainbrook.dailyLimitOff", e.getBoolean("off"))
                if (!e.isNull("spent_sats")) putLong("rainbrook.spentSats", e.getLong("spent_sats"))
                if (!e.isNull("spent_day")) putString("rainbrook.spentDay", e.getString("spent_day"))
            }
            val today = e.getString("today")
            val clock = Clock.fixed(Instant.parse("${today}T12:00:00Z"), ZoneId.of("UTC"))
            val store = SpendingLimitStore(prefs, clock)
            val expected = step.getJSONObject("expected")
            val limit = expected.getJSONObject("limit")
            val daily = limit.getJSONObject("daily")
            assertEquals(today, store.today())
            assertEquals(expected.getLong("stored"), store.storedDailySats())
            assertEquals(SpendingLimit(
                if (daily.getString("type") == "sats") DailyLimit.Sats(daily.getLong("sats")) else DailyLimit.NoLimit,
                limit.getLong("spent_sats"), limit.getString("day")), store.limit(store.today()))
            count++
        }
        assertTrue(count > 0)
    }

    @Test fun noLimitKeepsTheAmountAndCustomUsesIt() {
        val prefs = preferences()
        val limits = SpendingLimitStore(prefs)
        limits.setDailyLimit(DailyLimit.Sats(750))
        limits.setDailyLimit(DailyLimit.NoLimit)
        assertEquals(750L, prefs.getLong("rainbrook.dailyLimitSats", 0))
        assertTrue(prefs.getBoolean("rainbrook.dailyLimitOff", false))
        val model = BoostSettingsModel(BoostSettingsStore(prefs), SpendingLimitStore(prefs), BoostOverrideStore(prefs))
        model.selectLimit(LimitChoice.Custom)
        assertEquals(BoostField("750"), model.state.value.customLimit)
        assertEquals(DailyLimit.Sats(750), limits.limit(limits.today()).daily)
        assertFalse(prefs.getBoolean("rainbrook.dailyLimitOff", true))
    }

    @Test fun dayUsesTheLocalCalendarAndSettingsDoNotWriteSpending() {
        val prefs = preferences()
        val clock = Clock.fixed(Instant.parse("2026-12-12T02:00:00Z"), ZoneId.of("America/Montreal"))
        val limits = SpendingLimitStore(prefs, clock)
        assertEquals(dayKey(2026, 12, 11), limits.today())
        limits.setDailyLimit(DailyLimit.Sats(500))
        limits.setDailyLimit(DailyLimit.NoLimit)
        assertFalse(prefs.contains("rainbrook.spentSats"))
        assertFalse(prefs.contains("rainbrook.spentDay"))
    }

    @Test fun theOpenSettingsModelGetsPaymentsAndTheLocalDayChange() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val prefs = preferences()
        val zone = ZoneId.of("America/Montreal")
        var time = Instant.parse("2026-12-12T04:59:59Z")
        val clock = object : Clock() {
            override fun instant() = time
            override fun getZone() = zone
            override fun withZone(zone: ZoneId) = fixed(time, zone)
        }
        val model = BoostSettingsModel(BoostSettingsStore(prefs), SpendingLimitStore(prefs, clock, context),
            BoostOverrideStore(prefs))
        val observation = launch { model.observeSpent() }
        testScheduler.runCurrent()
        assertEquals(0L, model.state.value.spentSats)

        SpendingLimitStore(prefs, clock).record(125)
        testScheduler.runCurrent()
        assertEquals(125L, model.state.value.spentSats)

        time = time.plusSeconds(1)
        context.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        testScheduler.runCurrent()
        assertEquals(0L, model.state.value.spentSats)
        observation.cancel()
    }

    @Test fun recordAddsSpentSatsAndANewDayStartsAgain() {
        val prefs = preferences()
        val limits = SpendingLimitStore(prefs)
        limits.record(100, "2026-12-12")
        limits.record(25, "2026-12-12")
        assertEquals(125L, limits.limit("2026-12-12").spentSats)
        assertEquals(125L, prefs.getLong("rainbrook.spentSats", 0))
        assertEquals("2026-12-12", prefs.getString("rainbrook.spentDay", null))
        limits.record(10, "2026-12-13")
        assertEquals(10L, limits.limit("2026-12-13").spentSats)
    }
}
