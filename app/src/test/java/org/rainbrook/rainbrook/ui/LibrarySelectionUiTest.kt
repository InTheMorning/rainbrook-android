package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.io.IOException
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
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.search.LibraryBinding
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.LibraryEvent
import uniffi.musicindex_ffi.LibraryModel

/**
 * Rainbrook ADR 0044 items 17 to 24 in Rows and in Tiles: Select starts the selection, each release has a check box
 * state, a release with no tracks cannot be selected, and Remove from Library ends the selection with one pill.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibrarySelectionUiTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @After fun cleanup() = store.clear()

    @Test fun selectionInRows() = selection(LibraryLayout.Rows)

    @Test fun selectionInTiles() = selection(LibraryLayout.Tiles)

    @Test fun selectAllSkipsTheGrayTrack() {
        val content = library(singleRelease = true, explicitTrack = true)
        showTracks(content)
        await { content.views.value.lists.tracks.size == 2 }
        openListMenu()
        compose.onNodeWithText("Select").performClick()

        val blocked = compose.onNode(item("Track fixture-1"))
        blocked.assertIsNotEnabled()
        compose.onNodeWithText("Select all").performClick()
        blocked.assert(toggle(ToggleableState.Off))
        compose.onNode(item("Track fixture-2")).assert(toggle(ToggleableState.On))
        compose.onNodeWithText("1 track").assertExists()
    }

    @Test fun aRemovedTrackStaysUnselectedAfterUndo() {
        val content = library(singleRelease = true)
        showTracks(content)
        await { content.views.value.lists.tracks.size == 2 }
        val track = content.views.value.lists.tracks.first()
        openListMenu()
        compose.onNodeWithText("Select").performClick()
        val row = compose.onNode(item(track.title))
        row.performClick().assert(toggle(ToggleableState.On))
        compose.onNodeWithText("1 track").assertExists()

        content.removeTrack(track.trackGuid)
        await { content.pill.value?.undo != null && content.views.value.lists.tracks.size == 1 }
        row.assertDoesNotExist()
        compose.onNodeWithText("0 tracks").assertExists()

        content.undo(requireNotNull(content.pill.value?.undo))
        await { content.views.value.lists.tracks.size == 2 }
        row.assert(toggle(ToggleableState.Off))
        compose.onNodeWithText("0 tracks").assertExists()
    }

    private fun showTracks(content: LibraryContent) {
        compose.setContent {
            val state = LibraryState().select(LibrarySegment.Tracks)
            MaterialTheme { LibraryRoot(state, content, rememberLazyListState(), {}, {}) }
        }
    }

    @Test @Config(qualifiers = "fr-rFR-w360dp-h780dp", fontScale = 2f)
    fun privateSelectionShowsAllActionsWithLargeFrenchText() {
        var removed = false
        compose.setContent {
            MaterialTheme {
                LibrarySelectionBar("1 piste", canDownload = true, canRemoveDownload = true, canRemove = true,
                    onDone = {}, onDownload = {}, onRemoveDownload = {}, onRemove = { removed = true },
                    removesPrivate = true)
            }
        }
        val remove = compose.onNodeWithText("Retirer de la bibliothèque").assertIsDisplayed()
        val download = compose.onNodeWithContentDescription("Télécharger").assertIsDisplayed()
        val removeDownload = compose.onNodeWithContentDescription("Supprimer le téléchargement").assertIsDisplayed()
        val bar = compose.onNodeWithTag("library-selection-bar").getUnclippedBoundsInRoot()
        for (action in listOf(download, removeDownload, remove)) {
            val bounds = action.getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= bar.left && bounds.right <= bar.right)
        }
        val layouts = mutableListOf<TextLayoutResult>()
        val text = compose.onNodeWithText("Retirer de la bibliothèque", useUnmergedTree = true).fetchSemanticsNode().config
        assertTrue(text[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
        assertTrue(!layouts.single().hasVisualOverflow)
        remove.performClick()
        compose.runOnIdle { assertTrue(removed) }
    }

    /**
     * Runs the main looper until the condition is true. The library model sends its views through the main looper,
     * and waitUntil of the rule does not run those tasks under Robolectric.
     */
    private fun await(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "The library did not reach the state in 15 s" }
            compose.waitForIdle()
            ShadowLooper.idleMainLooper()
        }
    }

    private fun item(title: String) = hasTestTag("library-select-item") and hasContentDescription(title, substring = true)
    private fun toggle(state: ToggleableState) = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state)

    private fun selection(layout: LibraryLayout) {
        val content = library()
        compose.setContent {
            val state = LibraryState().select(LibrarySegment.Releases).withLayout(LibrarySegment.Releases, layout)
            MaterialTheme { LibraryRoot(state, content, rememberLazyListState(), {}, {}) }
        }
        await { content.views.value.releases.size == 3 }
        compose.onAllNodesWithTag("library-select-item").assertCountEquals(0)
        compose.onNodeWithText("Select").assertDoesNotExist()
        openListMenu()
        compose.onNodeWithText("Select").performScrollTo().performClick()
        compose.onNodeWithText("Select all").assertIsDisplayed()
        openListMenu()
        compose.onNodeWithText("Select").assertDoesNotExist()
        compose.onNodeWithText("All releases").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("library-selection-bar").assertDoesNotExist()
        openListMenu()
        compose.onNodeWithText("Select").performScrollTo().performClick()

        compose.onAllNodesWithTag("library-select-item").assertCountEquals(3)
        compose.onNode(item("Example Album")).assert(toggle(ToggleableState.Off)).assertIsEnabled()
        // A release with no tracks cannot be selected (iPhone LibraryView).
        compose.onNode(item("Empty Album")).assertIsNotEnabled()
        compose.onNodeWithText("Add Private Feed…").assertDoesNotExist()
        compose.onNodeWithText("0 releases").assertExists()
        compose.onNodeWithContentDescription("Remove from Library").assertIsNotEnabled()

        compose.onNode(item("Second Album")).performClick().assert(toggle(ToggleableState.On))
        compose.onNodeWithText("1 release").assertExists()
        compose.onNodeWithContentDescription("Remove from Library").assertIsEnabled()
        // The test has no download center, so no selected track can download or has a download.
        compose.onNodeWithContentDescription("Download").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Remove Download").assertIsNotEnabled()

        compose.onNodeWithText("Select all").performClick()
        compose.onNodeWithText("2 releases").assertExists()
        compose.onNodeWithText("Clear Selection").assertExists()
        compose.onNode(item("Empty Album")).assert(toggle(ToggleableState.Off))

        compose.onNodeWithContentDescription("Remove from Library").performClick()
        await { content.pill.value != null }
        compose.onNodeWithTag("library-selection-bar").assertDoesNotExist()
        compose.onAllNodesWithTag("library-select-item").assertCountEquals(0)
        assertEquals("Removed 2 releases", content.pill.value?.text)
        assertEquals(listOf("empty-release"), content.views.value.releases.map { it.feedGuid })
    }

    @Test fun theDotStaysWhenTheFilterHidesEachRelease() {
        val content = library()
        var state by mutableStateOf(LibraryState().select(LibrarySegment.Releases))
        compose.setContent {
            MaterialTheme { LibraryRoot(state, content, rememberLazyListState(), { state = it }, {}) }
        }
        await { content.views.value.releases.size == 3 }
        val dot = compose.onNodeWithTag("list-menu-filter-dot", useUnmergedTree = true)
        dot.assertDoesNotExist()
        openListMenu()
        compose.onNodeWithText("Downloaded only").performClick()
        compose.onNodeWithText("Show All Releases").assertIsDisplayed()
        dot.assertIsDisplayed()
        openListMenu()
        compose.onNodeWithText("All releases").performClick()
        dot.assertDoesNotExist()
        compose.onNodeWithText("Example Album").assertIsDisplayed()
    }

    private fun openListMenu() {
        compose.onNodeWithContentDescription("List Options", substring = true).performClick()
    }

    /** Three releases: the fixture release, a copy with other keys, and a release with no tracks. */
    private fun library(singleRelease: Boolean = false, explicitTrack: Boolean = false): LibraryContent {
        val files = LibraryFiles(temporary.newFolder())
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            // No cover address, so the test sends no cover request.
            val release = seed.view("en").releases.first().let { release ->
                release.copy(artworkUrl = null, tracks = release.tracks.mapIndexed { index, track ->
                    track.copy(artworkUrl = null, isExplicit = (explicitTrack && index == 0) || track.isExplicit)
                })
            }
            LibraryModel().use { model ->
                LibraryBinding(model, files).update(buildList {
                    add(LibraryEvent.AddRelease(release))
                    if (singleRelease) return@buildList
                    add(LibraryEvent.AddRelease(release.copy(feedGuid = "second-release", title = "Second Album",
                        tracks = release.tracks.map { it.copy(feedGuid = "second-release", trackGuid = "second-" + it.trackGuid) })))
                    add(LibraryEvent.AddRelease(release.copy(feedGuid = "empty-release", title = "Empty Album", tracks = emptyList())))
                })
            }
        }
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        return LibraryContent(files, { _, _, _ -> throw IOException("No network in the test") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), privateHttp = { throw IOException("No network in the test") }, language = MutableStateFlow("en")
        ).also { store.put("library", it) }
    }
}
