package org.rainbrook.rainbrook.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.getAllSemanticsNodes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * Shows [content] in a [ComponentActivity]. The function given to [check] returns the semantics nodes after pending changes.
 */
internal fun withContent(
    content: @Composable () -> Unit,
    useUnmergedTree: Boolean = false,
    beforeCreate: (ComponentActivity) -> Unit = {},
    check: (() -> List<SemanticsNode>) -> Unit,
) {
    val controller = Robolectric.buildActivity(ComponentActivity::class.java)
    val activity = controller.get()
    beforeCreate(activity)
    controller.setup().visible().windowFocusChanged(true)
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
            owner.getAllSemanticsNodes(mergingEnabled = !useUnmergedTree).sortedBy { it.boundsInRoot.top }
        }
    } finally { controller.closeComposeActivity(); recomposer.close(); scope.cancel() }
}

private fun descendants(view: View): Sequence<View> = sequence {
    yield(view)
    if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
}
