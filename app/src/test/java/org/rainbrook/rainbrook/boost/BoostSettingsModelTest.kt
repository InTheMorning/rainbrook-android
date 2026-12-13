package org.rainbrook.rainbrook.boost

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

private class FakeSettings : BoostSettingsStorage {
    override var isEnabled = boostSettingsConstants().defaultEnabled
    override var amountSats = boostStoredAmountSats(null)
    override var message = ""
    override var senderName = ""
    override var appName = boostStoredAppName(null)
    override var minimumPlaySeconds = boostStoredMinimumPlaySeconds(null)
    override var stationsAndLiveItems = boostSettingsConstants().defaultStationsAndLiveItems
    override var oncePerSongEachDay = boostSettingsConstants().defaultOncePerSongEachDay
    override var music = RelayBlockSelection().music
    override var chapter = RelayBlockSelection().chapter
    override var podcast = RelayBlockSelection().podcast
    override var other = RelayBlockSelection().other
}

private class FakeLimit : SpendingLimitStorage {
    var stored = storedDailySats(null)
    var daily: DailyLimit = dailyLimitConstants().defaultDailyLimit
    var day = "2026-12-12"
    var spent = 0L
    override fun today() = "2026-12-12"
    override fun limit(today: String) = SpendingLimit(daily, spent, day)
    override fun storedDailySats() = stored
    override fun setDailyLimit(value: DailyLimit) {
        daily = value
        if (value is DailyLimit.Sats) stored = value.sats
    }
}

internal fun caseSteps(subject: String): List<JSONObject> {
    val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.${subject}Cases"))).readText()).getJSONArray("cases")
    return (0 until cases.length()).flatMap { i ->
        val steps = cases.getJSONObject(i).getJSONArray("steps")
        (0 until steps.length()).map(steps::getJSONObject)
    }
}

class BoostSettingsModelTest {
    @Test fun modelReplaysEveryFieldEditOfTheSettingsCases() {
        var count = 0
        caseSteps("settings").forEach { step ->
            val e = step.getJSONObject("event")
            val op = e.getString("op")
            if (op !in listOf("edit_amount", "edit_minimum_play_seconds", "edit_message", "edit_sender_name", "edit_app_name", "edit_daily_limit")) return@forEach
            val settings = FakeSettings()
            val limits = FakeLimit()
            if (op == "edit_amount") settings.amountSats = e.getLong("stored")
            if (op == "edit_minimum_play_seconds") settings.minimumPlaySeconds = e.getLong("stored")
            if (op == "edit_daily_limit") limits.stored = e.getLong("stored")
            val model = BoostSettingsModel(settings, limits)
            val before: Any = when (op) {
                "edit_amount" -> settings.amountSats
                "edit_minimum_play_seconds" -> settings.minimumPlaySeconds
                "edit_message" -> settings.message
                "edit_sender_name" -> settings.senderName
                "edit_app_name" -> settings.appName
                else -> limits.daily
            }
            val text = e.getString("text")
            val field = when (op) {
                "edit_amount" -> { model.editAmountSats(text); model.state.value.amountSats }
                "edit_minimum_play_seconds" -> { model.editMinimumPlaySeconds(text); model.state.value.minimumPlaySeconds }
                "edit_message" -> { model.editMessage(text); model.state.value.message }
                "edit_sender_name" -> { model.editSenderName(text); model.state.value.senderName }
                "edit_app_name" -> { model.editAppName(text); model.state.value.appName }
                else -> { model.selectLimit(LimitChoice.Custom); model.editCustomLimit(text); model.state.value.customLimit }
            }
            val actual: Any = when (op) {
                "edit_amount" -> settings.amountSats
                "edit_minimum_play_seconds" -> settings.minimumPlaySeconds
                "edit_message" -> settings.message
                "edit_sender_name" -> settings.senderName
                "edit_app_name" -> settings.appName
                else -> limits.daily
            }
            val expected = step.getJSONObject("expected")
            assertEquals(op, text, field.text)
            if (expected.has("valid")) {
                assertNull(op, field.error)
                val value: Any = when (op) {
                    "edit_amount", "edit_minimum_play_seconds" -> expected.getLong("valid")
                    "edit_daily_limit" -> DailyLimit.Sats(expected.getLong("valid"))
                    else -> expected.getString("valid")
                }
                assertEquals(op, value, actual)
            } else {
                assertEquals(op, expected.getString("invalid"), field.error)
                assertEquals(op, if (op == "edit_daily_limit") DailyLimit.Sats(e.getLong("stored")) else before, actual)
            }
            count++
        }
        assertTrue(count > 0)
    }

    @Test fun switchesAndChoicesStoreDuringTheCall() {
        val settings = FakeSettings()
        val limits = FakeLimit()
        val model = BoostSettingsModel(settings, limits)
        model.setIsEnabled(true); assertTrue(settings.isEnabled)
        model.setStationsAndLiveItems(false); assertFalse(settings.stationsAndLiveItems)
        model.setOncePerSongEachDay(false); assertFalse(settings.oncePerSongEachDay)
        model.setMusic(false); assertFalse(settings.music)
        model.setChapter(true); assertTrue(settings.chapter)
        model.setPodcast(true); assertTrue(settings.podcast)
        model.setOther(true); assertTrue(settings.other)
        model.choices.forEach { model.selectLimit(LimitChoice.Amount(it)); assertEquals(DailyLimit.Sats(it), limits.daily) }
        model.selectLimit(LimitChoice.NoLimit); assertEquals(DailyLimit.NoLimit, limits.daily)
        model.selectLimit(LimitChoice.Custom); assertEquals(DailyLimit.Sats(limits.stored), limits.daily)
    }

    @Test fun customStaysSelectedWhenItsAmountIsAListChoice() {
        val model = BoostSettingsModel(FakeSettings(), FakeLimit())
        model.selectLimit(LimitChoice.Custom)
        model.editCustomLimit(model.choices.first().toString())
        assertEquals(LimitChoice.Custom, model.state.value.limitChoice)
    }

    @Test fun invalidEditsKeepTheLastValidValueAndDraftUntilThePageOpensAgain() {
        val settings = FakeSettings()
        val model = BoostSettingsModel(settings, FakeLimit())
        model.editAmountSats("250")
        model.editAmountSats("0")
        assertEquals(250L, settings.amountSats)
        assertEquals("0", model.state.value.amountSats.text)
        assertEquals("Enter 1 to 100,000 sats. The amount stays 250 sats.", model.state.value.amountSats.error)
        model.openBoosts()
        assertEquals(BoostField("250"), model.state.value.amountSats)
    }

    @Test fun sentTodayUsesTheBindingDayResetWithoutWritingSpending() {
        val limits = FakeLimit().apply { spent = 500; day = "2026-12-11" }
        val model = BoostSettingsModel(FakeSettings(), limits)
        assertEquals(0L, model.state.value.spentSats)
        limits.day = limits.today()
        model.refreshSpent()
        assertEquals(500L, model.state.value.spentSats)
        assertEquals(500L, limits.spent)
    }
}
