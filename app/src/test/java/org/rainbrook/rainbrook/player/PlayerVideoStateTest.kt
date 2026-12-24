package org.rainbrook.rainbrook.player

import androidx.media3.common.VideoSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerVideoStateTest {
    private val size = VideoSize(1280, 720)
    private val picture = PlayerVideoState().source(true, size, true)

    @Test fun firstFrameNeedsAPictureTrack() {
        assertFalse(picture.showsVideo)
        assertTrue(picture.firstFrame().showsVideo)
        assertFalse(PlayerVideoState().firstFrame().showsVideo)
    }

    @Test fun newItemWaitsForItsFirstFrame() {
        val next = picture.firstFrame().clearFirstFrame().source(true, size, true)
        assertFalse(next.showsVideo)
        assertTrue(next.firstFrame().showsVideo)
    }

    @Test fun errorClearsTheFirstFrame() {
        val failed = picture.firstFrame().clearFirstFrame().source(false, size, false)
        assertFalse(failed.showsVideo)
        assertFalse(failed.source(true, size, true).showsVideo)
    }

    @Test fun audioSourceClearsTheFirstFrame() {
        val audio = picture.firstFrame().source(false, VideoSize.UNKNOWN, true)
        assertFalse(audio.showsVideo)
        assertFalse(audio.source(true, size, true).showsVideo)
    }

    @Test fun fitKeepsThePictureProportions() {
        assertEquals(240 to 135, size.fit(240, 240))
        assertEquals(135 to 240, VideoSize(720, 1280).fit(240, 240))
        assertEquals(240 to 180, VideoSize(720, 576, 16f / 15f).fit(240, 240))
    }
}
