package org.rainbrook.rainbrook.boost

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.rainbrook.rainbrook.ui.boostOverrideMenuLabel
import org.rainbrook.rainbrook.ui.boostSatsText
import uniffi.musicindex_ffi.*

internal class FakeOverrides(var values: List<BoostOverride> = emptyList()) : BoostOverrideStorage {
    var fails = false
    var writes = 0
    override fun read() = values
    override fun write(overrides: List<BoostOverride>): Boolean {
        writes++
        if (fails) return false
        values = overrides
        return true
    }
}

private fun target(json: JSONObject): BoostOverrideTarget = when (json.getString("type")) {
    "release" -> BoostOverrideTarget.Release(json.getString("feed_guid"))
    "station" -> BoostOverrideTarget.Station(json.getString("id"))
    else -> error("Unknown target")
}

private fun choice(json: JSONObject): BoostOverrideChoice = when (json.getString("type")) {
    "amount" -> BoostOverrideChoice.Amount(json.getLong("sats"))
    "never" -> BoostOverrideChoice.Never
    else -> error("Unknown choice")
}

private fun overrides(json: JSONArray): List<BoostOverride> = (0 until json.length()).map {
    val row = json.getJSONObject(it)
    BoostOverride(target(row.getJSONObject("target")), row.getString("name"), choice(row.getJSONObject("choice")))
}

