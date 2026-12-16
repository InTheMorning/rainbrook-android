package org.rainbrook.rainbrook.player

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.LimitsAction
import uniffi.musicindex_ffi.LimitsEvent
import uniffi.musicindex_ffi.PlaybackLimits

class LimitsDriverTest {
    private class Clock {
        var now = 0.0
        val tasks = mutableMapOf<Runnable, Double>()
        val calls = mutableListOf<String>()
        val chimeCalls = mutableListOf<Pair<Double, Boolean>>()
        var path = false
        val driver = LimitsDriver(
            now = { now },
            post = { task, delay -> tasks[task] = now + delay / 1000.0 },
            remove = { tasks.remove(it) },
            release = { calls.add("release") },
            fail = { calls.add(it) },
            pathSatisfied = { path },
            onChimeAllowed = { chimeCalls.add(now to it) },
        )
        fun advance(to: Double) {
            while (true) {
                val next = tasks.minByOrNull { it.value } ?: break
                if (next.value > to) break
                now = next.value
                tasks.remove(next.key)
                next.key.run()
            }
            now = to
        }
    }

    @Test fun aShortDropLeavesNoChime() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.dropStart()
            clock.advance(10.0)
            driver.dropEnd()
            clock.advance(60.0)
            assertEquals(false, clock.chimeCalls.lastOrNull()?.second ?: false)
        }
    }

    @Test fun aLateDropEndDoesNotStartTheChimeFromAnAction() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.dropStart()
            clock.now = 10.0
            driver.dropEnd()
            assertTrue(clock.chimeCalls.isEmpty())
            assertTrue(clock.tasks.isEmpty())
        }
    }

    @Test fun aLongDropStopsTheChimeThirtySecondsAfterItStarts() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.dropStart()
            clock.advance(60.0)
            assertEquals(listOf(3.0 to true, 33.0 to false), clock.chimeCalls)
        }
    }

    @Test fun pauseReleasesOnceAtTheBindingDeadline() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.pause()
            clock.advance(299.0)
            assertTrue(clock.calls.isEmpty())
            clock.advance(300.0)
            assertEquals(listOf("release"), clock.calls)
            driver.time()
            clock.advance(600.0)
            assertEquals(listOf("release"), clock.calls)
            assertTrue(clock.tasks.isEmpty())
        }
    }

    @Test fun aLateTimeReleasesBeforePlay() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.pause()
            clock.now = 400.0
            driver.time()
            clock.calls.add("play")
            driver.play()
            assertEquals(listOf("release", "play"), clock.calls)
            assertTrue(clock.tasks.isEmpty())
        }
    }

    @Test fun anOfflineDropUsesTheBindingMessageAndStopsBothTimers() {
        val clock = Clock()
        val expected = PlaybackLimits().use { model ->
            model.update(LimitsEvent.DropStart(0.0))
            model.update(LimitsEvent.Time(300.0)).filterIsInstance<LimitsAction.StopAtDropLimit>().single().message
        }
        clock.driver.use { driver ->
            driver.dropStart()
            clock.advance(299.0)
            assertTrue(clock.calls.isEmpty())
            clock.advance(300.0)
            assertEquals(listOf(expected), clock.calls)
            assertTrue(clock.tasks.isEmpty())
        }
    }

    @Test fun aRecoveredDropStopsTheSecondTimer() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.dropStart()
            clock.advance(10.0)
            driver.dropEnd()
            assertTrue(clock.tasks.isEmpty())
            clock.advance(400.0)
            assertTrue(clock.calls.isEmpty())
        }
    }

    @Test fun aSatisfiedPathUsesTheBindingStallBudget() {
        val clock = Clock()
        clock.path = true
        val expected = PlaybackLimits().use { model ->
            model.update(LimitsEvent.DropStart(0.0))
            (1..60).flatMap { model.update(LimitsEvent.Second(it.toDouble(), true)) }
                .filterIsInstance<LimitsAction.FailAtStallBudget>().single().message
        }
        clock.driver.use { driver ->
            driver.dropStart()
            clock.advance(60.0)
            assertEquals(listOf(expected), clock.calls)
            assertTrue(clock.tasks.isEmpty())
        }
    }

    @Test fun seekRestartsThePauseAndPlayCancelsIt() {
        val clock = Clock()
        clock.driver.use { driver ->
            driver.pause()
            clock.advance(299.0)
            driver.seek()
            clock.advance(300.0)
            assertTrue(clock.calls.isEmpty())
            driver.play()
            assertTrue(clock.tasks.isEmpty())
        }
        assertTrue(clock.tasks.isEmpty())
    }
}
