package org.rainbrook.rainbrook.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.AutoBoostHeart

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoBoostHeartSemanticsTest {
    @Test fun stationHeartHasBoostLabelAndValue() {
        checkHeart("Auto-boost 100 sats at 1:00", stationSource = true,
            expectedValue = "Auto-boost 100 sats at 1:00")
    }

    @Test fun heartWithoutValueHasOnlyBoostLabel() {
        checkHeart(null, stationSource = true, expectedValue = null)
    }

    @Test fun nonStationHeartHasOnlyBoostLabel() {
        checkHeart("Auto-boost 100 sats at 1:00", stationSource = false, expectedValue = null)
    }

    @Test fun failedHeartAddsStatusToTalkBackValue() {
        checkHeart("Auto-boost", true, "Auto-boost Payment failed", "Payment failed")
    }

    private fun checkHeart(value: String?, stationSource: Boolean, expectedValue: String?, status: String? = null) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            activity.setContent {
                MaterialTheme {
                    AutoBoostHeartView(AutoBoostHeart(1.0, 100L, value), walletConnected = true,
                        stationSource = stationSource, status = status, marked = status != null)
                }
            }
            val root = activity.window.decorView
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(32))
            root.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 480, 800)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(32))
            val compose = descendants(root).first { it.javaClass.simpleName == "AndroidComposeView" }
            val owner = compose.javaClass.getMethod("getSemanticsOwner").invoke(compose) as SemanticsOwner
            val nodes = owner.getAllSemanticsNodes(mergingEnabled = true)
            val descriptions = nodes.filter { it.config.contains(SemanticsProperties.ContentDescription) }
            assertEquals(1, descriptions.size)
            val config = descriptions.single().config
            assertEquals(listOf("Boost"), config[SemanticsProperties.ContentDescription])
            if (expectedValue == null) {
                assertFalse(config.contains(SemanticsProperties.StateDescription))
            } else {
                assertEquals(expectedValue, config[SemanticsProperties.StateDescription])
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
