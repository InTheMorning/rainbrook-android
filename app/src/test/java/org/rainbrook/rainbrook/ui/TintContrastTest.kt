package org.rainbrook.rainbrook.ui

import kotlin.math.pow
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

/** musicindex ADR 0130 R-ACT-13: the label of a tinted button has 4.5:1 or more on each tint background. */
class TintContrastTest {
    private fun rgb(hex: String) = listOf(1, 3, 5).map { hex.substring(it, it + 2).toInt(16).toDouble() }

    private fun luminance(color: List<Double>) = color.map { it / 255 }
        .map { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        .let { (r, g, b) -> 0.2126 * r + 0.7152 * g + 0.0722 * b }

    private fun ratio(a: List<Double>, b: List<Double>): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    @Test fun accentOnTintPassesOnEachTintBackground() {
        val tokens = javaClass.getResourceAsStream("/musicindex-assets/tokens.json")!!.bufferedReader()
            .use { JSONObject(it.readText()) }
        listOf("dark", "light").forEach { theme ->
            val colors = tokens.getJSONObject("color").getJSONObject(theme)
            val tint = Regex("""[\d.]+""").findAll(colors.getString("accent-tint")).map { it.value.toDouble() }.toList()
            val label = rgb(colors.getString("accent-on-tint"))
            listOf("background", "sidebar", "surface", "surface-raised").forEach { name ->
                val below = rgb(colors.getString(name))
                val background = below.indices.map { tint[it] * tint[3] + below[it] * (1 - tint[3]) }
                val value = ratio(label, background)
                assertTrue("musicindex ADR 0130 R-ACT-13: accent-on-tint on accent-tint over $name ($theme) gives " +
                    "%.2f:1. Copy tokens.json from musicindex-assets again, or report the value to musicindex."
                        .format(value), value >= 4.5)
            }
        }
    }
}
