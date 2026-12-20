package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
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
        compose.onNodeWithText("Play Next").assertExists()
        compose.onNodeWithText("Add to Queue").performClick()
        compose.onNodeWithText("Play Next").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.ADD_TO_QUEUE), sent)
    }

    @Test fun fullRightSlidePlaysNext() {
        show()
        compose.onNodeWithTag("track").performTouchInput { swipeRight() }
        compose.onNodeWithText("Play Next").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.PLAY_NEXT), sent)
    }

    @Test fun fullLeftSlideOpensTheListButtons() {
        show()
        compose.onNodeWithTag("track").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Add to Library").assertExists()
        compose.onNodeWithText("Download").assertExists()
        assertEquals(emptyList<TrackRowAction>(), sent)
    }

    @Test fun fullLeftSlideRemovesTheUpNextItem() {
        show(TrackRowPlace.UP_NEXT)
        compose.onNodeWithTag("track").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Remove").assertDoesNotExist()
        assertEquals(listOf(TrackRowAction.REMOVE_FROM_UP_NEXT), sent)
    }

    @Test fun selectedRowHasNoSlideActions() {
        show(selecting = true)
        assertNull(rowActions())
        compose.onNodeWithTag("track").performTouchInput { swipeRight() }
        compose.onNodeWithText("Play Next").assertDoesNotExist()
        assertEquals(emptyList<TrackRowAction>(), sent)
    }

    private fun show(place: TrackRowPlace = TrackRowPlace.LIST, selecting: Boolean = false) {
        val actions = trackRowActions(TrackRowInput(place, LibraryItemState.NotInLibrary, selecting, true, false))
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
