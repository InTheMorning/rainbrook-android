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
import org.rainbrook.rainbrook.boost.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LastBoostSettingsTest {
    @Test fun lastBoostGroupShowsOnlyWithStatus() {
        checkStatus(null)
        checkStatus("Payment failed")
    }

    private fun checkStatus(status: String?) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val model = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        try {
            activity.setContent {
                MaterialTheme {
                    BoostsScreen(model, true, {}, {}, {}, {}, status)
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
            val texts = nodes.flatMap { node ->
                if (node.config.contains(SemanticsProperties.Text)) node.config[SemanticsProperties.Text].map { it.text }
                else emptyList()
            }
            assertEquals(status != null, texts.contains("Last boost"))
            if (status != null) assertEquals(true, texts.contains(status))
        } finally {
            controller.closeComposeActivity()
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
