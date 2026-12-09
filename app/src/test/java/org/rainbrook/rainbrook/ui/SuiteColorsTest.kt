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
            assertEquals("$theme background is background", token("background"), scheme.background)
            assertEquals("$theme surface is surface", token("surface"), scheme.surface)
            assertEquals("$theme onSurface is text", token("text"), scheme.onSurface)
            assertEquals("$theme onSurfaceVariant is text-muted", token("text-muted"), scheme.onSurfaceVariant)
            assertEquals("$theme outlineVariant is separator", token("separator"), scheme.outlineVariant)
            assertEquals("$theme error is danger", token("danger"), scheme.error)
            assertEquals("$theme surfaceContainerLow is sidebar", token("sidebar"), scheme.surfaceContainerLow)
            assertEquals("$theme surfaceContainerHigh is surface-raised", token("surface-raised"), scheme.surfaceContainerHigh)
        }
    }
}
