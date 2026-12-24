package org.rainbrook.rainbrook.boost

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

internal class FakeSettings : BoostSettingsStorage {
    override var isEnabled = boostSettingsConstants().defaultEnabled
    override var amountSats = boostStoredAmountSats(null)
    override var message = ""
    override var senderName = ""
    override var minimumPlaySeconds = boostStoredMinimumPlaySeconds(null)
    override var stationsAndLiveItems = boostSettingsConstants().defaultStationsAndLiveItems
    override var episodesWithoutSongs = boostSettingsConstants().defaultEpisodesWithoutSongs
    override var oncePerSongEachDay = boostSettingsConstants().defaultOncePerSongEachDay
    override var music = RelayBlockSelection().music
    override var chapter = RelayBlockSelection().chapter
    override var podcast = RelayBlockSelection().podcast
    override var other = RelayBlockSelection().other
}

internal class FakeLimit : SpendingLimitStorage {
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
    override fun record(sats: Long, day: String) {
        val updated = spendingLimitRecording(limit(day), sats, day)
        spent = updated.spentSats
        this.day = updated.day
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
    @Test fun fieldErrorsUseTheBindingTextInTheRequestedLanguage() {
        val longText = "a".repeat(201)
        for (tag in listOf("en", "fr-CA")) {
            assertEquals((boostEditAmount("0", 250, tag) as BoostNumberEdit.Invalid).text,
                BoostFieldError.Amount("0", 250).text(tag))
            assertEquals((boostEditMinimumPlaySeconds("-1", 30, tag) as BoostNumberEdit.Invalid).text,
                BoostFieldError.MinimumPlaySeconds("-1", 30).text(tag))
            assertEquals((boostEditDailyLimit("0", 5000, tag) as BoostNumberEdit.Invalid).text,
                BoostFieldError.DailyLimit("0", 5000).text(tag))
            assertEquals((boostEditMessage(longText, tag) as BoostTextEdit.Invalid).text,
                BoostFieldError.Message(longText).text(tag))
            assertEquals((boostEditSenderName(longText, tag) as BoostTextEdit.Invalid).text,
                BoostFieldError.SenderName(longText).text(tag))
        }
    }

    @Test fun modelAndStateHaveNoAppNameMember() {
        assertFalse(BoostSettingsModel::class.members.any { it.name == "appName" })
        assertFalse(BoostSettingsState::class.members.any { it.name == "appName" })
    }

    @Test fun modelReplaysEveryFieldEditOfTheSettingsCases() {
        var count = 0
        caseSteps("settings").forEach { step ->
            val e = step.getJSONObject("event")
            val op = e.getString("op")
            if (op !in listOf("edit_amount", "edit_minimum_play_seconds", "edit_message", "edit_sender_name", "edit_daily_limit")) return@forEach
            val settings = FakeSettings()
            val limits = FakeLimit()
            if (op == "edit_amount") settings.amountSats = e.getLong("stored")
            if (op == "edit_minimum_play_seconds") settings.minimumPlaySeconds = e.getLong("stored")
            if (op == "edit_daily_limit") limits.stored = e.getLong("stored")
            val model = BoostSettingsModel(settings, limits, FakeOverrides())
            val before: Any = when (op) {
                "edit_amount" -> settings.amountSats
                "edit_minimum_play_seconds" -> settings.minimumPlaySeconds
                "edit_message" -> settings.message
                "edit_sender_name" -> settings.senderName
                else -> limits.daily
            }
            val text = e.getString("text")
            val field = when (op) {
                "edit_amount" -> { model.editAmountSats(text); model.commitAmountSats(); model.state.value.amountSats }
                "edit_minimum_play_seconds" -> { model.editMinimumPlaySeconds(text); model.commitMinimumPlaySeconds(); model.state.value.minimumPlaySeconds }
                "edit_message" -> { model.editMessage(text); model.state.value.message }
                "edit_sender_name" -> { model.editSenderName(text); model.state.value.senderName }
                else -> { model.selectLimit(LimitChoice.Custom); model.editCustomLimit(text); model.commitCustomLimit(); model.state.value.customLimit }
            }
            val actual: Any = when (op) {
                "edit_amount" -> settings.amountSats
                "edit_minimum_play_seconds" -> settings.minimumPlaySeconds
                "edit_message" -> settings.message
                "edit_sender_name" -> settings.senderName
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
                assertEquals(op, expected.getString("invalid"), field.error?.text("en"))
                assertEquals(op, if (op == "edit_daily_limit") DailyLimit.Sats(e.getLong("stored")) else before, actual)
            }
            count++
        }
        assertTrue(count > 0)
    }

    @Test fun switchesAndChoicesStoreDuringTheCall() {
        val settings = FakeSettings()
        val limits = FakeLimit()
        val model = BoostSettingsModel(settings, limits, FakeOverrides())
        model.setIsEnabled(true); assertTrue(settings.isEnabled)
        model.setStationsAndLiveItems(false); assertFalse(settings.stationsAndLiveItems)
        model.setEpisodesWithoutSongs(true); assertTrue(settings.episodesWithoutSongs)
        assertTrue(model.state.value.episodesWithoutSongs)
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
        val model = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        model.selectLimit(LimitChoice.Custom)
        model.editCustomLimit(model.choices.first().toString())
        assertEquals(LimitChoice.Custom, model.state.value.limitChoice)
    }

    @Test fun invalidEditsKeepTheLastValidValueAndDraftUntilThePageOpensAgain() {
        val settings = FakeSettings()
        val model = BoostSettingsModel(settings, FakeLimit(), FakeOverrides())
        model.editAmountSats("250")
        model.commitAmountSats()
        model.editAmountSats("0")
        model.commitAmountSats()
        assertEquals(250L, settings.amountSats)
        assertEquals("0", model.state.value.amountSats.text)
        assertEquals("Enter 1 to 100,000 sats. The amount stays 250 sats.", model.state.value.amountSats.error?.text("en"))
        model.openBoosts()
        assertEquals(BoostField("250"), model.state.value.amountSats)
    }

    @Test fun numberFieldsStoreOnlyWhenTheEditEnds() {
        val settings = FakeSettings().apply { amountSats = 100; minimumPlaySeconds = 30 }
        val limits = FakeLimit().apply { stored = 5000 }
        val model = BoostSettingsModel(settings, limits, FakeOverrides())
        model.editAmountSats("10"); model.editAmountSats("1")
        assertEquals(100L, settings.amountSats)
        model.editAmountSats("")
        assertEquals(100L, settings.amountSats)
        model.commitAmountSats()
        assertEquals(100L, settings.amountSats)
        assertEquals(100L, model.state.value.storedAmountSats)
        assertEquals("Enter 1 to 100,000 sats. The amount stays 100 sats.", model.state.value.amountSats.error?.text("en"))
        model.editAmountSats("7")
        assertEquals(100L, settings.amountSats)
        model.commitAmountSats()
        assertEquals(7L, settings.amountSats)
        assertEquals(7L, model.state.value.storedAmountSats)
        model.editMinimumPlaySeconds("9")
        assertEquals(30L, settings.minimumPlaySeconds)
        model.commitMinimumPlaySeconds()
        assertEquals(9L, settings.minimumPlaySeconds)
        model.selectLimit(LimitChoice.Custom)
        model.editCustomLimit("1234")
        assertEquals(DailyLimit.Sats(5000), limits.daily)
        model.commitCustomLimit()
        assertEquals(DailyLimit.Sats(1234), limits.daily)
    }

    @Test fun customCommitDoesNothingAfterAnotherChoice() {
        val limits = FakeLimit()
        val model = BoostSettingsModel(FakeSettings(), limits, FakeOverrides())
        model.selectLimit(LimitChoice.Custom)
        model.selectLimit(LimitChoice.NoLimit)
        model.commitCustomLimit()
        assertEquals(DailyLimit.NoLimit, limits.daily)
    }

    @Test fun sentTodayUsesTheBindingDayResetWithoutWritingSpending() {
        val limits = FakeLimit().apply { spent = 500; day = "2026-12-11" }
        val model = BoostSettingsModel(FakeSettings(), limits, FakeOverrides())
        assertEquals(0L, model.state.value.spentSats)
        limits.day = limits.today()
        model.refreshSpent()
        assertEquals(500L, model.state.value.spentSats)
        assertEquals(500L, limits.spent)
    }
}
