package org.rainbrook.rainbrook.ui

import androidx.activity.ComponentDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlaybackQueue
import uniffi.musicindex_ffi.QueueEndAction
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueueResult
import uniffi.musicindex_ffi.QueueView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class UpNextSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aTapInQueuePlaysThatRow() = checkPlay("Queued track")

    @Test fun aTapInNextFromUsesTheFullContextIndex() = checkPlay("Context track")

    @Test fun aTapInHistoryPlaysThatRow() = checkPlay("History track")

    @Test fun nextFromHasQueueActions() = checkMenu("Context track")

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
            assertEquals("The drag handle of Queue must take each movement after the hold, before the list scrolls " +
                "(docs/tasks/queue-row-task-001.md). Consume the changes in PointerEventPass.Initial in UpNextSheet.",
                listOf("Second queued", "Queued track"), queue.view().upNext.map { it.title })
        }
    }

    @Test fun theSheetHasNoDurationOrStateIconAndHandlesOnlyInQueue(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        queue.update(QueueEvent.AddToQueue(listOf(track("Second queued"))))
        show(queue)
        compose.onAllNodes(hasText("2:00", substring = true), useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription("minute", substring = true), useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodes(hasTestTag("library-state-frame"), useUnmergedTree = true).assertCountEquals(0)
        assertEquals(2, queue.view().upNext.size)
        compose.onAllNodesWithContentDescription("Reorder", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun removeTakesOnlyTheSelectedQueueRowAndEndsTheMode(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        val before = queue.view()
        compose.onNodeWithText("Select").performClick()
        listOf("Queued track", "Context track", "History track").forEach { row(it).performClick() }
        compose.onNodeWithText("3 selected").assertIsDisplayed()
        compose.onNodeWithText("Remove").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(emptyList<QueueItem>(), queue.view().upNext)
            assertEquals(before.context, queue.view().context)
            assertEquals(before.history, queue.view().history)
        }
        assertModeEnded()
    }

    @Test fun aTapInSelectModeDoesNotChangeTheCurrentItem(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        val results = show(queue)
        compose.onNodeWithText("Select").performClick()
        listOf("Queued track", "Context track", "History track").forEach {
            row(it).assertIsOff().performClick().assertIsOn()
        }
        compose.onNodeWithText("Current track").assertHasNoClickAction().performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(emptyList<QueueResult>(), results)
            assertEquals("Current track", queue.view().current?.title)
        }
    }

    @Test fun selectModeHasNoRowControlsAndCancelAndBackEndIt(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        val results = show(queue)
        val before = queue.view()
        compose.onNodeWithText("Clear").assertIsDisplayed()
        compose.onNodeWithText("Select").performClick()
        row("Queued track").performClick()
        compose.onAllNodesWithContentDescription("More,", substring = true, useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Reorder", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Clear").assertDoesNotExist()
        compose.onNodeWithText("Select").assertDoesNotExist()
        compose.onNodeWithText("Cancel").performClick()
        assertModeEnded()
        compose.onNodeWithText("Select").performClick()
        compose.onNodeWithText("0 selected").assertIsDisplayed()
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        assertModeEnded()
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(emptyList<QueueResult>(), results)
            assertEquals(before, queue.view())
        }
    }

    @Test fun playNextCopiesInScreenSequenceWithANewCopyId(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        val events = mutableListOf<QueueEvent>()
        show(queue, events)
        repeat(2) {
            compose.onNodeWithText("Select").performClick()
            // The sequence of the taps is not the sequence of the screen.
            compose.onAllNodesWithContentDescription("History track").onLast().performClick()
            compose.onAllNodesWithContentDescription("Context track").onLast().performClick()
            compose.onAllNodesWithContentDescription("Queued track").onLast().performClick()
            compose.onNodeWithText("Actions").performClick()
            compose.onNodeWithText("Play Next").performClick()
            assertModeEnded()
        }
        compose.runOnIdle {
            val batches = events.filterIsInstance<QueueEvent.Batch>()
            assertEquals(2, batches.size)
            assertNotEquals("Each batch event must have a new `copyId` (musicindex ADR 0171 R-QUEUESELECT-3).",
                batches[0].copyId, batches[1].copyId)
            assertEquals(listOf("Queued track", "Context track", "History track"),
                queue.view().upNext.take(3).map { it.title })
        }
    }

    @Test fun removeAndActionsNeedARowThatTheyCanUse(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        compose.onNodeWithText("Select").performClick()
        compose.onNodeWithText("Remove").assertIsNotEnabled()
        compose.onNodeWithText("Actions").assertIsNotEnabled()
        row("History track").performClick()
        compose.onNodeWithText("Remove").assertIsNotEnabled()
        compose.onNodeWithText("Actions").assertIsEnabled()
    }

    @Test fun aQueueChangeKeepsTheSelectedRowsThatStayInTheirSection(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        queue.update(QueueEvent.AddToQueue(listOf(track("Second queued"))))
        val view = mutableStateOf(queue.view())
        show(queue, view = view)
        compose.onNodeWithText("Select").performClick()
        listOf("Queued track", "Second queued", "History track").forEach { row(it).performClick() }
        compose.onNodeWithText("3 selected").assertIsDisplayed()
        compose.runOnIdle {
            queue.update(QueueEvent.Next(QueueEndAction.STOP, false))
            view.value = queue.view()
        }
        compose.waitForIdle()
        assertEquals("Queued track", queue.view().current?.title)
        compose.onNodeWithText("2 selected").assertIsDisplayed()
        row("Second queued").assertIsOn()
        row("History track").assertIsOn()
    }

    @Test fun selectIsNotActiveWithNoRow(): Unit = PlaybackQueue().use { queue ->
        show(queue)
        compose.onNodeWithText("Select").assertIsNotEnabled()
    }

    @Test fun aLargeTextPutsTheTitleBelowTheButtons(): Unit = PlaybackQueue().use { queue ->
        RuntimeEnvironment.setFontScale(1.5f)
        show(queue)
        val select = compose.onNodeWithText("Select").fetchSemanticsNode().boundsInRoot
        val title = compose.onAllNodesWithText("Queue")[0].fetchSemanticsNode().boundsInRoot
        assertTrue("At this scale, the French title breaks inside a word between the two buttons.",
            title.top >= select.bottom)
    }

    @Test fun theContextHeadingHasTheTitle(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        compose.onNodeWithText("Next from: Album").assertIsDisplayed()
    }

    @Test fun theContextHeadingWithNoTitleIsNext(): Unit = PlaybackQueue().use { queue ->
        queue.update(QueueEvent.StartContext(listOf(track("Current track"), track("Context track")), 0u, null))
        show(queue)
        compose.onNodeWithText("Next").assertIsDisplayed()
    }

    @Test fun aHoldAtTheOldHandlePositionInSelectModeDoesNotMoveARow(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        queue.update(QueueEvent.AddToQueue(listOf(track("Second queued"))))
        val results = show(queue)
        val handle = compose.onAllNodesWithContentDescription("Reorder")[1].fetchSemanticsNode().boundsInRoot.center
        compose.onNodeWithText("Select").performClick()
        val row = row("Second queued")
        val origin = row.fetchSemanticsNode().boundsInRoot.topLeft
        row.performTouchInput {
            down(handle - origin)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
            repeat(10) { moveBy(Offset(0f, -9f)) }
            up()
        }
        compose.runOnIdle {
            assertEquals(emptyList<QueueResult>(), results)
            assertEquals(listOf("Queued track", "Second queued"), queue.view().upNext.map { it.title })
        }
    }

    private fun row(title: String) = compose.onNodeWithContentDescription(title)

    private fun assertModeEnded() {
        compose.onNodeWithText("Select").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText("Actions").assertDoesNotExist()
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

    private fun show(queue: PlaybackQueue, events: MutableList<QueueEvent> = mutableListOf(),
        view: MutableState<QueueView> = mutableStateOf(queue.view())): List<QueueResult> {
        val results = mutableListOf<QueueResult>()
        compose.setContent {
            MaterialTheme {
                UpNextSheet(view.value, remember(view.value) { queue.rows() }, queue::selection, onClose = {},
                    onEvent = { event ->
                        events.add(event)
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
