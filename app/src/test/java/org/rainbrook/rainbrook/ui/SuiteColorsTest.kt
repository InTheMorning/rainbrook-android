package org.rainbrook.rainbrook.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SuiteColorsTest {
    private val tokens = javaClass.getResourceAsStream("/musicindex-assets/tokens.json")!!.bufferedReader()
        .use { JSONObject(it.readText()) }.getJSONObject("color")

    private fun argb(value: String): Long {
        if (value.startsWith("#")) return 0xFF000000L or value.substring(1).toLong(16)
        val (r, g, b, a) = Regex("""[\d.]+""").findAll(value).map { it.value }.toList()
        return ((a.toDouble() * 255).roundToInt().toLong() shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    @Test fun eachTokenHasTheValueOfTheTokenFile() {
        listOf("dark" to SuiteColors.darkValues, "light" to SuiteColors.lightValues).forEach { (theme, values) ->
            val colors = tokens.getJSONObject(theme)
            val names = colors.keys().asSequence().toSet()
            assertEquals("tokens.json of musicindex-assets: the color/$theme names differ. Copy tokens.json again, " +
                "then update ui/SuiteColors.kt.", names, values.keys)
            names.forEach { name ->
                assertEquals("tokens.json of musicindex-assets: color/$theme/$name differs. Copy tokens.json again, " +
                    "then update ui/SuiteColors.kt.", argb(colors.getString(name)), values.getValue(name))
            }
        }
    }

    @Test fun warningHasTheStatusValueOfTheTokenFile() {
        val status = javaClass.getResourceAsStream("/musicindex-assets/tokens.json")!!.bufferedReader()
            .use { JSONObject(it.readText()) }.getJSONObject("status")
        val message = "tokens.json of musicindex-assets: status warning differs (musicindex ADR 0068 R-STATUS-1). " +
            "Copy tokens.json again, then update SuiteColors.warning."
        assertEquals(message, argb(status.getJSONObject("dark").getString("warning")), SuiteColors.WARNING_DARK)
        assertEquals(message, argb(status.getJSONObject("light-icon-and-text").getString("warning")), SuiteColors.WARNING_LIGHT_TEXT)
    }

    @Test fun schemeTakesItsRolesFromTheTokens() {
        listOf(true, false).forEach { dark ->
            val scheme = SuiteColors.scheme(dark)
            val theme = if (dark) "dark" else "light"
            val colors = tokens.getJSONObject(theme)
            fun token(name: String) = Color(argb(colors.getString(name)))
            assertEquals("$theme primary is accent", token("accent"), scheme.primary)
            assertEquals("$theme onPrimary is on-accent", token("on-accent"), scheme.onPrimary)
            assertEquals("$theme error is danger", token("danger"), scheme.error)
        }
    }
    @Test fun groupedColorsHaveTheValuesOfAdr0012() {
        val expected = listOf(
            true to listOf(0xFF000000, 0xFF1C1C1E, 0xFF2C2C2E, 0xFFFFFFFF, 0x99EBEBF5, 0xA6545458),
            false to listOf(0xFFF2F2F7, 0xFFFFFFFF, 0xFFF2F2F7, 0xFF000000, 0x993C3C43, 0x4A3C3C43),
        )
        expected.forEach { (dark, values) ->
            val colors = SuiteColors.grouped(dark)
            assertEquals("ADR 0012 R-LOOK-1 grouped colors, dark=$dark", values.map { Color(it) },
                listOf(colors.page, colors.card, colors.raisedFill, colors.text, colors.secondaryText, colors.separator))
        }
    }

    @Test fun schemeUsesTheGroupedRoles() {
        listOf(true, false).forEach { dark ->
            val scheme = SuiteColors.scheme(dark)
            val colors = SuiteColors.grouped(dark)
            listOf(scheme.background, scheme.surface, scheme.surfaceContainerLowest)
                .forEach { assertEquals("ADR 0012 R-LOOK-1 item 2: the page color", colors.page, it) }
            listOf(scheme.surfaceContainer, scheme.surfaceContainerLow)
                .forEach { assertEquals("ADR 0012 R-LOOK-1 item 2: the card color", colors.card, it) }
            listOf(scheme.surfaceVariant, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest)
                .forEach { assertEquals(colors.raisedFill, it) }
            listOf(scheme.onBackground, scheme.onSurface, scheme.inverseSurface)
                .forEach { assertEquals(colors.text, it) }
            assertEquals(colors.secondaryText, scheme.onSurfaceVariant)
            assertEquals(colors.separator, scheme.outlineVariant)
        }
    }

}
