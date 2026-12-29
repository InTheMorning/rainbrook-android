package org.rainbrook.rainbrook.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.SeekRow
import uniffi.musicindex_ffi.TransportSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class FullScreenVideoTest {
    @get:Rule val compose = createEmptyComposeRule()

    class ControlsActivity : ComponentActivity() {
        var playing by mutableStateOf(true)
        var seekable by mutableStateOf(true)
        var open by mutableStateOf(true)
        var mainActions = 0
        val seeks = mutableListOf<SeekRequest>()

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent {
                MaterialTheme {
                    if (open) {
                        FullScreenVideo(
                            video = PlayerVideoState(isPlaying = playing),
                            controller = null,
                            state = PlayerScreenView(
                                null, if (playing) MainControl.PAUSE else MainControl.PLAY, true, false, null,
                                SeekRow("0:15", "-0:45", "15 seconds of 1 minute", 0.25),
                            ),
                            source = TransportSource.TRACK,
                            duration = 60.0.takeIf { seekable },
                            mediaId = "video",
                            onMainAction = { mainActions++ },
                            onSeek = { seeks.add(it) },
                            onClose = { open = false },
                        )
                    }
                }
            }
        }
    }

    @Test fun controlsHideTogetherAndThePictureActionShowsThemAgain() = withControls { activity ->
        fun close() = compose.onNodeWithContentDescription(activity.getString(R.string.close))
        fun pause() = compose.onNodeWithContentDescription(activity.getString(R.string.action_pause))
        fun position() = compose.onNodeWithContentDescription(activity.getString(R.string.position))
        fun picture() = compose.onNode(hasClickAction())
        val showControls = activity.getString(R.string.show_controls)
        close().assertExists()
        pause().assertExists()
        position().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "15 seconds of 1 minute"))
        compose.onNodeWithText("0:15").assertExists()
        compose.onNodeWithText("-0:45").assertExists()

        compose.mainClock.advanceTimeBy(3100)
        close().assertDoesNotExist()
        pause().assertDoesNotExist()
        position().assertDoesNotExist()
        picture().assert(SemanticsMatcher("Click action with label \"$showControls\"") {
            it.config[SemanticsActions.OnClick].label == showControls
        })
        picture().performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        compose.runOnIdle { Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(100)
        close().assertExists()
        pause().assertExists()
        position().assertExists()

        compose.mainClock.advanceTimeBy(3100)
        picture().assertExists()
        compose.runOnIdle {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(100)
        picture().assertDoesNotExist()
    }

    @Test fun controlsStayVisibleDuringPauseAndCallThePlayerActions() = withControls { activity ->
        compose.runOnIdle { activity.playing = false }
        compose.mainClock.advanceTimeBy(3100)
        val play = compose.onNodeWithContentDescription(activity.getString(R.string.action_play))
        val close = compose.onNodeWithContentDescription(activity.getString(R.string.close))
        val position = compose.onNodeWithContentDescription(activity.getString(R.string.position))
        close.assertExists()
        play.performClick()
        position.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(42f)) }
        compose.runOnIdle {
            assertEquals(1, activity.mainActions)
            assertEquals(listOf(SeekRequest("video", 42.0)), activity.seeks)
            activity.seekable = false
        }
        compose.mainClock.advanceTimeBy(100)
        position.assertDoesNotExist()
        close.assertExists()
        play.assertExists()
    }

    @Test fun usingTheMainControlRestartsTheTimeout() = withControls { activity ->
        val pause = compose.onNodeWithContentDescription(activity.getString(R.string.action_pause))
        compose.mainClock.advanceTimeBy(2200)
        pause.performClick()
        compose.mainClock.advanceTimeBy(1200)
        pause.assertExists()
        compose.mainClock.advanceTimeBy(2000)
        pause.assertDoesNotExist()
    }

    private fun withControls(test: (ControlsActivity) -> Unit) {
        compose.mainClock.autoAdvance = false
        val controller = Robolectric.buildActivity(ControlsActivity::class.java).setup()
        try {
            compose.mainClock.advanceTimeBy(100)
            test(controller.get())
        } finally {
            controller.closeComposeActivity()
        }
    }
}
