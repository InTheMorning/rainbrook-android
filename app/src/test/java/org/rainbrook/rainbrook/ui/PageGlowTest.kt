package org.rainbrook.rainbrook.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PageGlowTest {
    @Test fun everyGlowValueAgreesWithTokens() {
        val glow = javaClass.getResourceAsStream("/musicindex-assets/tokens.json")!!.bufferedReader()
            .use { JSONObject(it.readText()) }.getJSONObject("glow")
        fun check(token: String, expected: Double, actual: Float) {
            assertEquals("glow/$token differs from tokens.json of musicindex-assets", expected, actual.toDouble(), .00001)
        }
        check("blur-px", glow.getDouble("blur-px"), PageGlow.blur)
        check("saturate", glow.getDouble("saturate"), PageGlow.saturation)
        check("veil/mid-stop", glow.getJSONObject("veil").getDouble("mid-stop") / 100, PageGlow.midStop)
        listOf(false, true).forEach { dark ->
            val theme = if (dark) "dark" else "light"
            check("safe-opacity/$theme", glow.getJSONObject("safe-opacity").getDouble(theme), PageGlow.safeOpacity(dark))
            val veil = glow.getJSONObject("veil")
            check("veil/top/$theme", veil.getJSONObject("top").getDouble(theme) / 100, PageGlow.veilTop(dark))
            check("veil/mid/$theme", veil.getJSONObject("mid").getDouble(theme) / 100, PageGlow.veilMid(dark))
        }
    }
}
