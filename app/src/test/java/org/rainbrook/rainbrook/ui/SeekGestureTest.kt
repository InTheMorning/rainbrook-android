package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekGestureTest {
    private fun press(x: Double = 150.0) = SeekGesture().apply {
        down("queue:one", x, 20.0, 100, 300.0, 0.0..600.0, true)
    }

    private fun SeekGesture.move(x: Double, y: Double = 20.0) = move(x, y, 200, 8.0)

    @Test fun tapAndDragUseTheFullTrack() {
        assertEquals(SeekRequest("queue:one", 300.0), press().release())
        val drag = press()
        drag.move(200.0)
        assertEquals(SeekGesture.State.Drag(400.0), drag.state)
        drag.move(900.0)
        assertEquals(SeekGesture.State.Drag(600.0), drag.state)
        drag.move(-5.0)
        assertEquals(SeekRequest("queue:one", 0.0), drag.release())
    }

    @Test fun eightDpOpensTheLensAfter400Ms() {
        val touch = press()
        touch.move(158.0)
        touch.hold(499)
        assertEquals(316.0, (touch.state as SeekGesture.State.Drag).position, 0.000_1)
        touch.hold(500)
        assertEquals(316.0, (touch.state as SeekGesture.State.Lens).position, 0.000_1)
        touch.move(168.0)
        touch.hold(600)
        val lens = touch.state as SeekGesture.State.Lens
        assertEquals(317.0, lens.position, 0.000_1)
        assertEquals(316.0, lens.start, 0.000_1)
    }

    @Test fun excessMovementPreventsTheLensEvenAfterAReturn() {
        for (x in listOf(158.5, 159.0)) {
            val touch = press()
            touch.move(x)
            touch.move(150.0)
            touch.hold(500)
            assertEquals(SeekGesture.State.Drag(300.0), touch.state)
        }
        val vertical = press()
        vertical.move(150.0, 29.0, 200, 16.0)
        vertical.hold(500)
        assertEquals(SeekGesture.State.Drag(300.0), vertical.state)
        val scroll = press()
        scroll.move(150.0, 29.0)
        assertNull(scroll.release())
    }

    @Test fun lensUsesThirtySecondsAcrossTheBar() {
        val touch = press()
        touch.hold(500)
        touch.move(160.0, 60.0)
        assertEquals(SeekGesture.State.Lens(301.0, 300.0, 600.0), touch.state)
        touch.move(0.0)
        assertEquals(SeekRequest("queue:one", 285.0), touch.release())
    }

    @Test fun aMoveAfterTheHoldTimeOpensTheLensBeforeItMoves() {
        val touch = press()
        touch.move(160.0, 20.0, 505, 8.0)
        assertEquals(SeekGesture.State.Lens(301.0, 300.0, 600.0), touch.state)
    }

    @Test fun aDiagonalMoveUsesTheLargerComponentToChooseTheDrag() {
        val horizontal = press()
        horizontal.move(157.0, 25.0)
        assertTrue(horizontal.holdsParent)
        horizontal.hold(500)
        assertEquals(SeekRequest("queue:one", 314.0), horizontal.release())

        val vertical = press()
        vertical.move(155.0, 27.0)
        assertFalse(vertical.holdsParent)
        assertNull(vertical.release())
    }

    @Test fun lensPositionStaysInTheTrack() {
        val first = press(2.0)
        first.hold(500)
        first.move(-200.0)
        assertEquals(SeekRequest("queue:one", 0.0), first.release())
        val last = press(299.0)
        last.hold(500)
        last.move(400.0)
        assertEquals(SeekRequest("queue:one", 600.0), last.release())
    }

    @Test fun invalidRangeOrWidthTakesNoPress() {
        val touch = SeekGesture()
        for ((width, end) in listOf(300.0 to 0.0, 300.0 to Double.POSITIVE_INFINITY, 0.0 to 60.0)) {
            touch.down("queue:one", 10.0, 0.0, 100, width, 0.0..end, true)
            assertNull(touch.release())
        }
    }

    @Test fun aSecondPressDoesNotChangeTheTouchedItemOrDuration() {
        val touch = press(270.0)
        assertFalse(touch.state is SeekGesture.State.Lens)
        touch.down("queue:two", 20.0, 20.0, 300, 300.0, 0.0..12.0, true)
        touch.hold(500)
        val lens = touch.state as SeekGesture.State.Lens
        assertEquals(SeekGesture.State.Lens(540.0, 540.0, 600.0), lens)
        assertEquals(0.875, lens.frameStart, 0.000_1)
        assertEquals(0.925, lens.frameEnd, 0.000_1)
        assertEquals(SeekRequest("queue:one", 540.0), touch.release())
    }

    @Test fun textsUseTenthsAndTheDecimalSign() {
        val later = SeekGesture.State.Lens(83.46, 83.02, 222.0)
        assertEquals("1:23.4", later.timeText('.'))
        assertEquals("+0.4 s", "${later.changeValue('.')} s")
        val earlier = SeekGesture.State.Lens(59.9, 72.0, 222.0)
        assertEquals("0:59,9", earlier.timeText(','))
        assertEquals("−12,1 s", "${earlier.changeValue(',')} s")
    }

    @Test fun marksAndFrameStayInTheTrack() {
        val start = SeekGesture.State.Lens(5.0, 5.0, 60.0)
        assertEquals(-10.0, start.windowStart, 0.0)
        assertEquals(listOf("0:00", "0:05", "0:10", "0:15", "0:20"), start.marks.map { it.text })
        assertEquals(0.5, start.marks[1].fraction, 0.000_1)
        assertEquals(0.0, start.frameStart, 0.0)
        assertEquals(1.0 / 3, start.frameEnd, 0.000_1)
        val short = SeekGesture.State.Lens(4.0, 4.0, 8.0)
        assertEquals(listOf("0:00", "0:05"), short.marks.map { it.text })
        assertEquals(0.0, short.frameStart, 0.0)
        assertEquals(1.0, short.frameEnd, 0.0)
    }

    @Test fun shownMarksUseTheSmallestStepThatFitsTheLabels() {
        val lens = SeekGesture.State.Lens(27.5, 27.5, 60.0)
        assertEquals(listOf("0:15", "0:20", "0:25", "0:30", "0:35", "0:40"),
            lens.shownMarks(0.095, 0.015).map { it.text })
        assertEquals(listOf(20L, 30L), lens.shownMarks(0.17, 0.015).map { it.seconds })
        val edge = lens.copy(position = 25.0)
        assertEquals(listOf(15L, 20L, 25L, 30L, 35L), edge.shownMarks(0.095, 0.015).map { it.seconds })
    }

    @Test fun cancelClearsEachStateWithoutASeek() {
        val idle = SeekGesture()
        val drag = press().apply { move(200.0) }
        val lens = press().apply { hold(500) }
        for (touch in listOf(idle, drag, lens)) {
            touch.cancel()
            touch.move(200.0)
            assertEquals(SeekGesture.State.Idle, touch.state)
            assertNull(touch.release())
        }
    }

    @Test fun aWindowKeepsTheFullScaleAfterAHold() {
        val touch = SeekGesture()
        touch.down("station", 150.0, 20.0, 100, 300.0, 60.0..360.0, false)
        touch.hold(500)
        assertEquals(SeekGesture.State.Drag(210.0), touch.state)
        touch.move(180.0)
        assertEquals(SeekRequest("station", 240.0), touch.release())
    }
}
