package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.rainbrook.rainbrook.cover.EntityCoverArt
import uniffi.musicindex_ffi.AddedTo
import uniffi.musicindex_ffi.Addition
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.Pill
import uniffi.musicindex_ffi.PillEvent
import uniffi.musicindex_ffi.PillModel
import uniffi.musicindex_ffi.PlaybackQueue
import uniffi.musicindex_ffi.QueueEndAction
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueueResult
import uniffi.musicindex_ffi.QueueView
import uniffi.musicindex_ffi.UndoPillTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class UpNextSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun randomAlbumBarKeepsItsPosition() = checkRandomAlbumBar("en", "Add a Random Album", "Undo")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "fr-w360dp-h891dp")
    fun randomAlbumBarKeepsItsPositionInFrench() =
        checkRandomAlbumBar("fr", "Ajouter un album au hasard", "Annuler")

    private fun checkRandomAlbumBar(language: String, buttonText: String, undoText: String): Unit =
        PlaybackQueue().use { queue ->
            PillModel().use { pills ->
                val view = mutableStateOf(queue.view())
                val pill = mutableStateOf<Pill?>(null)
                val albums = listOf("First Album", "Second Album")
                val cover = EntityCoverArt.Placeholder
                var taps = 0
                show(queue, view = view, canAddRandomAlbum = { view.value.upNext.size < albums.size },
                    onAddRandomAlbum = {
                        val title = albums[taps++]
                        queue.update(QueueEvent.AddToQueue(listOf(track("Track $taps"))))
                        view.value = queue.view()
                        pills.update(PillEvent.Added(taps.toULong(), Addition(AddedTo.UpNextAlbum(title), 1u, 1u),
                            UndoPillTime.Usual, taps.toULong()))
                        pill.value = pills.view(language).pill
                    }, pill = { modifier ->
                        pill.value?.let {
                            Box(modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).widthIn(max = 480.dp)) {
                                UndoPill(it, cover) {}
                            }
                        }
                    })

                val button = compose.onNodeWithText(buttonText).assertIsDisplayed().assertIsEnabled()
                val bar = compose.onNodeWithTag("queue-random-album-bar")
                val originalBounds = button.fetchSemanticsNode().boundsInRoot
                button.performClick()
                button.assertIsEnabled()
                compose.onNodeWithText("Track 1").assertIsDisplayed()
                assertEquals(originalBounds, button.fetchSemanticsNode().boundsInRoot)
                button.performClick()
                button.assertIsNotEnabled()
                compose.onNodeWithText("Track 2").assertIsDisplayed()
                compose.onNodeWithText(requireNotNull(pill.value).text).assertIsDisplayed()
                assertEquals(originalBounds, button.fetchSemanticsNode().boundsInRoot)
                val barTop = bar.fetchSemanticsNode().boundsInRoot.top
                val artBounds = compose.onNodeWithTag("pill-artwork").fetchSemanticsNode().boundsInRoot
                assertTrue(artBounds.bottom <= barTop)
                assertTrue(compose.onNodeWithText(undoText).fetchSemanticsNode().boundsInRoot.bottom <= barTop)
                button.performTouchInput { click() }
                compose.runOnIdle { assertEquals(2, taps) }

                val folder = File("build/shots/play-button-task-002").apply { mkdirs() }
                val screenshot = compose.runOnIdle {
                    val sheet = requireNotNull(ShadowDialog.getLatestDialog().window).decorView
                    Bitmap.createBitmap(sheet.width, sheet.height, Bitmap.Config.ARGB_8888).also {
                        sheet.draw(Canvas(it))
                    }
                }
                File(folder, "random-album-$language.png").outputStream().use {
                    assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }

                compose.onNodeWithText(if (language == "fr") "Sélectionner" else "Select").performClick()
                bar.assertDoesNotExist()
                button.assertDoesNotExist()
                compose.onNodeWithTag("queue-selection-bar").assertIsDisplayed()
            }
        }

    @Test fun shuffleAppearsNextToClearAndHidesInSelectMode(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        queue.update(QueueEvent.AddToQueue(listOf(track("Second queued"))))
        val events = mutableListOf<QueueEvent>()
        show(queue, events)

        val shuffle = compose.onNodeWithText("Shuffle").assertIsDisplayed().assertIsEnabled()
        val clear = compose.onNodeWithText("Clear").assertIsDisplayed()
        val shuffleBounds = shuffle.fetchSemanticsNode().boundsInRoot
        val clearBounds = clear.fetchSemanticsNode().boundsInRoot
        assertTrue(shuffleBounds.right <= clearBounds.left)
        assertEquals(shuffleBounds.center.y, clearBounds.center.y, 0.5f)
        shuffle.performClick()
        compose.runOnIdle { assertTrue(events.single() is QueueEvent.ShuffleUpNext) }

        compose.onNodeWithText("Select").performClick()
        shuffle.assertDoesNotExist()
        clear.assertDoesNotExist()
    }

    @Test fun shuffleIsInactiveWithOneItemAndHiddenWithNoItems(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        compose.onNodeWithText("Shuffle").assertIsNotEnabled()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Shuffle").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "fr-rFR-w360dp-h891dp", fontScale = 2f)
    fun shuffleAndClearAreBelowTheHeadingWithLargeFrenchText(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        val heading = compose.onAllNodesWithText("File d’attente").onLast().fetchSemanticsNode().boundsInRoot
        val shuffle = compose.onNodeWithText("Aléatoire").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val clear = compose.onNodeWithText("Effacer").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(heading.bottom <= shuffle.top)
        assertTrue(shuffle.right <= clear.left)
    }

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
        view: MutableState<QueueView> = mutableStateOf(queue.view()),
        canAddRandomAlbum: () -> Boolean = { false }, onAddRandomAlbum: () -> Unit = {},
        pill: @Composable (Modifier) -> Unit = {}): List<QueueResult> {
        val results = mutableListOf<QueueResult>()
        compose.setContent {
            MaterialTheme {
                UpNextSheet(view.value, remember(view.value) { queue.rows() }, queue::selection, onClose = {},
                    onEvent = { event ->
                        events.add(event)
                        results.add(queue.update(event))
                        view.value = queue.view()
                    }, pill = pill, canShuffleUpNext = remember(view.value) { queue.canShuffleUpNext() },
                    canAddRandomAlbum = canAddRandomAlbum(), onAddRandomAlbum = onAddRandomAlbum)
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
