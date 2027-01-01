package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.File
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
import org.rainbrook.rainbrook.library.LibraryRowModel
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.search.LibraryBinding
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import uniffi.musicindex_ffi.LibraryEvent
import uniffi.musicindex_ffi.LibraryModel
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.LibrarySearchRow
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListRowTarget
import uniffi.musicindex_ffi.SearchRowEntity

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp")
class LibraryStatusIconTest {
    @get:Rule val temporary = TemporaryFolder()
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    private lateinit var library: LibraryContent
    private lateinit var rows: LibraryRowModel
    private lateinit var releases: List<LibraryRelease>
    private val remove = "Remove from Library"

    @After fun cleanup() = store.clear()

    @Test fun savedReleaseKeepsAnEmptySlotAndAnUnsavedReleaseKeepsItsPlus() {
        show(inLibrary = true) {
            Column {
                LibraryReleaseRow(releases.first()) {}
                LibraryReleaseRow(releases.last().copy(feedGuid = "unsaved", title = "Unsaved release")) {}
            }
        }

        val frames = compose.onAllNodes(hasTestTag("library-state-frame"), useUnmergedTree = true)
        frames[0].assertWidthIsEqualTo(48.dp).assertHasNoClickAction()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        frames[1].assertWidthIsEqualTo(48.dp).assertHasClickAction()
        assertEquals(1, compose.onAllNodes(hasTestTag("library-state-symbol"), useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Not in Library", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("In Library", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun searchResultShowsTheSavedSign() {
        show {
            val release = releases.first()
            SearchRow(SearchListRow(
                isExplicit = false, id = release.feedGuid, entity = SearchRowEntity.FEED, entityId = release.feedGuid,
                feedGuid = release.feedGuid, feedTitle = release.title, title = release.title, typeWord = release.typeWord,
                dot = RowDotColor.FEED, hollow = false, subtitle = null, subtitleIsFallback = false, imageUrl = null,
                pubDate = null, durationSecs = null, target = SearchListRowTarget.Release(release.feedGuid, release.title),
            )) {}
        }

        assertSavedSign()
    }

    @Test fun inYourLibrarySearchResultShowsTheSavedSign() {
        show { LibrarySearchRow(LibrarySearchRow.Release(releases.first().feedGuid, releases.first(), null)) {} }

        assertSavedSign()
        compose.onNodeWithContentDescription("More, First Release", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun moreMenuRemovesAReleaseWithAnEmptySlot() {
        show(inLibrary = true) { LibraryReleaseRow(releases.last()) {} }

        compose.onNodeWithTag("library-state-frame", useUnmergedTree = true).assertHasNoClickAction()
        compose.onNodeWithContentDescription("More, Second Release", useUnmergedTree = true).performClick()
        compose.onNodeWithText(remove).performClick()

        assertOnlyFirstReleaseRemains()
    }

    @Test fun longPressMenuRemovesOnlyTheSecondReleaseTile() {
        showReleaseTiles()

        compose.onNodeWithTag("library-state-frame", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("More, Second Release", useUnmergedTree = true).assertDoesNotExist()
        val second = tile("Second Release")
        assertTrue(second.fetchSemanticsNode().config[SemanticsActions.CustomActions].any { it.label == remove })
        second.performTouchInput { longClick() }
        compose.onNodeWithText(remove).performClick()

        assertOnlyFirstReleaseRemains()
    }

    @Test fun longPressMenuRemovesOnlyTheSecondTrackTile() {
        showTrackTiles()

        tile("Second Track").performTouchInput { longClick() }
        compose.onNodeWithText(remove).performClick()

        assertOnlyFirstTrackRemains()
    }

    @Test fun customActionRemovesOnlyTheSecondTrackTile() {
        showTrackTiles()

        val action = tile("Second Track").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .single { it.label == remove }
        compose.runOnIdle { assertTrue(action.action()) }

        assertOnlyFirstTrackRemains()
    }

    @Test fun selectionDisablesTheReleaseMenus() {
        show(inLibrary = true, selecting = true) {
            Column {
                LibraryReleaseRow(releases.first()) {}
                LibraryTileRow(listOf({ LibraryReleaseTile(releases.last()) {} }))
            }
        }

        compose.onNodeWithContentDescription("More, First Release", useUnmergedTree = true).assertDoesNotExist()
        val second = tile("Second Release")
        second.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
        second.performTouchInput { longClick() }
        compose.onNodeWithText(remove).assertDoesNotExist()
    }

    private fun assertSavedSign() {
        compose.onNodeWithContentDescription("In Library", useUnmergedTree = true).assertHasClickAction()
        compose.onNodeWithTag("library-state-symbol", useUnmergedTree = true).assertExists()
    }

    private fun showReleaseTiles() = show(inLibrary = true) {
        LibraryTileRow(releases.map { release -> { LibraryReleaseTile(release) {} } })
    }

    private fun showTrackTiles() = show(inLibrary = true) {
        LibraryTileRow(releases.map { release -> { LibraryTrackTile(release.tracks.single()) {} } })
    }

    private fun tile(title: String) = compose.onNode(hasTestTag("library-tile") and hasAnyDescendant(hasText(title)),
        useUnmergedTree = true)

    private fun assertOnlyFirstReleaseRemains() {
        awaitLibrary { library.views.value.releases.none { it.feedGuid == releases.last().feedGuid } }
        assertEquals(listOf(releases.first().feedGuid), library.views.value.releases.map { it.feedGuid })
    }

    private fun assertOnlyFirstTrackRemains() {
        val second = releases.last().tracks.single().trackGuid
        awaitLibrary { library.views.value.allTracks.none { it.trackGuid == second } }
        assertEquals(listOf(releases.first().tracks.single().trackGuid), library.views.value.allTracks.map { it.trackGuid })
    }

    private fun awaitLibrary(ready: () -> Boolean) {
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            ready()
        }
    }

    private fun show(inLibrary: Boolean = false, selecting: Boolean = false, content: @Composable () -> Unit) {
        val files = LibraryFiles(temporary.newFolder())
        LibraryModel().use { seed ->
            val fixture = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary")))
            seed.update(LibraryEvent.Load(fixture.readBytes(), null))
            val source = seed.view("en").releases.first { it.tracks.isNotEmpty() }
            releases = listOf("First", "Second").map { name ->
                val feed = "$name-feed"
                val title = "$name Release"
                val track = source.tracks.first().copy(feedGuid = feed, trackGuid = "$name-track",
                    title = "$name Track", releaseTitle = title, artworkUrl = null, isExplicit = false)
                source.copy(feedGuid = feed, title = title, artworkUrl = null, trackCount = 1, tracks = listOf(track),
                    isExplicit = false)
            }
        }
        LibraryModel().use { model -> LibraryBinding(model, files).update(releases.map(LibraryEvent::AddRelease)) }
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        val lifecycle = owner.lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val language = MutableStateFlow("en")
        val node = MutableStateFlow("")
        val options = MutableStateFlow<NodeOptions?>(null)
        library = LibraryContent(files, { _, _, _ -> error("Unexpected request") }, { System.currentTimeMillis() },
            { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle, node, options, language = language)
        val pages = PageModels({ _, _, _ -> error("Unexpected request") }, options, node, { false },
            { System.currentTimeMillis() }, Dispatchers.Main, Dispatchers.Main, lifecycle, language = language)
        rows = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }
        store.put("library", library)
        store.put("pages", pages)
        store.put("rows", rows)
        awaitLibrary { library.views.value.releases.size == releases.size }

        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLibraryRows provides rows, LocalLibraryList provides inLibrary,
                    LocalSelecting provides selecting, content = content)
            }
        }
    }
}
