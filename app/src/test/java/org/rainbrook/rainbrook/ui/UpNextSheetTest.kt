package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlaybackQueue
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueueResult

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class UpNextSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aTapInUpNextPlaysThatRow() = checkPlay("Queued track")

    @Test fun aTapInPlayingFromUsesTheFullContextIndex() = checkPlay("Context track")

    @Test fun aTapInHistoryPlaysThatRow() = checkPlay("History track")

    @Test fun playingFromHasQueueActions() = checkMenu("Context track")

    @Test fun historyHasQueueActions() = checkMenu("History track")

    @Test fun bothHistoryRowsShowWhenTheyHaveTheSameItemId(): Unit = PlaybackQueue().use { queue ->
        val repeated = track("History track")
        queue.update(QueueEvent.StartContext(listOf(repeated), 0u, null))
        seed(queue)
        assertEquals(listOf(repeated.id, repeated.id), queue.view().history.map { it.id })
        show(queue)
        compose.onAllNodesWithText(repeated.title).assertCountEquals(2)
    }

    @Test fun theCurrentRowHasNoClickSlideOrMenu(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        compose.onNodeWithText("Current track").assertIsDisplayed().assertHasNoClickAction()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
        compose.onNodeWithContentDescription("More, Current track").assertDoesNotExist()
    }

    @Test fun aLargeFirstStepAfterTheHoldMovesTheRow() = checkDrag(steps = 3, step = -30f)

    @Test fun smallStepsAfterTheHoldMoveTheRow() = checkDrag(steps = 10, step = -9f)

    private fun checkDrag(steps: Int, step: Float): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        queue.update(QueueEvent.AddToQueue(listOf(track("Second queued"))))
        show(queue)
        compose.onAllNodesWithContentDescription("Reorder")[1].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
            repeat(steps) { moveBy(Offset(0f, step)) }
            up()
        }
        compose.runOnIdle {
            assertEquals("The drag handle of Up Next must take each movement after the hold, before the list scrolls " +
                "(docs/tasks/queue-row-task-001.md). Consume the changes in PointerEventPass.Initial in UpNextSheet.",
                listOf("Second queued", "Queued track"), queue.view().upNext.map { it.title })
        }
    }

    private fun checkPlay(title: String): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        val results = show(queue)
        compose.onNodeWithText(title)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(title, (results.single() as QueueResult.Play).item.title)
            assertEquals(title, queue.view().current?.title)
            assertEquals(0.0, queue.view().resumeSeconds, 0.0)
        }
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNode(hasText(title) and SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
            .assertIsDisplayed()
    }

    private fun checkMenu(title: String) = PlaybackQueue().use { queue ->
        seed(queue)
        val results = show(queue)
        compose.onNodeWithContentDescription("More, $title").performTouchInput { click() }
        compose.onNodeWithText("Play Next").assertIsDisplayed()
        compose.onNodeWithText("Add to Queue").assertIsDisplayed()
        compose.onNodeWithText("Remove").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<QueueResult>(), results) }
    }

    private fun show(queue: PlaybackQueue): List<QueueResult> {
        val view = mutableStateOf(queue.view())
        val results = mutableListOf<QueueResult>()
        compose.setContent {
            MaterialTheme {
                UpNextSheet(view.value, onClose = {}, onEvent = { event ->
                    results.add(queue.update(event))
                    view.value = queue.view()
                }, pill = {})
            }
        }
        return results
    }

    private fun seed(queue: PlaybackQueue) {
        queue.update(QueueEvent.StartContext(listOf(track("History track")), 0u, null))
        queue.update(QueueEvent.StartContext(
            listOf(track("Passed track"), track("Current track"), track("Context track")), 1u, "Album",
        ))
        queue.update(QueueEvent.AddToQueue(listOf(track("Queued track"))))
        queue.update(QueueEvent.SetResumeSeconds(42.0))
    }

    private fun track(title: String) = QueueItem(
        group = MediumGroup.MUSIC,
        id = title,
        feedGuid = "feed",
        trackGuid = title,
        title = title,
        artist = null,
        imageUrl = null,
        audioUrl = "https://example.org/audio.mp3",
        candidates = emptyList(),
        durationSeconds = 120.0,
        isExplicit = false,
        versions = emptyList(),
    )
}
