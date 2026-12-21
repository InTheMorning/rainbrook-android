package org.rainbrook.rainbrook.ui

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.RowDotColor

class EntityColorsTest {
    @Test fun valuesMatchTheSharedTokens() {
        val message = "musicindex ADR 0032 R-DOT-2: copy tokens.json from musicindex-assets, then update ui/EntityColors.kt."
        val tokens = javaClass.getResourceAsStream("/musicindex-assets/tokens.json")!!.bufferedReader().use { JSONObject(it.readText()) }
        val tokenDots = RowDotColor.entries.toSet() - RowDotColor.NEUTRAL
        listOf("dark" to EntityColors.darkValues, "light" to EntityColors.lightValues).forEach { (theme, values) ->
            assertEquals(message, tokenDots, values.keys)
            val colors = tokens.getJSONObject("entity").getJSONObject(theme)
            val live = colors.getString("live").removePrefix("#").toLong(16) or 0xFF000000L
            assertEquals(androidx.compose.ui.graphics.Color(live), EntityColors.live(theme == "dark"))
            tokenDots.forEach { dot ->
                val expected = colors.getString(dot.name.lowercase()).removePrefix("#").toLong(16) or 0xFF000000L
                assertEquals(message, expected, values.getValue(dot))
            }
        }
        val shape = tokens.getJSONObject("shape").getJSONObject("type-dot")
        assertEquals(message, shape.getDouble("size-px").toFloat(), EntityColors.dotSize, 0f)
        assertEquals(message, shape.getDouble("hollow-ring-px").toFloat(), EntityColors.ringWidth, 0f)
    }
}
