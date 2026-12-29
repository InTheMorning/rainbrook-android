package org.rainbrook.rainbrook.ui

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.audio.MoodbarColors
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.seekForMediaItem
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.MoodbarPart
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.SeekRow
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.WindowRow
import uniffi.musicindex_ffi.moodbarStepsPerSecond

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSeekRowTest {
    @get:Rule val compose = createEmptyComposeRule()

    class SeekActivity : ComponentActivity() {
        var mediaId by mutableStateOf("queue:one")
        var duration by mutableStateOf(600.0)
        var source by mutableStateOf(TransportSource.TRACK)
        internal var look by mutableStateOf(SeekLook.GRAY)
        internal var moodbar by mutableStateOf<MoodbarColors?>(null)
        internal var lensSample by mutableStateOf<SeekGesture.State.Lens?>(null)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var playedGray = Color.Unspecified
        var restGray = Color.Unspecified
        var plainPlayed = Color.Unspecified
        var panel = Color.Unspecified
        var realPlayer = false
        var playerHeight = 350.dp
        var barPadding = 240.dp
        var closes = 0
        val seeks = mutableListOf<SeekRequest>()
        val haptics = mutableListOf<HapticFeedbackType>()
        private val hapticFeedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                haptics.add(hapticFeedbackType)
            }
        }

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            PlaybackCenter.initialize(application)
            setContent {
                CompositionLocalProvider(LocalHapticFeedback provides hapticFeedback, LocalLayoutDirection provides direction) {
                    MaterialTheme { Content() }
                }
            }
        }

        @Composable
        private fun Content() {
            playedGray = MaterialTheme.colorScheme.onSurfaceVariant
            restGray = SuiteColors.value("button-fill", isSystemInDarkTheme())
            plainPlayed = MaterialTheme.colorScheme.primary
            panel = MaterialTheme.colorScheme.surfaceContainer
            val screen = PlayerScreenView(null, MainControl.PLAY, true, false,
                WindowRow(0.0, 600.0, 300.0, 300.0, "5:00 behind live", "5 minutes behind live", true)
                    .takeIf { source == TransportSource.HLS_STATION },
                SeekRow("5:00", "-5:00", "5 minutes of 10 minutes", 0.5)
                    .takeIf { source == TransportSource.TRACK })
            val lens = lensSample
            if (lens != null) {
                Box(Modifier.width(300.dp).background(panel)) {
                    SeekLensBand(lens, 300, 64, SeekColors(playedGray, restGray), false, moodbar?.parts.orEmpty(),
                        Modifier.height(76.dp).testTag("lens band"))
                }
            } else if (realPlayer) {
                Box(Modifier.height(playerHeight)) {
                    PlayerScreen("Station", screen, null, { closes++ }, {}, false,
                        source, duration, mediaId, { seeks.add(it) }, {}, {}, false, {},
                        singleAudioFile = true, moodbar = moodbar)
                }
            } else {
                Box(Modifier.padding(top = barPadding).width(300.dp).background(Color.White)) {
                    PlayerSeekRow(screen, source, duration, mediaId, { seeks.add(it) },
                        modifier = Modifier.testTag("seek slot"), look = look, moodParts = moodbar?.parts.orEmpty())
                }
            }
        }
    }

    @Test fun theBandShowsPlayedAndRestColorsAndKeepsGrayGapsInBothDirections() = withPlayer { activity ->
        update {
            activity.moodbar = MoodbarColors(activity.mediaId, listOf(
                solidPart(0, 100, 255, 0, 0), solidPart(400, 100, 255, 0, 0),
            ), plain = false)
        }
        val faded = Color.Red.copy(alpha = 0.42f).compositeOver(Color.White)
        val rest = activity.restGray.compositeOver(Color.White)
        fun check(rtl: Boolean) {
            val pixels = bar().captureToImage().toPixelMap()
            fun sample(x: Int) = pixels[if (rtl) pixels.width - 1 - x else x, pixels.height / 2]
            assertPixel(Color.Red, sample(25))
            assertPixel(activity.playedGray, sample(100))
            assertPixel(rest, sample(175))
            assertPixel(faded, sample(225))
        }
        check(rtl = false)
        update { activity.direction = LayoutDirection.Rtl }
        check(rtl = true)
    }

    @Test fun theLensShowsTheStepsOfItsWindow() = withPlayer { activity ->
        update {
            activity.lensSample = SeekGesture.State.Lens(position = 300.0, start = 300.0, duration = 600.0)
            activity.moodbar = MoodbarColors(activity.mediaId, listOf(
                solidPart(285, 10, 0, 255, 0), solidPart(305, 10, 0, 0, 255),
            ), plain = false)
        }
        val pixels = compose.onNodeWithTag("lens band").captureToImage().toPixelMap()
        val faded = Color.Blue.copy(alpha = 0.42f).compositeOver(activity.panel)
        val bandY = pixels.height / 2
        assertPixel(Color.Green, pixels[pixels.width / 5, bandY])
        assertPixel(faded, pixels[4 * pixels.width / 5, bandY])
    }

    @Test fun thePlayerShowsColorsOnlyForTheShownItemAndUsesThePlainLookOnRequest() =
        withPlayer(realPlayer = true) { activity ->
            fun played(): Color {
                val pixels = bar().captureToImage().toPixelMap()
                return pixels[pixels.width / 4, pixels.height / 2]
            }
            val parts = listOf(solidPart(0, 600, 255, 0, 0))
            assertPixel(activity.playedGray, played())
            update { activity.moodbar = MoodbarColors("queue:two", parts, plain = true) }
            assertPixel(activity.playedGray, played())
            update { activity.moodbar = MoodbarColors("queue:two", parts, plain = false) }
            assertPixel(activity.playedGray, played())
            update { activity.moodbar = MoodbarColors(activity.mediaId, parts, plain = false) }
            assertPixel(Color.Red, played())
            update {
                activity.moodbar = MoodbarColors(activity.mediaId,
                    listOf(solidPart(0, 600, 0, 0, 255)), plain = false)
            }
            assertPixel(Color.Blue, played())
            update { activity.moodbar = MoodbarColors(activity.mediaId, parts, plain = true) }
            assertPixel(activity.plainPlayed, played())
        }

    @Test fun holdOpensTheLensAndReleaseSeeksOnce() = withPlayer { activity ->
        pressAndHold()
        popup().assertExists()
        bar().performTouchInput { moveBy(Offset(10f, 0f)) }
        assertTrue(activity.seeks.isEmpty())
        bar().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(250)
        popup().assertDoesNotExist()
        assertEquals(listOf(SeekRequest("queue:one", 301.0)), activity.seeks)
    }

    @Test fun cancelClosesTheLensWithoutASeek() = withPlayer { activity ->
        pressAndHold()
        popup().assertExists()
        bar().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(250)
        popup().assertDoesNotExist()
        assertTrue(activity.seeks.isEmpty())
    }

    @Test fun aMoveThatOpensTheLensGivesOneHapticSignal() = withPlayer { activity ->
        bar().performTouchInput {
            down(center)
            moveBy(Offset(4f, 0f), delayMillis = 405)
        }
        compose.mainClock.advanceTimeBy(100)
        popup().assertExists()
        assertEquals(listOf(HapticFeedbackType.LongPress), activity.haptics)
        compose.mainClock.advanceTimeBy(450)
        assertEquals(listOf(HapticFeedbackType.LongPress), activity.haptics)
        bar().performTouchInput { up() }
        assertEquals(listOf(SeekRequest("queue:one", 300.4)), activity.seeks)
    }

    @Test fun aHeldArrowKeySeeksOnlyOnRelease() = withPlayer { activity ->
        bar().performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
        val start = SystemClock.uptimeMillis()
        for (repeat in 0..2) {
            compose.runOnIdle {
                activity.dispatchKeyEvent(KeyEvent(start, start + repeat * 100, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_DPAD_RIGHT, repeat))
            }
            compose.mainClock.advanceTimeBy(100)
            assertTrue(activity.seeks.isEmpty())
        }
        val position = bar().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        assertTrue(position > 306f)
        compose.runOnIdle {
            activity.dispatchKeyEvent(KeyEvent(start, start + 300, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT, 0))
        }
        assertEquals(listOf(SeekRequest("queue:one", position.toDouble())), activity.seeks)
    }

    @Test fun theSliderRangeFollowsTheDragAndLensUntilCancel() = withPlayer {
        fun checkPosition(position: Float) {
            bar().assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(position, 0f..600f, 0)))
        }
        bar().performTouchInput {
            down(center)
            moveBy(Offset(50f, 0f))
        }
        compose.mainClock.advanceTimeBy(100)
        checkPosition(400f)
        bar().performTouchInput { cancel() }
        pressAndHold()
        bar().performTouchInput { moveBy(Offset(10f, 0f)) }
        compose.mainClock.advanceTimeBy(100)
        checkPosition(301f)
        bar().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(100)
        checkPosition(300f)
    }

    @Test fun theThinSliderClearsItsDraftWhenTheRangeGoesAway() = withPlayer { activity ->
        update { activity.look = SeekLook.THIN }
        bar().performTouchInput {
            down(center)
            moveBy(Offset(20f, 0f))
            moveBy(Offset(50f, 0f))
        }
        compose.mainClock.advanceTimeBy(100)
        val draft = bar().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        assertTrue("Draft position: $draft", draft > 300f)
        update { activity.source = TransportSource.ICECAST_STATION }
        compose.onNodeWithTag("seek slot").performTouchInput { up() }
        update { activity.source = TransportSource.TRACK }
        bar().assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo(300f, 0f..600f, 0)))
        assertTrue(activity.seeks.isEmpty())
    }

    @Test fun thePopupFitsAboveABarNearTheTop() = withPlayer(barPadding = 35.dp) {
        pressAndHold()
        compose.mainClock.advanceTimeBy(200)
        fun screenTop(node: SemanticsNodeInteraction): Float {
            val semantics = node.fetchSemanticsNode()
            val origin = IntArray(2)
            (semantics.root as View).getLocationOnScreen(origin)
            return origin[1] + semantics.boundsInRoot.top
        }
        val popupHeight = (popup().fetchSemanticsNode().root as View).height.toFloat()
        val popupBottom = screenTop(popup()) + popupHeight
        assertTrue("Popup height: $popupHeight", popupHeight > 0f)
        assertTrue(popupBottom <= screenTop(bar()) + 10f)
        bar().performTouchInput { cancel() }
    }

    @Test fun tapAndDragSeekOnlyAtRelease() = withPlayer { activity ->
        bar().performTouchInput { click(center) }
        assertEquals(listOf(SeekRequest("queue:one", 300.0)), activity.seeks)
        bar().performTouchInput {
            down(center)
            moveBy(Offset(50f, 0f))
        }
        assertEquals(1, activity.seeks.size)
        bar().performTouchInput { up() }
        assertEquals(listOf(SeekRequest("queue:one", 300.0), SeekRequest("queue:one", 400.0)), activity.seeks)
    }

    @Test fun windowAndThinBarDoNotOpenTheLens() = withPlayer { activity ->
        update { activity.source = TransportSource.HLS_STATION }
        bar().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "5 minutes behind live"))
        pressAndHold()
        popup().assertDoesNotExist()
        bar().performTouchInput { up() }
        assertEquals(listOf(SeekRequest("queue:one", 300.0)), activity.seeks)
        update {
            activity.source = TransportSource.TRACK
            activity.look = SeekLook.THIN
        }
        pressAndHold()
        popup().assertDoesNotExist()
        bar().performTouchInput { up() }
    }

    @Test fun theTallBarKeepsTheSliderSemantics() = withPlayer { activity ->
        bar().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "5 minutes of 10 minutes"))
        bar().assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo(300f, 0f..600f, 0)))
        bar().performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(42f)) }
        assertEquals(listOf(SeekRequest("queue:one", 42.0)), activity.seeks)
    }

    @Test fun theSlotKeepsItsHeight() = withPlayer { activity ->
        fun height() = compose.onNodeWithTag("seek slot").getBoundsInRoot().let { it.bottom - it.top }
        val gray = height()
        update { activity.look = SeekLook.PLAIN }
        assertEquals(gray, height())
        update { activity.source = TransportSource.ICECAST_STATION }
        assertEquals(gray, height())
    }

    @Test fun verticalMotionInTheLensDoesNotCloseOrScrollThePlayer() = withPlayer(realPlayer = true) { activity ->
        val originalTop = bar().getBoundsInRoot().top
        pressAndHold()
        popup().assertExists()
        bar().performTouchInput { moveBy(Offset(0f, 100f)) }
        popup().assertExists()
        bar().performTouchInput { up() }
        assertEquals(0, activity.closes)
        assertEquals(originalTop, bar().getBoundsInRoot().top)
        assertEquals(1, activity.seeks.size)
    }

    @Test fun aScrolledPageStaysInPlaceDuringTheLensAndAfterRangeLoss() = withPlayer(realPlayer = true, playerHeight = 300.dp) { activity ->
        val scroller = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val axis = scroller.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        scroller.performSemanticsAction(SemanticsActions.ScrollBy) { assertTrue(it(0f, axis.maxValue() / 2)) }
        compose.mainClock.advanceTimeBy(500)
        val initial = axis.value()
        assertTrue("Scroll position: $initial of ${axis.maxValue()}", initial > 0f && initial < axis.maxValue())
        pressAndHold()
        popup().assertExists()
        bar().performTouchInput { moveBy(Offset(0f, -100f)) }
        assertEquals(initial, axis.value(), 0f)
        bar().performTouchInput { moveBy(Offset(0f, 100f)) }
        assertEquals(initial, axis.value(), 0f)
        bar().performTouchInput { up() }
        assertEquals(1, activity.seeks.size)
        pressAndHold()
        popup().assertExists()
        update { activity.source = TransportSource.ICECAST_STATION }
        compose.mainClock.advanceTimeBy(200)
        popup().assertDoesNotExist()
        scroller.performTouchInput {
            moveBy(Offset(0f, -100f))
            up()
        }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(initial, axis.value(), 0f)
        assertEquals(0, activity.closes)
        assertEquals(1, activity.seeks.size)
    }

    @Test fun verticalMotionBeforeTheHoldCanCloseThePlayer() = withPlayer(realPlayer = true) { activity ->
        bar().performTouchInput {
            down(center)
            moveBy(Offset(0f, 100f))
            up()
        }
        assertEquals(1, activity.closes)
        assertTrue(activity.seeks.isEmpty())
    }

    @Test fun lossOfTheRangeCancelsTheTouch() = withPlayer { activity ->
        pressAndHold()
        popup().assertExists()
        update { activity.source = TransportSource.ICECAST_STATION }
        compose.mainClock.advanceTimeBy(250)
        popup().assertDoesNotExist()
        compose.onNodeWithTag("seek slot").performTouchInput {
            moveBy(Offset(30f, 0f))
            up()
        }
        assertTrue(activity.seeks.isEmpty())
    }

    @Test fun itemChangeCancelsTheLensAndTheDrag() = withPlayer { activity ->
        pressAndHold()
        popup().assertExists()
        update {
            activity.mediaId = "queue:two"
            activity.duration = 10.0
        }
        compose.mainClock.advanceTimeBy(250)
        popup().assertDoesNotExist()
        bar().performTouchInput {
            moveBy(Offset(30f, 0f))
            up()
            down(center)
            moveBy(Offset(50f, 0f))
        }
        update {
            activity.mediaId = "queue:three"
            activity.duration = 5.0
        }
        compose.mainClock.advanceTimeBy(100)
        bar().performTouchInput {
            moveBy(Offset(30f, 0f))
            up()
        }
        assertTrue(activity.seeks.isEmpty())
    }

    @Test fun releaseWithAnOldMediaIdDoesNotSeekThePlayer() {
        val seeks = mutableListOf<Long>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> MediaItem.Builder().setMediaId("queue:two").build()
                "seekTo" -> seeks.add(args.single() as Long)
                else -> error(method.name)
            }
        } as Player
        player.seekForMediaItem("queue:one", 300_000)
        player.seekForMediaItem("queue:two", 2_000)
        assertEquals(listOf(2_000L), seeks)
    }

    private fun bar() = compose.onNodeWithContentDescription("Position")
    private fun popup() = compose.onNode(isPopup(), useUnmergedTree = true)

    private fun solidPart(start: Int, seconds: Int, red: Int, green: Int, blue: Int): MoodbarPart {
        val rate = moodbarStepsPerSecond()
        val rgb = byteArrayOf(red.toByte(), green.toByte(), blue.toByte())
        return MoodbarPart(start.toUInt() * rate, ByteArray(seconds * rate.toInt() * 3) { rgb[it % 3] })
    }

    private fun assertPixel(expected: Color, actual: Color) {
        val tolerance = 2f / 255
        assertEquals("Red channel", expected.red, actual.red, tolerance)
        assertEquals("Green channel", expected.green, actual.green, tolerance)
        assertEquals("Blue channel", expected.blue, actual.blue, tolerance)
        assertEquals("Alpha channel", expected.alpha, actual.alpha, tolerance)
    }

    private fun update(change: () -> Unit) {
        compose.runOnIdle {
            change()
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(100)
    }

    private fun pressAndHold() {
        bar().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(450)
    }

    private fun withPlayer(realPlayer: Boolean = false, barPadding: Dp = 240.dp, playerHeight: Dp = 350.dp,
        test: (SeekActivity) -> Unit) {
        compose.mainClock.autoAdvance = false
        val controller = Robolectric.buildActivity(SeekActivity::class.java)
        controller.get().realPlayer = realPlayer
        controller.get().barPadding = barPadding
        controller.get().playerHeight = playerHeight
        controller.setup()
        try {
            compose.mainClock.advanceTimeBy(100)
            test(controller.get())
        } finally {
            controller.closeComposeActivity()
        }
    }
}
