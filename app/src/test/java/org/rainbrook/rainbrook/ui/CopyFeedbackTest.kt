package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.InfoMenuAction
import uniffi.musicindex_ffi.InfoMenuEntry
import uniffi.musicindex_ffi.InfoMenuGroup
import uniffi.musicindex_ffi.InfoMenuState

/**
 * The in-app "Copied" label shows only below Android 13 (API 33), where the system shows no copy confirmation.
 * The offline Robolectric set has only SDK 35, so the API rule is checked with its numbers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CopyFeedbackTest {
    @get:Rule val compose = createComposeRule()

    private val state = InfoMenuState(
        listOf(InfoMenuGroup("Song", listOf(InfoMenuEntry("Copy Title", InfoMenuAction.CopyText("Song title"))))), true)

    @Test fun theAppConfirmsACopyOnlyBelowApi33() {
        assertTrue(showsInAppCopyFeedback(32))
        assertFalse(showsInAppCopyFeedback(33))
        assertFalse(showsInAppCopyFeedback(35))
    }

    @Test fun theLabelIsOffWhereTheSystemConfirmsTheCopy() {
        compose.setContent { MaterialTheme { PlayerInfoMenu(state, {}) } }
        copy()
        compose.onNodeWithTag("copiedLabel").assertDoesNotExist()
    }

    @Test fun theLabelIsOnWhereTheSystemDoesNotConfirmTheCopy() {
        compose.setContent { MaterialTheme { PlayerInfoMenu(state, {}, inAppCopyFeedback = true) } }
        copy()
        compose.onNodeWithTag("copiedLabel").assertExists()
    }

    private fun copy() {
        compose.onNodeWithTag("infoButton").performClick()
        compose.onNodeWithText("Copy Title").performClick()
        compose.waitForIdle()
    }
}
