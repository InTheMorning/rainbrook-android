package org.rainbrook.rainbrook.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SuiteShapesTest {
    @Test fun shapesHaveTheValuesOfTheTokenFile() {
        val shape = javaClass.getResourceAsStream("/musicindex-assets/tokens.json")!!.bufferedReader()
            .use { JSONObject(it.readText()) }.getJSONObject("shape")
        val values = mapOf(
            "segmented" to mapOf("track-space" to SuiteShapes.trackSpace, "track-radius" to SuiteShapes.trackRadius,
                "segment-radius" to SuiteShapes.segmentRadius, "label-space" to SuiteShapes.labelSpace,
                "minimum-label-space" to SuiteShapes.minimumLabelSpace),
            "radius" to mapOf("chip" to SuiteShapes.chipRadius, "row" to SuiteShapes.rowRadius, "field" to SuiteShapes.fieldRadius),
        )
        values.forEach { (group, entries) -> entries.forEach { (name, value) ->
            assertEquals("shape/$group/$name differs (musicindex ADR 0032 R-DOT-2, ADR 0012 R-LOOK-3 item 3). " +
                "Copy tokens.json again and update ui/SuiteShapes.kt.",
                shape.getJSONObject(group).getDouble(name).toFloat(), value.value, 0f)
        } }
    }
}
