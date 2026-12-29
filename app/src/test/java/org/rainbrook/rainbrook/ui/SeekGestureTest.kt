package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekGestureTest {
    private fun press(x: Double = 150.0) = SeekGesture().apply {
        down("queue:one", x, 20.0, 300.0, 48.0, 0.0..600.0, true)
    }

    private fun SeekGesture.move(x: Double, y: Double = 20.0) = move(x, y, touchSlop = 8.0, playbackPosition = 300.0)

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

    @Test fun aPressStartsTheDragAndTimeAloneDoesNotChangeIt() {
        val touch = press()
        assertEquals(SeekGesture.State.Drag(300.0), touch.state)
        assertFalse(touch.holdsParent)
        assertEquals(SeekRequest("queue:one", 300.0), touch.release())
    }

    @Test fun theLensOpensAbove28AndClosesInside6() {
        val touch = press()
        touch.move(170.0, -27.9)
        assertEquals(SeekGesture.State.Drag(340.0), touch.state)
        assertTrue(touch.holdsParent)
        touch.move(170.0, -28.0)
        assertEquals(SeekGesture.State.Drag(340.0), touch.state)
        touch.move(180.0, -28.1, touchSlop = 8.0, playbackPosition = 305.0)
        assertEquals(SeekGesture.State.Lens(360.0, 360.0, 305.0, 600.0), touch.state)
        touch.move(190.0, -6.1)
        assertEquals(SeekGesture.State.Lens(361.0, 360.0, 305.0, 600.0), touch.state)
        touch.move(190.0, -6.0)
        assertEquals("+56.0", (touch.state as SeekGesture.State.Lens).changeValue('.'))
        touch.move(195.0, -5.9)
        assertEquals(SeekGesture.State.Drag(390.0), touch.state)
        assertTrue(touch.holdsParent)
        touch.move(210.0, -30.0)
        assertEquals(SeekGesture.State.Lens(420.0, 420.0, 300.0, 600.0), touch.state)
        assertEquals(SeekRequest("queue:one", 420.0), touch.release())
    }

    @Test fun theLensUsesThirtySecondsAcrossTheBar() {
        val touch = press()
        touch.move(150.0, -30.0)
        touch.move(160.0, -30.0)
        assertEquals(SeekGesture.State.Lens(301.0, 300.0, 300.0, 600.0), touch.state)
        touch.move(0.0, -30.0)
        assertEquals(SeekRequest("queue:one", 285.0), touch.release())
    }

    @Test fun movingMoreThan60BelowTheTouchAreaCancelsTheSeek() {
        val touch = press()
        touch.move(200.0)
        touch.move(210.0, 107.9)
        assertEquals(SeekGesture.State.Drag(420.0), touch.state)
        touch.move(210.0, 108.1)
        assertEquals(SeekGesture.State.NoSeek, touch.state)
        assertTrue(touch.holdsParent)
        touch.move(225.0, 108.0)
        assertEquals(SeekGesture.State.Drag(450.0), touch.state)
        touch.move(225.0, -30.0)
        assertTrue(touch.state is SeekGesture.State.Lens)
        touch.move(225.0, 108.1)
        assertEquals(SeekGesture.State.NoSeek, touch.state)
        assertNull(touch.release())
        assertEquals(SeekGesture.State.Idle, touch.state)
    }

    @Test fun directionChoosesTheOwnerAfterTouchSlop() {
        val horizontal = press()
        horizontal.move(157.0, 23.0)
        assertFalse(horizontal.holdsParent)
        horizontal.move(157.0, 25.0)
        assertTrue(horizontal.holdsParent)
        horizontal.move(157.0, 80.0)
        assertEquals(SeekRequest("queue:one", 314.0), horizontal.release())

        val upward = press()
        upward.move(155.0, 13.0)
        assertTrue(upward.holdsParent)
        assertEquals(310.0, (upward.state as SeekGesture.State.Drag).position, 0.000_1)

        val downward = press()
        downward.move(155.0, 27.0)
        assertFalse(downward.holdsParent)
        assertNull(downward.release())
    }

    @Test fun lensPositionStaysInTheTrack() {
        val first = press(2.0)
        first.move(2.0, -30.0)
        first.move(-200.0, -30.0)
        assertEquals(SeekRequest("queue:one", 0.0), first.release())
        val last = press(299.0)
        last.move(299.0, -30.0)
        last.move(400.0, -30.0)
        assertEquals(SeekRequest("queue:one", 600.0), last.release())
    }

    @Test fun invalidRangeOrWidthTakesNoPress() {
        val touch = SeekGesture()
        for ((width, end) in listOf(300.0 to 0.0, 300.0 to Double.POSITIVE_INFINITY, 0.0 to 60.0)) {
            touch.down("queue:one", 10.0, 0.0, width, 48.0, 0.0..end, true)
            assertNull(touch.release())
        }
    }

    @Test fun aSecondPressDoesNotChangeTheTouchedItemOrDuration() {
        val touch = press(270.0)
        assertFalse(touch.state is SeekGesture.State.Lens)
        touch.down("queue:two", 20.0, 20.0, 300.0, 48.0, 0.0..12.0, true)
        touch.move(270.0, -30.0)
        val lens = touch.state as SeekGesture.State.Lens
        assertEquals(SeekGesture.State.Lens(540.0, 540.0, 300.0, 600.0), lens)
        assertEquals(0.875, lens.frameStart, 0.000_1)
        assertEquals(0.925, lens.frameEnd, 0.000_1)
        assertEquals(SeekRequest("queue:one", 540.0), touch.release())
    }

    @Test fun textsUseTenthsAndTheDecimalSign() {
        val later = SeekGesture.State.Lens(83.46, 83.02, 83.02, 222.0)
        assertEquals("1:23.4", later.timeText('.'))
        assertEquals("+0.4 s", "${later.changeValue('.')} s")
        val earlier = SeekGesture.State.Lens(59.9, 72.0, 72.0, 222.0)
        assertEquals("0:59,9", earlier.timeText(','))
        assertEquals("−12,1 s", "${earlier.changeValue(',')} s")
    }

    @Test fun marksAndFrameStayInTheTrack() {
        val start = SeekGesture.State.Lens(5.0, 5.0, 5.0, 60.0)
        assertEquals(-10.0, start.windowStart, 0.0)
        assertEquals(listOf("0:00", "0:05", "0:10", "0:15", "0:20"), start.marks.map { it.text })
        assertEquals(0.5, start.marks[1].fraction, 0.000_1)
        assertEquals(0.0, start.frameStart, 0.0)
        assertEquals(1.0 / 3, start.frameEnd, 0.000_1)
        val short = SeekGesture.State.Lens(4.0, 4.0, 4.0, 8.0)
        assertEquals(listOf("0:00", "0:05"), short.marks.map { it.text })
        assertEquals(0.0, short.frameStart, 0.0)
        assertEquals(1.0, short.frameEnd, 0.0)
    }

    @Test fun shownMarksUseTheSmallestStepThatFitsTheLabels() {
        val lens = SeekGesture.State.Lens(27.5, 27.5, 27.5, 60.0)
        assertEquals(listOf("0:15", "0:20", "0:25", "0:30", "0:35", "0:40"),
            lens.shownMarks(0.095, 0.015).map { it.text })
        assertEquals(listOf(20L, 30L), lens.shownMarks(0.17, 0.015).map { it.seconds })
        val edge = lens.copy(position = 25.0)
        assertEquals(listOf(15L, 20L, 25L, 30L, 35L), edge.shownMarks(0.095, 0.015).map { it.seconds })
    }

    @Test fun cancelClearsEachStateWithoutASeek() {
        val idle = SeekGesture()
        val drag = press().apply { move(200.0) }
        val lens = press().apply { move(150.0, -30.0) }
        val noSeek = press().apply {
            move(200.0)
            move(200.0, 109.0)
        }
        for (touch in listOf(idle, drag, lens, noSeek)) {
            touch.cancel()
            touch.move(200.0)
            assertEquals(SeekGesture.State.Idle, touch.state)
            assertNull(touch.release())
        }
    }

    @Test fun aStationWindowKeepsTheFullScaleAndCanCancel() {
        fun window() = SeekGesture().apply {
            down("station", 150.0, 20.0, 300.0, 48.0, 60.0..360.0, false)
        }
        val upward = window()
        upward.move(150.0, -30.0)
        assertFalse(upward.holdsParent)
        assertNull(upward.release())

        val drag = window()
        drag.move(180.0)
        drag.move(180.0, -30.0)
        assertEquals(SeekGesture.State.Drag(240.0), drag.state)
        drag.move(180.0, 109.0)
        assertEquals(SeekGesture.State.NoSeek, drag.state)
        assertNull(drag.release())
    }
}
