package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.player.PlayButtonAction
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.PagePlay

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageActionRowTest {
    @get:Rule val compose = createComposeRule()
    private val choices = mapOf(PlayButtonAction.PLAY to "Play", PlayButtonAction.PLAY_NEXT to "Play Next",
        PlayButtonAction.ADD_TO_QUEUE to "Add to Queue")
    private val played = mutableListOf<PlayButtonAction>()

    @Before fun initialize() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
    }

    @After fun resetSetting() {
        PlaybackCenter.setPlayButtonAction(PlayButtonAction.PLAY)
    }

    @Test fun theSettingChangesTheTextAndTapAction() {
        show()
        choices.forEach { (choice, label) ->
            select(choice)
            button(label).assertIsDisplayed().performClick()
        }
        compose.runOnIdle { assertEquals(choices.keys.toList(), played) }
    }

    @Test fun aLongPressGivesAllActionsInOrderForEachSetting() {
        show()
        choices.keys.forEach { choice ->
            select(choice)
            val label = choices.getValue(choice)
            button(label).performTouchInput { longClick() }
            val menuItems = choices.values.map { text ->
                compose.onNode(hasText(text) and SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
                    .assertIsDisplayed()
            }
            val positions = menuItems.map { it.fetchSemanticsNode().boundsInRoot.top }
            assertEquals(positions.sorted(), positions)
            menuItems[(choice.ordinal + 1) % menuItems.size].performClick()
        }
        compose.runOnIdle { assertEquals(choices.keys.drop(1) + choices.keys.first(), played) }
    }

    @Test fun talkBackHasAllActionsAndALongPressLabel() {
        show()
        val semantics = button("Play").fetchSemanticsNode().config
        assertEquals("More", semantics[SemanticsActions.OnLongClick].label)
        val actions = semantics[SemanticsActions.CustomActions]
        assertEquals(choices.values.toList(), actions.map { it.label })
        compose.runOnIdle {
            actions.forEach { assertTrue(it.action()) }
            assertEquals(choices.keys.toList(), played)
        }
    }

    @Test fun anInactiveButtonHasNoMenuActions() {
        show(play = PagePlay.NOT_AVAILABLE)
        val play = compose.onNodeWithText("Play").assertIsNotEnabled()
        play.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
            .performTouchInput { longClick() }
        compose.onNodeWithText("Play Next").assertDoesNotExist()
        compose.onNodeWithText("Add to Queue").assertDoesNotExist()
        compose.runOnIdle { assertTrue(played.isEmpty()) }
    }

    @Test fun theSinglesButtonUsesItsOwnTextAndAction() {
        show(label = "Play 3 Singles")
        select(PlayButtonAction.ADD_TO_QUEUE)
        val play = button("Play 3 Singles").assertIsDisplayed()
        play.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
            .performTouchInput { longClick() }
        compose.onNodeWithText("Add to Queue").assertDoesNotExist()
        compose.runOnIdle { played.clear() }
        play.performClick()
        compose.runOnIdle { assertEquals(listOf(PlayButtonAction.PLAY), played) }
    }

    @Test fun aRowWithNoPlayHasItsButtonInTheCenter() {
        show(PagePlay.NONE)
        compose.onNodeWithContentDescription("Shuffle").assertDoesNotExist()
        val button = compose.onNodeWithContentDescription("Right").getUnclippedBoundsInRoot()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertEquals((root.left + root.right).value / 2, (button.left + button.right).value / 2, 1f)
    }

    @Test @Config(qualifiers = "fr-rFR-w360dp-h800dp")
    fun theRoundButtonsKeepTheirWidthInFrench() = checkFrenchWidths()

    @Test @Config(qualifiers = "fr-rFR-w360dp-h800dp", fontScale = 2f)
    fun theRoundButtonsKeepTheirWidthInLargeFrenchText() = checkFrenchWidths()

    private fun checkFrenchWidths() {
        show()
        select(PlayButtonAction.ADD_TO_QUEUE)
        val label = "Ajouter à la file d’attente"
        val play = button(label).assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        val layout = play.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
        assertTrue(layout?.action?.invoke(results) == true)
        assertTrue(results.single().lineCount <= 2)
        val text = results.single()
        assertTrue("The label has more text than the button can show. Layout size ${text.size}.", !text.hasVisualOverflow)
        compose.onNodeWithContentDescription("Aléatoire").assertWidthIsEqualTo(48.dp)
        compose.onNodeWithContentDescription("Right").assertWidthIsEqualTo(48.dp)
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun select(action: PlayButtonAction) = compose.runOnIdle { PlaybackCenter.setPlayButtonAction(action) }

    private fun show(play: PagePlay = PagePlay.AVAILABLE, label: String? = null) {
        PlaybackCenter.setPlayButtonAction(PlayButtonAction.PLAY)
        compose.setContent {
            MaterialTheme {
                PageActionRow(play, label, { played.add(it) }, onShuffle = {},
                    right = { CircleButton(R.drawable.add_default, "Right", onClick = {}) })
            }
        }
    }
}
