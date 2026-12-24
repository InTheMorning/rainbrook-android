package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.PlayerScreenView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MiniPlayerControlTest {
    @get:Rule val compose = createComposeRule()

    // ADR 0012 R-LOOK-6 item 3.
    @Test fun theControlIsACircleOf36DpInATargetOf52Dp() {
        var clicks = 0
        show(MainControl.PAUSE, enabled = true) { clicks++ }

        compose.onNodeWithTag("mini-control-circle", useUnmergedTree = true)
            .assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(36.dp)
        val button = compose.onNode(hasClickAction())
        button.assertWidthIsEqualTo(52.dp).assertHeightIsEqualTo(52.dp)
        button.performClick()
        assertEquals(1, clicks)
    }

    @Test fun aControlWithNoActionIsNotActive() {
        show(MainControl.PLAY, enabled = false) {}

        compose.onNodeWithContentDescription("Play").assertIsNotEnabled()
    }

    private fun show(control: MainControl, enabled: Boolean, onClick: () -> Unit) {
        compose.setContent {
            MaterialTheme { MainControl(PlayerScreenView(null, control, enabled, true, null, null), onClick) }
        }
    }
}
