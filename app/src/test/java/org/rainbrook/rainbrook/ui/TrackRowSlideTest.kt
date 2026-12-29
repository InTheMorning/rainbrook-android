package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowInput
import uniffi.musicindex_ffi.TrackRowPlace
import uniffi.musicindex_ffi.trackRowActions

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackRowSlideTest {
    @get:Rule val compose = createComposeRule()
    private val sent = mutableListOf<TrackRowAction>()

    @Test fun listRowHasTheFourSlideActions() {
        show()
        assertEquals(listOf("Play Next", "Add to Queue", "Add to Library", "Download"),
            rowActions()?.map { it.label })
    }

    @Test fun partialRightSlideOpensTheButtonsAndTapClosesThem() {
        show()
        compose.onNodeWithTag("track").performTouchInput { swipeRight(endX = width * .5f) }
        compose.onNodeWithContentDescription("Play Next").assertExists()
        compose.onNodeWithContentDescription("Add to Queue").performClick()
        compose.onNodeWithContentDescription("Play Next").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.ADD_TO_QUEUE), sent)
    }

    @Test fun fullRightSlidePlaysNext() {
        show()
        compose.onNodeWithTag("track").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Play Next").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.PLAY_NEXT), sent)
    }

    @Test fun fullLeftSlideOpensTheListButtons() {
        show()
        compose.onNodeWithTag("track").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Add to Library").assertExists()
        compose.onNodeWithContentDescription("Download").assertExists()
        assertEquals(emptyList<TrackRowAction>(), sent)
    }

    @Test fun fullLeftSlideRemovesTheUpNextItem() {
        show(TrackRowPlace.UP_NEXT)
        compose.onNodeWithTag("track").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Remove").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.REMOVE_FROM_UP_NEXT), sent)
    }

    @Test fun fullLeftSlideMarksANewTrackAsHeard() {
        show(TrackRowPlace.NEW)
        assertTrue(rowActions().orEmpty().any { it.label == "Mark as Heard" })
        compose.onNodeWithTag("track").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Mark as Heard").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.MARK_HEARD), sent)
    }

    @Test fun selectedRowHasNoSlideActions() {
        show(selecting = true)
        assertNull(rowActions())
        compose.onNodeWithTag("track").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Play Next").assertDoesNotExist()
        assertEquals(emptyList<TrackRowAction>(), sent)
    }

    @Test fun eachSlideButtonHasOneImageAndItsBindingLabel() {
        val items = listOf(
            TrackRowPlace.LIST to LibraryItemState.NotInLibrary,
            TrackRowPlace.LIST to LibraryItemState.Downloaded,
            TrackRowPlace.NEW to LibraryItemState.InLibrary,
            TrackRowPlace.PLAYLIST to LibraryItemState.InLibrary,
            TrackRowPlace.UP_NEXT to LibraryItemState.InLibrary,
        ).flatMap { (place, state) ->
            val actions = trackRowActions(TrackRowInput(place, state, false, true, false, false), "en")
            actions.leading + actions.trailing
        }.distinctBy { it.action }

        withContent({
            SlideButtons(items, 48.dp, Modifier.heightIn(max = 64.dp), Arrangement.Start, open = true) {}
        }, useUnmergedTree = true) { nodes ->
            val semantics = nodes()
            val buttons = semantics.filter { SemanticsActions.OnClick in it.config }.sortedBy { it.boundsInRoot.left }
            assertEquals(items.size, buttons.size)
            assertTrue(semantics.none { SemanticsProperties.Text in it.config })
            items.zip(buttons).forEach { (item, button) ->
                val image = button.children.single()
                assertEquals(Role.Image, image.config[SemanticsProperties.Role])
                assertEquals(listOf(item.label), image.config[SemanticsProperties.ContentDescription])
            }
        }
    }

    @Test fun slideActionsUseTheSixColors() {
        val expected = mapOf(
            TrackRowAction.PLAY_NEXT to 0xFFBF5AF2,
            TrackRowAction.ADD_TO_QUEUE to 0xFFC45F00,
            TrackRowAction.DOWNLOAD to 0xFF0A84FF,
            TrackRowAction.ADD_TO_LIBRARY to 0xFF248A3D,
            TrackRowAction.MARK_HEARD to 0xFF636366,
            TrackRowAction.REMOVE_DOWNLOAD to 0xFF636366,
            TrackRowAction.REMOVE_FROM_LIBRARY to 0xFF636366,
            TrackRowAction.REMOVE_FROM_PLAYLIST to 0xFFFF453A,
            TrackRowAction.REMOVE_FROM_UP_NEXT to 0xFFFF453A,
        )
        expected.forEach { (action, color) ->
            assertEquals(action.name, color.toInt(), action.glyph().color.toArgb())
        }
    }

    @Test fun queueActionsUseTheListWithThePlayMark() {
        val fix = "musicindex ADR 0154 R-SLIDEICON-1: Play Next has the play mark at the top, Add to Queue at the end."
        assertEquals(fix, R.drawable.playlist_play_first_default, TrackRowAction.PLAY_NEXT.glyph().drawable)
        assertEquals(fix, R.drawable.playlist_play_default, TrackRowAction.ADD_TO_QUEUE.glyph().drawable)
    }

    private fun show(place: TrackRowPlace = TrackRowPlace.LIST, selecting: Boolean = false) {
        val actions = trackRowActions(TrackRowInput(place, LibraryItemState.NotInLibrary, selecting, true, false, false), "en")
        compose.setContent {
            MaterialTheme {
                TrackRowSlide(actions, { sent.add(it) }) { modifier ->
                    Text("Track", modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("track").clickable {})
                }
            }
        }
    }

    private fun rowActions() = compose.onNodeWithTag("track").fetchSemanticsNode().config
        .getOrNull(SemanticsActions.CustomActions)
}
