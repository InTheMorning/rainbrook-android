package org.rainbrook.rainbrook.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoControlsTest {
    private val playing = VideoControls().withPlayback(playing = true, touchExploration = false)

    @Test fun controlsShowOnOpenAndToggleOnPictureTaps() {
        assertTrue(VideoControls().visible)
        assertTrue(playing.shouldTimeOut)
        val hidden = playing.pictureTapped()
        assertFalse(hidden.visible)
        assertFalse(hidden.shouldTimeOut)
        assertTrue(hidden.pictureTapped().shouldTimeOut)
    }

    @Test fun controlsHideAtTimeoutDuringPlayback() {
        assertFalse(playing.timedOut().visible)
    }

    @Test fun pauseShowsControlsAndResumeStartsTheTimeout() {
        val paused = playing.timedOut().withPlayback(playing = false, touchExploration = false)
        assertControlsStayVisible(paused)
        assertTrue(paused.withPlayback(playing = true, touchExploration = false).shouldTimeOut)
    }

    @Test fun dragKeepsControlsVisibleUntilRelease() {
        val dragging = playing.withDrag(true)
        assertControlsStayVisible(dragging)
        assertTrue(dragging.withDrag(false).shouldTimeOut)
    }

    @Test fun usingAControlRestartsTheTimeout() {
        val used = playing.controlUsed()
        assertNotEquals(playing, used)
        assertTrue(used.shouldTimeOut)
        assertNotEquals(used, used.controlUsed())
    }

    @Test fun touchExplorationShowsControlsAndStopsTheTimeout() {
        val exploring = playing.timedOut().withPlayback(playing = true, touchExploration = true)
        assertControlsStayVisible(exploring)
        assertTrue(exploring.withPlayback(playing = true, touchExploration = false).shouldTimeOut)
    }

    private fun assertControlsStayVisible(state: VideoControls) {
        assertTrue(state.visible)
        assertFalse(state.shouldTimeOut)
        assertTrue(state.pictureTapped().visible)
        assertTrue(state.timedOut().visible)
    }
}
