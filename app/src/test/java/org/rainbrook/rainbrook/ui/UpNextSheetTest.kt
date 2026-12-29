package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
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
import org.rainbrook.rainbrook.library.QueueAlbumFailure
import uniffi.musicindex_ffi.AddedTo
import uniffi.musicindex_ffi.Addition
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.Pill
import uniffi.musicindex_ffi.PillEvent
import uniffi.musicindex_ffi.PillModel
import uniffi.musicindex_ffi.PlaybackQueue
import uniffi.musicindex_ffi.QueueEndAction
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueueMore
import uniffi.musicindex_ffi.QueueMoreAlbum
import uniffi.musicindex_ffi.QueueResult
import uniffi.musicindex_ffi.QueueSection
import uniffi.musicindex_ffi.QueueView
import uniffi.musicindex_ffi.UndoPillTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp")
class UpNextSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h891dp")
    fun queueToolsKeepTheirBoundsInEnglish() = checkQueueTools("en")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "fr-w360dp-h891dp")
    fun queueToolsKeepTheirBoundsInFrench() = checkQueueTools("fr")

    private fun checkQueueTools(language: String): Unit = PlaybackQueue().use { queue ->
        PillModel().use { pills ->
            val french = language == "fr"
            val random = if (french) "Ajouter un album au hasard" else "Add a Random Album"
            val history = if (french) "Historique" else "History"
            val select = if (french) "Sélectionner" else "Select"
            val menuItem = if (french) null else "More from “An Album”"
            val moreFrom = if (french) "Du même…" else "More from…"
            val album = QueueMoreAlbum("feed", "Current track", "An Album", null)
            val view = mutableStateOf(queue.view())
            val more = mutableStateOf(QueueMore(null, null))
            val pill = mutableStateOf<Pill?>(null)
            var taps = 0
            show(queue, view = view, canAddRandomAlbum = { taps < 2 },
                onAddRandomAlbum = {
                    taps++
                    queue.update(QueueEvent.AddToQueue(listOf(track("Track $taps"))))
                    view.value = queue.view()
                    pills.update(PillEvent.Added(taps.toULong(), Addition(AddedTo.UpNextAlbum("Album $taps"), 1u, 1u),
                        UndoPillTime.Usual, taps.toULong()))
                    pill.value = pills.view(language).pill
                }, pill = { modifier ->
                    pill.value?.let {
                        Box(modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).widthIn(max = 480.dp)) {
                            UndoPill(it, EntityCoverArt.Placeholder) {}
                        }
                    }
                }, more = { more.value })

            val button = compose.onNodeWithContentDescription(random).assertIsDisplayed().assertIsEnabled()
            compose.onNodeWithText(if (french) "Album au hasard" else "Random Album").assertDoesNotExist()
            val bar = compose.onNodeWithTag("queue-tool-bar")
            val tools = listOf(button, compose.onNodeWithText(moreFrom),
                compose.onNode(hasText(history) and hasClickAction()))
            val bounds = tools.map { it.fetchSemanticsNode().boundsInRoot }
            bounds.forEach {
                assertEquals(bounds.first().width, it.width, 1f)
                assertEquals(bounds.first().height, it.height, 1f)
            }
            tools.forEach { it.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)) }
            tools[1].assertIsNotEnabled()
            tools[2].assertIsNotEnabled()
            screenshot("empty", language)
            repeat(2) {
                button.performClick()
                assertEquals(bounds, tools.map { it.fetchSemanticsNode().boundsInRoot })
            }
            button.assertIsNotEnabled()
            compose.onNodeWithText("Track 2").assertIsDisplayed()
            val artwork = compose.onNodeWithTag("pill-artwork").fetchSemanticsNode().boundsInRoot
            assertTrue(artwork.bottom <= bar.fetchSemanticsNode().boundsInRoot.top)
            button.performTouchInput { click() }
            compose.runOnIdle { assertEquals(2, taps) }
            compose.runOnIdle {
                seed(queue)
                view.value = queue.view()
                more.value = QueueMore(album, artistRelease())
            }
            screenshot("bar", language)
            tools[1].performClick()
            if (french) compose.onNode(hasText("Du même album") and hasText("« An Album »")).assertIsDisplayed()
            else compose.onNodeWithText(menuItem!!).assertIsDisplayed()
            screenshot("menu", language)
            if (french) compose.onNode(hasText("Du même album") and hasText("« An Album »")).performClick()
            else compose.onNodeWithText(menuItem!!).performClick()
            tools[2].performClick()
            val inHistory = hasAnyAncestor(hasTestTag("queue-history-sheet"))
            compose.onNode(hasText("History track") and inHistory).assertIsDisplayed()
            compose.onAllNodes(hasTestTag("pill-artwork") and inHistory).assertCountEquals(1)
            compose.onAllNodesWithTag("pill-artwork").assertCountEquals(1)
            screenshot("history", language)
            compose.onNode(hasText(if (french) "Terminé" else "Done") and inHistory).performClick()
            compose.onNodeWithText(select).performClick()
            bar.assertDoesNotExist()
            button.assertDoesNotExist()
            compose.onNodeWithTag("queue-selection-bar").assertIsDisplayed()
            screenshot("select", language)
        }
    }

    private fun screenshot(state: String, language: String) {
        compose.waitForIdle()
        val screenshot = compose.runOnIdle {
            val windows = WindowInspector.getGlobalWindowViews()
            val root = windows.last { it.javaClass.simpleName == "DecorView" }
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also {
                val canvas = Canvas(it)
                root.draw(canvas)
                if (state == "menu") {
                    val popup = windows.single { it.javaClass.simpleName == "PopupLayout" }
                    val location = IntArray(2)
                    val origin = IntArray(2)
                    popup.getLocationOnScreen(location)
                    root.getLocationOnScreen(origin)
                    canvas.translate((location[0] - origin[0]).toFloat(), (location[1] - origin[1]).toFloat())
                    popup.draw(canvas)
                }
            }
        }
        val folder = File("../build/shots/queue-bar").apply { mkdirs() }
        File(folder, "$state-$language.png").outputStream().use {
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test @Config(qualifiers = "fr-w360dp-h891dp")
    fun frenchMoreFromItemsHaveSeparateTitlesAndNames(): Unit = PlaybackQueue().use { queue ->
        val album = QueueMoreAlbum("feed", "track", "An Album", null)
        val release = artistRelease()
        val more = mutableStateOf(QueueMore(album, release))
        show(queue, more = { more.value })
        compose.onNodeWithText("Du même…").performClick()
        compose.onNode(hasText("Du même album") and hasText("« An Album »")).assertIsDisplayed()
        compose.onNode(hasText("Du même artiste") and hasText("Artist")).assertIsDisplayed()
        compose.runOnIdle { more.value = QueueMore(album.copy(title = null), null) }
        compose.onNodeWithText("Du même…").performClick()
        compose.onNode(hasText("Du même album")).assertIsDisplayed()
        compose.onNodeWithText("« An Album »", substring = true).assertDoesNotExist()
        compose.onNode(hasText("Du même artiste")).assertDoesNotExist()
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h891dp")
    fun englishToolTextFits() = checkToolText(1f, "Random Album", "More from…", "History")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h891dp")
    fun largeEnglishToolTextFits() = checkToolText(2f, "Random Album", "More from…", "History")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "fr-w360dp-h891dp")
    fun frenchToolTextFits() = checkToolText(1f, "Album au hasard", "Du même…", "Historique")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "fr-w360dp-h891dp")
    fun largeFrenchToolTextFits() = checkToolText(2f, "Album au hasard", "Du même…", "Historique")

    private fun checkToolText(fontScale: Float, vararg labels: String) = PlaybackQueue().use { queue ->
        RuntimeEnvironment.setFontScale(fontScale)
        show(queue)
        for (label in labels) {
            val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
            val layout = layouts.single()
            assertEquals(minOf(fontScale, 1.5f), layout.layoutInput.density.fontScale, 0f)
            val lastLine = layout.lineCount - 1
            assertTrue(label, !layout.multiParagraph.didExceedMaxLines)
            assertEquals(label, label.length, layout.getLineEnd(lastLine, visibleEnd = true))
            assertTrue(label, layout.getLineBottom(lastLine) <= node.boundsInRoot.height + 1f)
            for (line in 0..lastLine) {
                assertTrue(label, layout.getLineRight(line) - layout.getLineLeft(line) <= node.boundsInRoot.width + 1f)
                val start = layout.getLineStart(line)
                assertTrue(label, start == 0 || label[start - 1].isWhitespace() || label[start].isWhitespace())
            }
        }
    }

    @Test fun menuShowsOnlyAvailableItemsAndKeepsTheFullTitle() = PlaybackQueue().use { queue ->
        val release = artistRelease()
        val title = "A long album title that wraps across more than one line in this menu"
        val album = QueueMoreAlbum("feed", "track", title, null)
        val more = mutableStateOf(QueueMore(album, release))
        val choices = mutableListOf<QueueMoreAlbum?>()
        show(queue, more = { more.value }, onMoreFrom = { item, _ -> choices.add(item) })
        val button = compose.onNodeWithText("More from…")
        button.performClick()
        compose.onNodeWithText("More from “$title”").assertIsDisplayed().performClick()
        compose.runOnIdle { more.value = QueueMore(album.copy(title = null), null) }
        button.performClick()
        compose.onNodeWithText("More from Artist").assertDoesNotExist()
        compose.onNodeWithText("More from This Album").assertIsDisplayed().performClick()
        compose.runOnIdle { more.value = QueueMore(null, release) }
        button.performClick()
        compose.onNodeWithText("More from This Album").assertDoesNotExist()
        compose.onNodeWithText("More from Artist").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(album, album.copy(title = null), null), choices) }
    }

    @Test fun readKeepsToolBoundsAndShowsTheFailureAboveTheTools() = PlaybackQueue().use { queue ->
        seed(queue)
        val view = mutableStateOf(queue.view())
        val album = QueueMoreAlbum("feed", "Current track", null, null)
        val reading = mutableStateOf(false)
        var fail: ((QueueAlbumFailure) -> Unit)? = null
        show(queue, view = view, more = { QueueMore(album, null) }, reading = { reading.value },
            onMoreFrom = { _, callback -> fail = callback; reading.value = true })
        val button = compose.onNodeWithText("More from…")
        val bar = compose.onNodeWithTag("queue-tool-bar")
        val bounds = bar.fetchSemanticsNode().boundsInRoot
        fun startRead() {
            button.performClick()
            compose.onNodeWithText("More from This Album").performClick()
            button.assertIsNotEnabled()
            compose.onNodeWithContentDescription("Loading").assertIsDisplayed()
            assertEquals(bounds, bar.fetchSemanticsNode().boundsInRoot)
        }
        startRead()
        compose.runOnIdle { reading.value = false; fail!!(QueueAlbumFailure.NoOtherTracks) }
        val message = compose.onNodeWithText("This release has no other tracks.").assertIsDisplayed()
        assertTrue(message.fetchSemanticsNode().boundsInRoot.bottom <= bounds.top)
        assertEquals(bounds, bar.fetchSemanticsNode().boundsInRoot)
        startRead()
        message.assertDoesNotExist()
        compose.runOnIdle { reading.value = false; fail!!(QueueAlbumFailure.Read("Read failed")) }
        compose.onNodeWithText("Read failed").assertIsDisplayed()
        compose.runOnIdle {
            queue.update(QueueEvent.PlayRow(QueueSection.UP_NEXT, 0u))
            view.value = queue.view()
        }
        compose.onNodeWithText("Read failed").assertDoesNotExist()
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

    @Test fun historyShowsNewestFirstAndPlaysTheSelectedRow(): Unit = PlaybackQueue().use { queue ->
        queue.update(QueueEvent.StartContext(listOf(track("Older track")), 0u, null))
        seed(queue)
        val events = mutableListOf<QueueEvent>()
        show(queue, events)
        compose.onNodeWithText("History track").assertDoesNotExist()
        compose.onAllNodesWithText("History").assertCountEquals(1)
        openHistory()
        val inHistory = hasAnyAncestor(hasTestTag("queue-history-sheet"))
        compose.onAllNodes(hasText("Select") and inHistory).assertCountEquals(0)
        val recent = compose.onNode(hasText("History track") and inHistory).assertIsDisplayed()
        val older = compose.onNode(hasText("Older track") and inHistory).assertIsDisplayed()
        assertTrue(recent.fetchSemanticsNode().boundsInRoot.top < older.fetchSemanticsNode().boundsInRoot.top)
        recent.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(QueueEvent.PlayRow(QueueSection.HISTORY, 0u), events.single())
            assertEquals("History track", queue.view().current?.title)
        }
        compose.onNodeWithTag("queue-history-sheet").assertIsDisplayed()
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("queue-history-sheet").assertDoesNotExist()
        compose.onNodeWithTag("queue-tool-bar").assertIsDisplayed()
    }

    @Test fun nextFromHasQueueActions() = checkMenu("Context track")

    @Test fun historyHasQueueActions() = checkMenu("History track")

    @Test fun bothHistoryRowsShowWhenTheyHaveTheSameItemId(): Unit = PlaybackQueue().use { queue ->
        val repeated = track("History track")
        queue.update(QueueEvent.StartContext(listOf(repeated), 0u, null))
        seed(queue)
        assertEquals(listOf(repeated.id, repeated.id), queue.view().history.map { it.id })
        show(queue)
        openHistory()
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
        listOf("Queued track", "Context track").forEach { row(it).performClick() }
        compose.onNodeWithText("2 selected").assertIsDisplayed()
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
        listOf("Queued track", "Context track").forEach {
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
            assertEquals(listOf("Queued track", "Context track"),
                queue.view().upNext.take(2).map { it.title })
        }
    }

    @Test fun removeAndActionsNeedARowThatTheyCanUse(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        show(queue)
        compose.onNodeWithText("Select").performClick()
        compose.onNodeWithText("Remove").assertIsNotEnabled()
        compose.onNodeWithText("Actions").assertIsNotEnabled()
        row("Context track").performClick()
        compose.onNodeWithText("Remove").assertIsNotEnabled()
        compose.onNodeWithText("Actions").assertIsEnabled()
    }

    @Test fun aQueueChangeKeepsTheSelectedRowsThatStayInTheirSection(): Unit = PlaybackQueue().use { queue ->
        seed(queue)
        queue.update(QueueEvent.AddToQueue(listOf(track("Second queued"))))
        val view = mutableStateOf(queue.view())
        show(queue, view = view)
        compose.onNodeWithText("Select").performClick()
        listOf("Queued track", "Second queued", "Context track").forEach { row(it).performClick() }
        compose.onNodeWithText("3 selected").assertIsDisplayed()
        compose.runOnIdle {
            queue.update(QueueEvent.Next(QueueEndAction.STOP, false))
            view.value = queue.view()
        }
        compose.waitForIdle()
        assertEquals("Queued track", queue.view().current?.title)
        compose.onNodeWithText("2 selected").assertIsDisplayed()
        row("Second queued").assertIsOn()
        row("Context track").assertIsOn()
    }

    @Test fun selectIsNotActiveWithNoRow(): Unit = PlaybackQueue().use { queue ->
        show(queue)
        compose.onNodeWithText("Select").assertIsNotEnabled()
    }

    @Test fun selectIsNotActiveWithOnlyHistoryRows(): Unit = PlaybackQueue().use { queue ->
        queue.update(QueueEvent.StartContext(listOf(track("History track")), 0u, null))
        queue.update(QueueEvent.StartContext(listOf(track("Current track")), 0u, null))
        show(queue)
        compose.onNodeWithText("Select").assertIsNotEnabled()
        openHistory()
        compose.onNodeWithText("History track").assertIsDisplayed()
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

    private fun openHistory() = compose.onNode(hasText("History") and hasClickAction()).performClick()

    private fun checkMenu(title: String) = PlaybackQueue().use { queue ->
        seed(queue)
        val results = show(queue)
        if (title == "History track") openHistory()
        compose.onNodeWithContentDescription("More, $title").performTouchInput { click() }
        compose.onNodeWithText("Play Next").assertIsDisplayed()
        compose.onNodeWithText("Add to Queue").assertIsDisplayed()
        compose.onNodeWithText("Remove").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<QueueResult>(), results) }
    }

    private fun show(queue: PlaybackQueue, events: MutableList<QueueEvent> = mutableListOf(),
        view: MutableState<QueueView> = mutableStateOf(queue.view()),
        canAddRandomAlbum: () -> Boolean = { false }, onAddRandomAlbum: () -> Unit = {},
        pill: @Composable (Modifier) -> Unit = {}, more: () -> QueueMore = { QueueMore(null, null) },
        reading: () -> Boolean = { false },
        onMoreFrom: (QueueMoreAlbum?, (QueueAlbumFailure) -> Unit) -> Unit = { _, _ -> }): List<QueueResult> {
        val results = mutableListOf<QueueResult>()
        compose.setContent {
            MaterialTheme {
                UpNextSheet(view.value, remember(view.value) { queue.rows() }, queue::selection, onClose = {},
                    onEvent = { event ->
                        events.add(event)
                        results.add(queue.update(event))
                        view.value = queue.view()
                    }, pill = pill, canShuffleUpNext = remember(view.value) { queue.canShuffleUpNext() },
                    canAddRandomAlbum = canAddRandomAlbum(), onAddRandomAlbum = onAddRandomAlbum,
                    more = more(), readingAlbum = reading(), onMoreFrom = onMoreFrom)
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

    private fun artistRelease() = LibraryRelease(false, MediumGroup.MUSIC, "artist-feed", "Artist Album", "Artist",
        null, "Album", null, null, null, null, null, null, null, null, emptyList())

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
