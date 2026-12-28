package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrayFitTest {
    @get:Rule val compose = createComposeRule()
    private var scale by mutableFloatStateOf(1f)
    private var shrink by mutableStateOf(false)
    private val ids = listOf(R.string.live_my_stations, R.string.live_music, R.string.live_podcasts)
    private val labels get() = ids.map { RuntimeEnvironment.getApplication().getString(it) }

    @Test @Config(qualifiers = "en-w360dp-h780dp-xhdpi") fun english() = checkLive()
    @Test @Config(qualifiers = "fr-rFR-w360dp-h780dp-xhdpi") fun french() = checkLive()
    @Test @Config(qualifiers = "fr-rCA-w360dp-h780dp-xhdpi") fun canadianFrench() = checkLive()

    private fun checkLive() {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    val names = ids.map { stringResource(it) }
                    Box(Modifier.width(328.dp)) { Tray(names, names.first(), { it }, {}, shrinkLabels = shrink) }
                }
            }
        }
        val baselineBounds = labels.map { compose.onNodeWithContentDescription(it).getUnclippedBoundsInRoot() }
        val baselineSize = layout(labels.first()).layoutInput.style.fontSize
        shrink = true
        compose.waitForIdle()
        assertEquals(baselineBounds, labels.map { compose.onNodeWithContentDescription(it).getUnclippedBoundsInRoot() })
        assertEquals(baselineSize, layout(labels.first()).layoutInput.style.fontSize)
        var size13 = 0f
        for (value in listOf(1f, 1.3f, 1.5f, 1.8f, 2f)) {
            scale = value
            compose.waitForIdle()
            labels.forEach { name ->
                val layout = layout(name)
                assertFalse("$value $name", layout.hasVisualOverflow)
                val bounds = compose.onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
                assertTrue("$value $name $bounds", bounds.left >= 0.dp && bounds.right <= 328.dp)
            }
            compose.onNodeWithTag("tray-fade-start").assertDoesNotExist()
            compose.onNodeWithTag("tray-fade-end").assertDoesNotExist()
            val size = layout(labels.first()).layoutInput.style.fontSize.value
            if (value == 1.3f) size13 = size * value
            if (value == 2f) assertTrue("$size at $value", size * value > size13)
        }
    }

    @Test fun longLabelsScrollAtTheMinimumSize() {
        val names = List(6) { "A very long segment label $it" }
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Box(Modifier.width(300.dp)) { Tray(names, names.first(), { it }, {}, shrinkLabels = true) }
                }
            }
        }
        val baseline = layout(names.first()).layoutInput.style.fontSize.value
        scale = 2f
        compose.waitForIdle()
        val scaled = layout(names.first()).layoutInput.style.fontSize.value
        assertTrue(scaled * 2f >= baseline - .01f)
        compose.onNodeWithTag("tray-fade-end").assertExists()
    }

    private fun layout(name: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("tray-label:$name", useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }
}
