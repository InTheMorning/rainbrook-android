package org.rainbrook.rainbrook.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import kotlin.math.abs

/** The label of a button for a failure message. */
internal fun SemanticsNodeInteraction.name() = fetchSemanticsNode().config.let {
    it.getOrNull(SemanticsProperties.ContentDescription)?.first()
        ?: it.getOrNull(SemanticsProperties.Text)?.first()?.text ?: "with no name"
}

internal fun SemanticsNodeInteraction.colors(): Set<Color> = captureToImage().toPixelMap().let { pixels ->
    buildSet { for (x in 0 until pixels.width) for (y in 0 until pixels.height) add(pixels[x, y]) }
}

internal fun Color.near(other: Color) =
    listOf(red - other.red, green - other.green, blue - other.blue).all { abs(it) <= 3f / 255 }
