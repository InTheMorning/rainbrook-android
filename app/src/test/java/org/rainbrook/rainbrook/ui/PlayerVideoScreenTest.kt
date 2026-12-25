package org.rainbrook.rainbrook.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.media3.common.VideoSize
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.TransportSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class PlayerVideoScreenTest {
    @get:Rule val compose = createEmptyComposeRule()

    class VideoActivity : ComponentActivity() {
        var video by mutableStateOf<PlayerVideoState?>(null)

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            PlaybackCenter.initialize(application)
            setContent {
                MaterialTheme {
                    PlayerScreen(
                        station = "Station",
                        state = PlayerScreenView(null, MainControl.PAUSE, true, true, null, null),
                        track = null,
                        onClose = {},
                        onMainAction = {},
                        source = TransportSource.ICECAST_STATION,
                        duration = null,
                        mediaId = "station",
                        onSeek = {},
                        onPrevious = {},
                        onNext = {},
                        hasCurrent = false,
                        onUpNext = {},
                        video = video,
                    )
                }
            }
        }
    }

    private val picture = PlayerVideoState().source(true, VideoSize(1280, 720), true)

    private fun fullScreenAction(label: String) = compose.onNode(
        SemanticsMatcher("Click action with label \"$label\"") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == label
        },
    )

    @Test fun onlyVisibleVideoHasTheFullScreenAction() {
        val controller = Robolectric.buildActivity(VideoActivity::class.java).setup()
        try {
            val activity = controller.get()
            val action = fullScreenAction(activity.getString(R.string.full_screen))
            compose.runOnIdle { activity.video = PlayerVideoState() }
            action.assertDoesNotExist()
            compose.runOnIdle { activity.video = picture }
            action.assertDoesNotExist()
            compose.runOnIdle { activity.video = picture.firstFrame() }
            action.assertExists()
        } finally {
            controller.closeComposeActivity()
        }
    }

    @Test fun fullScreenSurvivesRecreationAndBackClosesIt() {
        val controller = Robolectric.buildActivity(VideoActivity::class.java).setup()
        try {
            val activity = controller.get()
            val action = fullScreenAction(activity.getString(R.string.full_screen))
            val close = compose.onNodeWithContentDescription(activity.getString(R.string.close))
            compose.runOnIdle { activity.video = picture.firstFrame() }
            action.performClick()
            close.assertExists()
            controller.recreate()
            close.assertExists()
            compose.runOnIdle { controller.get().video = picture.firstFrame() }
            close.assertExists()
            compose.runOnIdle {
                (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
            }
            close.assertDoesNotExist()
            action.assertExists()
            action.performClick()
            close.assertExists()
            compose.runOnIdle { controller.get().video = PlayerVideoState() }
            close.assertDoesNotExist()
        } finally {
            controller.closeComposeActivity()
        }
    }

    /** musicindex ADR 0165 R-VIDEO-1 item 2. The picture itself needs a controller, so the emulator shows its corners. */
    @Test fun theCoverSquareStaysBehindThePicture() {
        val controller = Robolectric.buildActivity(VideoActivity::class.java).setup()
        try {
            val fill = compose.onNodeWithTag("track-artwork-placeholder", useUnmergedTree = true)
            compose.runOnIdle { controller.get().video = PlayerVideoState() }
            val cover = fill.fetchSemanticsNode().boundsInRoot
            compose.runOnIdle { controller.get().video = picture.firstFrame() }
            assertEquals(cover, fill.fetchSemanticsNode().boundsInRoot)
        } finally {
            controller.closeComposeActivity()
        }
    }

    /** musicindex ADR 0165 R-VIDEO-2 item 8. */
    @Test fun aTurnOfThePhoneOpensAndClosesFullScreen() {
        val controller = Robolectric.buildActivity(VideoActivity::class.java).setup()
        try {
            val close = compose.onNodeWithContentDescription(controller.get().getString(R.string.close))
            fun turn(qualifier: String) {
                RuntimeEnvironment.setQualifiers(qualifier)
                controller.recreate()
                compose.waitForIdle()
            }
            compose.runOnIdle { controller.get().video = picture.firstFrame() }
            close.assertDoesNotExist()
            turn("w891dp-h411dp-land")
            close.assertExists()
            compose.runOnIdle { controller.get().video = picture.firstFrame() }
            close.assertExists()
            close.performClick()
            close.assertDoesNotExist()
            turn("w411dp-h891dp-port")
            close.assertDoesNotExist()
            compose.runOnIdle { controller.get().video = picture.firstFrame() }
            turn("w891dp-h411dp-land")
            close.assertExists()
            turn("w411dp-h891dp-port")
            close.assertDoesNotExist()
        } finally {
            controller.closeComposeActivity()
        }
    }
}
