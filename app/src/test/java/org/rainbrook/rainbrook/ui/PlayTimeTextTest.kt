package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.rainbrook.rainbrook.R

class PlayTimeTextTest {
    @Test fun durationExamples() {
        mapOf(0.0 to "0:00", 65.0 to "1:05", 600.0 to "10:00", 3600.0 to "1:00:00",
            3725.9 to "1:02:05", Double.NEGATIVE_INFINITY to "0:00", Double.NaN to "0:00", -1.0 to "0:00").forEach { (seconds, expected) ->
            assertEquals(expected, PlayTimeText.text(seconds))
        }
    }

    @Test fun spokenExamples() {
        mapOf(65.0 to "1 minute 5 seconds", 1.0 to "1 second", 0.0 to "0 seconds",
            3725.0 to "1 hour 2 minutes 5 seconds", 120.0 to "2 minutes", Double.NaN to "0 seconds").forEach { (seconds, expected) ->
            assertEquals(expected, PlayTimeText.spoken(seconds) { id, count ->
                val word = when (id) {
                    R.plurals.play_time_hours -> "hour"
                    R.plurals.play_time_minutes -> "minute"
                    else -> "second"
                }
                "$count $word${if (count == 1L) "" else "s"}"
            })
        }
    }
}
