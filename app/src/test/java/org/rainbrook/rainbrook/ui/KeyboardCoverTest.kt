package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardCoverTest {
    // The values of the landscape check of 2026-12-15: the window is 1080 px high, the keyboard is 565 px high.
    @Test fun pageAboveTheKeyboardGetsNoPadding() = assertEquals(0, keyboardCover(565, 1080, 504))

    @Test fun pageBehindTheKeyboardGetsTheCoveredPart() = assertEquals(359, keyboardCover(565, 1080, 874))

    @Test fun fullHeightPageGetsTheFullKeyboard() = assertEquals(565, keyboardCover(565, 1080, 1080))

    @Test fun noKeyboardGivesNoPadding() = assertEquals(0, keyboardCover(0, 1080, 1080))
}
