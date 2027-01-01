package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.ListMenu
import uniffi.musicindex_ffi.ListMenuChoice
import uniffi.musicindex_ffi.ListMenuEntry
import uniffi.musicindex_ffi.ListMenuGroup
import uniffi.musicindex_ffi.ListSort

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ListMenuButtonTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyTheGroupWithAHeadingHasASelectedEntry() {
        val choices = mutableListOf<ListMenuChoice>()
        val newest = ListMenuEntry(ListMenuChoice.Sort(ListSort.NEWEST), "Newest", checked = true)
        val oldest = ListMenuEntry(ListMenuChoice.Sort(ListSort.OLDEST), "Oldest", checked = false)
        val select = ListMenuEntry(ListMenuChoice.Select, "Select", checked = false)
        val menu = ListMenu(
            listOf(ListMenuGroup("Sort", listOf(newest, oldest)), ListMenuGroup(null, listOf(select))),
            filterActive = false, accessibleName = "List Options, now Newest",
        )
        compose.setContent { MaterialTheme { ListMenuButton(menu) { choices.add(it) } } }
        val button = compose.onNodeWithContentDescription(menu.accessibleName)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        button.performClick()
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertCountEquals(1)
        compose.onNodeWithText(newest.label).assertIsSelected().performClick()
        compose.onNodeWithText("Sort").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<ListMenuChoice>(), choices) }

        button.performClick()
        compose.onNodeWithText(oldest.label).assertIsNotSelected()
        compose.onNodeWithText(select.label).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
            .performClick()
        compose.runOnIdle { assertEquals(listOf<ListMenuChoice>(ListMenuChoice.Select), choices) }
    }

    @Test fun selectStartsAtTheTextOfTheOtherEntriesOnlyInAMenuWithCheckMarks() {
        val select = ListMenuGroup(null, listOf(ListMenuEntry(ListMenuChoice.Select, "Select", checked = false)))
        val sort = ListMenuGroup("Sort", listOf(ListMenuEntry(ListMenuChoice.Sort(ListSort.NEWEST), "Newest", checked = true)))
        var menu by mutableStateOf(ListMenu(listOf(sort, select), filterActive = false, accessibleName = "List Options"))
        compose.setContent { MaterialTheme { ListMenuButton(menu) {} } }
        fun left(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().left
        compose.onNodeWithContentDescription("List Options").performClick()
        val withCheckMarks = left("Select")
        assertEquals(left("Newest"), withCheckMarks)
        compose.runOnIdle { menu = menu.copy(groups = listOf(select)) }
        assertTrue(left("Select") < withCheckMarks)
    }
}
