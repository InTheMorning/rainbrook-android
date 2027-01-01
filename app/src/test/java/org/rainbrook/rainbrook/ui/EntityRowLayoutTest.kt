package org.rainbrook.rainbrook.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.rowLines
import uniffi.musicindex_ffi.LibraryItemState
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
// The legacy graphics mode does not measure the width of a text.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntityRowLayoutTest {
    private data class Case(val state: LibraryItemState, val duration: Long?, val click: Boolean, val scale: Float, val dark: Boolean)

    @Test fun stateSymbolsUsePlainGlyphsAndRings() {
        assertEquals(R.drawable.add_default, libraryStateDrawable(LibraryItemState.NotInLibrary))
        assertEquals(R.drawable.library_music_fill1, libraryStateDrawable(LibraryItemState.InLibrary))
        assertEquals(R.drawable.arrow_downward_default, libraryStateDrawable(LibraryItemState.Downloaded))
        assertEquals(R.drawable.priority_high_default, libraryStateDrawable(LibraryItemState.Failed))
        assertNull(libraryStateDrawable(LibraryItemState.Queued))
        assertNull(libraryStateDrawable(LibraryItemState.Downloading(.4)))
        assertNull(libraryStateDrawable(LibraryItemState.Partly(2u, 3u)))
    }

    @Test fun symbolKeepsItsColumnForEveryStateDurationAndTap() {
        val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
            LibraryItemState.Downloading(.4), LibraryItemState.Partly(2u, 3u), LibraryItemState.Downloaded, LibraryItemState.Failed)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        var case by mutableStateOf(Case(states.first(), 185, false, 1f, false))
        activity.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, case.scale)) {
                MaterialTheme(colorScheme = if (case.dark) darkColorScheme() else lightColorScheme()) {
                    Box(Modifier.fillMaxWidth()) {
                        EntityRowContent("Title", rowLines(RowList.PlaylistPage, RowItem(RowItemKind.TRACK, credit = "Artist", durationSecs = case.duration), "en"), null,
                            state = case.state, stateClick = if (case.click) ({}) else null) {}
                    }
                }
            }
        }
        val centers = mutableMapOf<Float, Float>()
        val positions = mutableMapOf<Pair<Float, Long?>, Offset>()
        try {
            for (scale in listOf(1f, 2f)) for (dark in listOf(false, true)) for (state in states) {
                for (duration in listOf(185L, 760L, null)) for (click in listOf(false, true)) {
                    case = Case(state, duration, click, scale, dark)
                    layout(activity.window.decorView)
                    val compose = descendants(activity.window.decorView).first { it.javaClass.simpleName == "AndroidComposeView" }
                    val owner = compose.javaClass.getMethod("getSemanticsOwner").invoke(compose) as SemanticsOwner
                    val nodes = owner.getAllSemanticsNodes(mergingEnabled = false)
                    val frame = nodes.single { it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == "library-state-frame" }
                    val symbol = nodes.single { it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == "library-state-symbol" }
                    val bounds = symbol.boundsInWindow
                    assertEquals(48f, frame.boundsInWindow.width, .01f)
                    assertEquals(48f, frame.boundsInWindow.height, .01f)
                    assertEquals(frame.boundsInWindow.center, bounds.center)
                    assertEquals(24f, bounds.width, .01f)
                    val expected = centers.getOrPut(scale) { bounds.center.x }
                    assertEquals("$case", expected, bounds.center.x, .01f)
                    assertEquals("$case", positions.getOrPut(scale to duration) { bounds.center }, bounds.center)
                }
            }
        } finally {
            controller.closeComposeActivity()
        }
    }

    private fun layout(root: View) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(32))
        root.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 480, 800)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(32))
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
