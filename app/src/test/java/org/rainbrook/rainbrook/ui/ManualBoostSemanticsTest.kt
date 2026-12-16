package org.rainbrook.rainbrook.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import kotlinx.coroutines.*
import androidx.compose.ui.semantics.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManualBoostSemanticsTest {
    @Test fun buttonsRequireWalletAndManualTarget() {
        for (wallet in listOf(false, true)) for (target in listOf(false, true)) {
            withContent({
                Column {
                    AutoBoostHeartView(AutoBoostHeart(0.0, null, "Auto-boost"), wallet, true, hasManualTarget = target)
                    MiniBoostButton(wallet && target) {}
                }
            }) { nodes ->
                val buttons = nodes().filter { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Boost") }
                assertEquals(2, buttons.size)
                buttons.forEach {
                    assertEquals(!(wallet && target), it.config.contains(SemanticsProperties.Disabled))
                    assertTrue(it.config.contains(SemanticsActions.OnClick))
                }
            }
        }
    }

    @Test fun routesKeepBindingOrderAndExpandAddress() {
        val payload = requireNotNull(decodeLiveValue("""{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"name":"Artist","type":"node","address":"${"02" + "11".repeat(32)}","split":80},{"name":"Producer","type":"lnaddress","address":"producer@merchant.io","split":20},{"name":"Service","type":"lnaddress","address":"service@merchant.io","split":5,"fee":true}]}}""".toByteArray()))
        val preview = boostManualPreview(1000, payload.destinations)
        val routes = boostRoutes(preview.shares)
        assertTrue(routes.groups.flatMap { it.rows }.any { it.fee })
        val target = ManualBoostTarget.OnDemand("Song", "Artist", payload)
        withContent({ BoostRoutes(preview, target, 1000) }) { nodes ->
            fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } }
            assertTrue(texts().contains(routes.namesLine))
            val expected = routes.groups.flatMap { group -> listOf(group.title) + group.rows.map { it.name } }
            val shown = texts().filter { it in expected }
            assertEquals(expected, shown)
            assertTrue(nodes().any { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf(routes.accessibilityName) })
            val row = routes.groups.first().rows.first()
            val node = nodes().first { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == row.name } }
            assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(64))
            assertTrue(texts().toString(), texts().contains(row.fullAddress))
            val copy = requireNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Copy" } }) { texts().toString() }
            // Rainbrook audit A5 of d268159: the Android minimum touch target is 48 dp.
            val density = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics.density
            assertTrue(copy.touchBoundsInRoot.toString(), copy.touchBoundsInRoot.height >= 48 * density - 0.5f)
            assertTrue(copy.touchBoundsInRoot.toString(), copy.touchBoundsInRoot.width >= 48 * density - 0.5f)
            assertTrue(copy.config[SemanticsActions.OnClick].action!!.invoke())
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(64))
            val clipboard = org.robolectric.RuntimeEnvironment.getApplication()
                .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            assertEquals(row.fullAddress, clipboard.primaryClip!!.getItemAt(0).text.toString())
        }
    }

    // Rainbrook audit A1 and A2 of d268159, Rainbrook ADR 0048 item 26: the Boost message field has its label as
    // the accessibility name, and it takes no input with no wallet. TalkBack reads the Disabled property.
    @Test fun boostMessageFieldHasLabelAndNeedsWallet() {
        for (wallet in listOf(false, true)) {
            val model = org.rainbrook.rainbrook.boost.BoostSettingsModel(org.rainbrook.rainbrook.boost.FakeSettings(),
                org.rainbrook.rainbrook.boost.FakeLimit(), org.rainbrook.rainbrook.boost.FakeOverrides())
            withContent({ BoostsScreen(model, wallet, {}, {}, {}) }) { nodes ->
                val field = nodes().single { node -> node.config.contains(SemanticsProperties.EditableText) &&
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Boost message" } }
                assertEquals(!wallet, field.config.contains(SemanticsProperties.Disabled))
                assertEquals(wallet, field.config.contains(SemanticsActions.SetText))
            }
        }
    }

    private fun withContent(content: @Composable () -> Unit, check: (() -> List<SemanticsNode>) -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible().windowFocusChanged(true)
        val activity = controller.get()
        val frameClock = BroadcastFrameClock()
        val scope = CoroutineScope(Dispatchers.Unconfined + frameClock + Job())
        val recomposer = Recomposer(scope.coroutineContext)
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        try {
            activity.setContent(recomposer) { MaterialTheme { content() } }
            val root = activity.window.decorView
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(32))
            root.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 600, 2000)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(32))
            val compose = descendants(root).first { it.javaClass.simpleName == "AndroidComposeView" }
            val owner = compose.javaClass.getMethod("getSemanticsOwner").invoke(compose) as SemanticsOwner
            check {
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(64))
                root.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, 600, 2000)
                frameClock.sendFrame(System.nanoTime())
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(64))
                owner.getAllSemanticsNodes(mergingEnabled = true).sortedBy { it.boundsInRoot.top }
            }
        } finally { controller.pause().stop().destroy(); recomposer.close(); scope.cancel() }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
