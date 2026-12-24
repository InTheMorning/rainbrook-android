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
import androidx.compose.ui.test.performClick
import androidx.media3.common.VideoSize
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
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
}
