package org.rainbrook.rainbrook.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** musicindex ADR 0165 R-VIDEO-2 item 8. */
class FullScreenStateTest {
    private val portrait = FullScreenState().at(landscape = false, hasPictureTrack = true)

    @Test fun aTurnToLandscapeOpensAndATurnBackCloses() {
        val turned = portrait.at(true, true)
        assertTrue(turned.open)
        assertFalse(turned.at(false, true).open)
        assertFalse("A turn back also closes after a tap.", portrait.opened().at(false, true).at(true, true).at(false, true).open)
    }

    @Test fun aSourceWithNoPictureDoesNotOpenAndClosesFullScreen() {
        assertFalse(portrait.at(false, false).at(true, false).open)
        assertFalse(portrait.opened().at(false, false).open)
    }

    @Test fun closeInLandscapeStaysClosedUntilTheNextTurnToLandscape() {
        val closed = portrait.at(true, true).closed()
        assertFalse(closed.at(true, true).open)
        assertFalse(closed.at(false, true).open)
        assertTrue(closed.at(false, true).at(true, true).open)
    }

    @Test fun aPlayerThatOpensInLandscapeIsNotATurn() {
        assertFalse(FullScreenState().at(true, true).open)
    }

    @Test fun theNewActivityOfATurnKeepsThePictureWhileItWaitsForTheController() {
        val restored = FullScreenState.restored(portrait.saved())
        assertEquals(portrait, restored)
        assertTrue(restored.at(true, null).open)
        assertTrue(restored.at(true, null).at(true, true).open)
        assertFalse(FullScreenState().at(false, false).at(true, null).open)
    }
}
