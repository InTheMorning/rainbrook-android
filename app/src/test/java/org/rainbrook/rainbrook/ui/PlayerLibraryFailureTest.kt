package org.rainbrook.rainbrook.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryRowModel
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.ShownTrack
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

/** The player shows the failure of a Library add below its control row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerLibraryFailureTest {
    @get:Rule val temporary = TemporaryFolder()
    private val store = ViewModelStore()

    @After fun cleanup() = store.clear()

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun failedRow(item: LibraryItem): LibraryRowModel = row().apply { add(item) }

    private fun row(): LibraryRowModel {
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val pages = PageModels({ _, _, _ -> HttpResult(404, byteArrayOf()) }, options, MutableStateFlow(""), { false },
            { System.currentTimeMillis() }, Dispatchers.Main, Dispatchers.Main, lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> throw IOException("No network in the test") },
            { System.currentTimeMillis() }, { 1_800_000_000 }, Dispatchers.Main, Dispatchers.Main, lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }
        store.put("pages", pages); store.put("library", library); store.put("row", row)
        return row
    }

    // The emulator walk of 2026-12-20 found no feedback after a failed add from the player.
    @Test fun playerShowsTheFailureOfAFailedLibraryAddBelowTheControls() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val item = LibraryItem.Track("feed", "track")
        val row = failedRow(item)
        val view = PlayerScreenView("Connecting", MainControl.PLAY, true, true, null, null)
        for (shown in listOf(item, LibraryItem.Track("feed", "other"))) {
            withContent({
                CompositionLocalProvider(LocalLibraryRows provides row) {
                    PlayerScreen("Station", view, ShownTrack("Artist", "Song", null, CoverSource.Index), {}, {}, true,
                        TransportSource.ICECAST_STATION, null, null, {}, {}, {}, false, {}, libraryItem = shown)
                }
            }) { nodes ->
                val text = requireNotNull(row.failure.value).let { it.text ?: "musicindex is not available" }
                val found = nodes().any { text in it.texts() }
                if (shown == item) assertTrue("The failure text is missing: $text", found)
                else assertFalse("The failure of another item must not show", found)
            }
        }
    }
}