private class ObservedPreferences(private val base: SharedPreferences) : SharedPreferences by base {
    var writes = 0
    override fun edit(): SharedPreferences.Editor {
        val editor = base.edit()
        return object : SharedPreferences.Editor by editor {
            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                editor.putString(key, value)
                return this
            }
            override fun commit(): Boolean { writes++; return editor.commit() }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoostOverrideStoreTest {
    private fun preferences() = RuntimeEnvironment.getApplication()
        .getSharedPreferences("override-test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    @Test fun storeReplaysEveryReadAndWriteCase() {
        var reads = 0
        var writes = 0
        caseSteps("override").forEach { step ->
            val event = step.getJSONObject("event")
            val prefs = ObservedPreferences(preferences())
            val store = BoostOverrideStore(prefs)
            when (event.getString("op")) {
                "read_overrides" -> {
                    reads++
                    val body = if (event.has("body")) event.getString("body") else
                        event.getString("body_hex").split(" ").map { it.toInt(16).toByte() }
                            .toByteArray().toString(Charsets.UTF_8)
                    prefs.edit().putString(BoostOverrideStore.KEY, body).commit()
                    prefs.writes = 0
                    val expected = step.getJSONObject("expected")
                    val list = overrides(expected.getJSONArray("overrides"))
                    assertEquals(list, store.read())
                    assertEquals(if (expected.getBoolean("rewrite")) 1 else 0, prefs.writes)
                    assertEquals(if (expected.getBoolean("rewrite"))
                        boostWriteOverrides(list)!!.toString(Charsets.UTF_8) else body,
                        prefs.getString(BoostOverrideStore.KEY, null))
                }
                "write_overrides" -> {
                    writes++
                    val list = overrides(event.getJSONArray("overrides"))
                    prefs.edit().putString(BoostOverrideStore.KEY, "earlier").commit()
                    val expected = step.optJSONObject("expected")
                    assertEquals(expected != null, store.write(list))
                    assertEquals(expected?.getString("body") ?: "earlier", prefs.getString(BoostOverrideStore.KEY, null))
                    if (expected?.has("read") == true) assertEquals(
                        overrides(expected.getJSONObject("read").getJSONArray("overrides")), store.read())
                }
            }
        }
        assertEquals(82, reads)
        assertEquals(20, writes)
    }

    @Test fun absentPreferencesUseTheBindingDefault() {
        val prefs = ObservedPreferences(preferences())
        assertEquals(boostReadOverrides(byteArrayOf()).overrides, BoostOverrideStore(prefs).read())
        assertEquals(0, prefs.writes)
    }

    @Test fun labelsUseTheResourcesAndSingularUnit() {
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("Auto-boost: 250 sats", boostOverrideMenuLabel(resources, BoostOverrideChoice.Amount(250), "en"))
        assertEquals("Auto-boost: 5,000 sats", boostOverrideMenuLabel(resources, BoostOverrideChoice.Amount(5000), "en"))
        assertEquals("Auto-boost: 1 sat", boostOverrideMenuLabel(resources, BoostOverrideChoice.Amount(1), "en"))
        assertEquals("Auto-boost", boostOverrideMenuLabel(resources, null, "en"))
    }

    @Test
    @Config(qualifiers = "en")
    fun satsTextUsesEnglishResources() {
        val resources = RuntimeEnvironment.getApplication().resources
        val language = resources.getString(org.rainbrook.rainbrook.R.string.language_tag)
        assertEquals("1 sat", boostSatsText(1, language))
        assertEquals("5,000 sats", boostSatsText(5_000, language))
    }

    @Test fun neverUsesTheCompleteOffLabel() {
        val resources = RuntimeEnvironment.getApplication().resources
        assertEquals("Auto-boost: Off", boostOverrideMenuLabel(resources, BoostOverrideChoice.Never, "en"))
    }
}

class BoostOverrideModelTest {
    private val release = BoostOverrideTarget.Release("feed")
    private fun model(store: FakeOverrides = FakeOverrides()) = BoostSettingsModel(FakeSettings(), FakeLimit(), store)

    @Test fun modelReplaysEverySetCase() {
        var count = 0
        caseSteps("override").forEach { step ->
            val event = step.getJSONObject("event")
            if (event.getString("op") != "set_override") return@forEach
            count++
            val before = overrides(event.getJSONArray("overrides"))
            val store = FakeOverrides(before)
            val model = model(store)
            model.openOverride(target(event.getJSONObject("target")), event.getString("name"))
            val selected = event.optJSONObject("choice")?.let(::choice)
            when (selected) {
                null -> model.selectOverride(OverrideSelection.Default)
                BoostOverrideChoice.Never -> model.selectOverride(OverrideSelection.Never)
                is BoostOverrideChoice.Amount -> {
                    model.selectOverride(OverrideSelection.Amount)
                    model.editOverrideAmount(selected.sats.toString())
                }
            }
            model.saveOverride()
            if (step.isNull("expected")) {
                assertEquals(before, store.values)
                assertNotNull(model.state.value.overrideSheet)
                assertEquals(0, store.writes)
            } else {
                val expected = overrides(step.getJSONArray("expected"))
                assertEquals(expected, store.values)
                assertEquals(expected, model.state.value.overrides)
                assertNull(model.state.value.overrideSheet)
            }
        }
        assertEquals(7, count)
    }

    @Test fun saveFailureKeepsTheSheetAndEarlierList() {
        val earlier = listOf(BoostOverride(release, "Release", BoostOverrideChoice.Amount(100)))
        val store = FakeOverrides(earlier).also { it.fails = true }
        val model = model(store)
        model.openOverride(release, "Release")
        model.selectOverride(OverrideSelection.Never)
        model.saveOverride()
        assertTrue(model.state.value.overrideSheet!!.saveError)
        assertEquals(earlier, model.state.value.overrides)
        assertEquals(earlier, store.values)
        store.fails = false
        model.saveOverride()
        assertNull(model.state.value.overrideSheet)
        assertEquals(BoostOverrideChoice.Never, store.values.single().choice)
    }

    @Test fun invalidAmountUsesTheOpenAmountAndCancelStoresNothing() {
        val store = FakeOverrides()
        val model = model(store)
        model.openOverride(release, "Release")
        model.selectOverride(OverrideSelection.Amount)
        model.editOverrideAmount("250")
        model.editOverrideAmount("0")
        val sheet = model.state.value.overrideSheet!!
        // The error names the amount of the open sheet, not an earlier edit.
        val open = boostStoredAmountSats(null)
        assertEquals((boostEditAmount("0", open, "en") as BoostNumberEdit.Invalid).text, sheet.amount.error?.text("en"))
        assertEquals(open, sheet.openAmount)
        assertFalse(sheet.canSave)
        model.saveOverride()
        assertEquals(0, store.writes)
        model.cancelOverride()
        assertNull(model.state.value.overrideSheet)
        assertEquals(0, store.writes)
    }

    @Test fun openUsesTheStoredChoiceOrTheDefaultAmount() {
        val station = BoostOverrideTarget.Station("00000000-0000-0000-0000-000000000001")
        val store = FakeOverrides(listOf(BoostOverride(station, "Station", BoostOverrideChoice.Amount(500))))
        val model = model(store)
        model.openOverride(station, "Station")
        assertEquals(OverrideSelection.Amount, model.state.value.overrideSheet!!.selection)
        assertEquals("500", model.state.value.overrideSheet!!.amount.text)
        model.openOverride(release, "Release")
        assertEquals(OverrideSelection.Default, model.state.value.overrideSheet!!.selection)
        assertEquals(boostStoredAmountSats(null).toString(), model.state.value.overrideSheet!!.amount.text)
    }

    @Test fun serializationFailureKeepsTheSheetWithTheSaveError() {
        val store = object : BoostOverrideStorage {
            override fun read(): List<BoostOverride> = emptyList()
            override fun write(overrides: List<BoostOverride>) = boostWriteOverrides(overrides) != null
        }
        val model = BoostSettingsModel(FakeSettings(), FakeLimit(), store)
        model.openOverride(BoostOverrideTarget.Station("invalid"), "Station")
        model.selectOverride(OverrideSelection.Never)
        model.saveOverride()
        assertTrue(model.state.value.overrideSheet!!.saveError)
        assertTrue(model.state.value.overrides.isEmpty())
    }
}
