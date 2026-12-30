package org.rainbrook.rainbrook.ui

import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryRowModel
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.relay.HttpResult
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowActions
import uniffi.musicindex_ffi.TrackRowInput
import uniffi.musicindex_ffi.TrackRowItem
import uniffi.musicindex_ffi.TrackRowPlace
import uniffi.musicindex_ffi.nodeOptions
import uniffi.musicindex_ffi.trackRowActions

/** The state icon of the player opens a menu, and the tap alone does no action (musicindex ADR 0126 R-LIBRARY-6). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class PlayerStateMenuTest {
    @get:Rule val temporary = TemporaryFolder()
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    private val pageReads = AtomicInteger()

    @After fun cleanup() = store.clear()

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private fun rows(): LibraryRowModel {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val pages = PageModels({ _, _, _ -> pageReads.incrementAndGet(); HttpResult(404, byteArrayOf()) }, options,
            MutableStateFlow(""), { false }, { System.currentTimeMillis() }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> HttpResult(404, byteArrayOf()) },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        return LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }.also {
            store.put("pages", pages); store.put("library", library); store.put("row", it)
        }
    }

    @Test fun aTapOpensTheMenuAndOnlyAnEntryStartsTheAdd() {
        val rows = rows()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLibraryRows provides rows) {
                    PlayerLibraryState(LibraryItem.Track("feed", "track"), "Song title")
                }
            }
        }
        compose.onNodeWithContentDescription("Not in Library").performClick()
        compose.waitForIdle()
        assertEquals("The tap alone must not add the song", 0, pageReads.get())
        for (label in listOf("Add to Playlist…", "Download", "Add to Library")) {
            compose.onNodeWithText(label).assertIsDisplayed()
        }
        compose.onNodeWithText("Add to Library").performClick()
        compose.waitForIdle()
        assertTrue("The entry must read the page for the add", pageReads.get() > 0)
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test fun onlyThePublicReleaseHasAnIconBesideRemoveFromLibrary() {
        var release by mutableStateOf(LibraryItem.Release("feed"))
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(48.dp)) {
                    val control = remember { RowStateControl(null, null, null, mutableStateOf(true)) }
                    EntityStateMenu(control, release)
                }
            }
        }

        val label = "Remove from Library"
        val removeRow = hasClickAction() and hasAnyDescendant(hasText(label))
        val icon = compose.onNode(hasTestTag("action-menu-icon") and hasAnyAncestor(removeRow), useUnmergedTree = true)
        compose.onNodeWithText(label).assertIsDisplayed()
        icon.assertIsDisplayed().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))

        compose.runOnIdle { release = LibraryItem.Release("private:00000000-0000-0000-0000-000000000003") }
        compose.onNodeWithText(label).assertIsDisplayed()
        icon.assertDoesNotExist()
    }

    @Test fun privateTrackMenuShowsAnIconForRemoveDownloadOnlyAmongRemovals() {
        val actions = trackRowActions(TrackRowInput(null, TrackRowPlace.LIST, LibraryItemState.Downloaded,
            false, true, true, true), "en")
        compose.setContent {
            MaterialTheme {
                LibraryTrackMenu("Song", actions, privateItem = true, onAction = {})
            }
        }
        compose.onNodeWithContentDescription("More, Song").performClick()
        val remove = "Remove from Library"
        val removeDownload = "Remove Download"
        compose.onNodeWithText(remove).assertIsDisplayed()
        compose.onNodeWithText(removeDownload).assertIsDisplayed()
        fun icon(label: String) = compose.onNode(
            hasTestTag("action-menu-icon") and hasAnyAncestor(hasClickAction() and hasAnyDescendant(hasText(label))),
            useUnmergedTree = true)
        icon(remove).assertDoesNotExist()
        icon(removeDownload).assertIsDisplayed()
    }

    /** The right edge of the menu window on a screen of 360 dp, with the icon at the position of the player row. */
    private fun menuRightEdge(label: String): Int =
        (compose.onNodeWithText(label).fetchSemanticsNode().root as ViewRootForTest).view.rootView.let {
            (it.layoutParams as WindowManager.LayoutParams).x + it.width
        }

    // The native graphics mode gives the real width of the words.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test @Config(sdk = [35], qualifiers = "en-rUS-w360dp-h780dp")
    fun aShortAndALongMenuHaveTheSameEndEdge() {
        var label by mutableStateOf("Add")
        compose.setContent {
            MaterialTheme {
                Box(Modifier.padding(start = 192.dp, top = 600.dp).size(48.dp)) {
                    val item = TrackRowItem(TrackRowAction.ADD_TO_LIBRARY, label, false)
                    TrackActionMenu(true, {}, TrackRowActions(listOf(item), emptyList(), null, emptyList(), null), false, {})
                }
            }
        }
        compose.waitForIdle()
        val short = menuRightEdge("Add")
        compose.runOnIdle { label = "Remove from Library now" }
        compose.waitForIdle()
        assertEquals(short, menuRightEdge("Remove from Library now"))
    }
}
