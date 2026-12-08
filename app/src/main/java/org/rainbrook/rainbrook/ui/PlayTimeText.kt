package org.rainbrook.rainbrook.ui

import android.content.res.Resources
import java.util.Locale
import kotlin.math.floor
import org.rainbrook.rainbrook.R

object PlayTimeText {
    private fun total(seconds: Double): Long =
        if (!seconds.isFinite() || seconds < 0) 0 else floor(seconds.coerceAtMost(9_000_000_000_000_000_000.0)).toLong()

    fun text(seconds: Double): String {
        val total = total(seconds)
        return if (total >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", total / 3600, total % 3600 / 60, total % 60)
        else String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
    }

    fun spoken(seconds: Double, resources: Resources): String = spoken(seconds) { id, count ->
        resources.getQuantityString(id, if (count == 1L) 1 else 2, count)
    }

    internal fun spoken(seconds: Double, plural: (Int, Long) -> String): String {
        val total = total(seconds)
        return buildList {
            val hours = total / 3600
            val minutes = total % 3600 / 60
            val remainder = total % 60
            if (hours > 0) add(plural(R.plurals.play_time_hours, hours))
            if (minutes > 0) add(plural(R.plurals.play_time_minutes, minutes))
            if (remainder > 0 || isEmpty()) add(plural(R.plurals.play_time_seconds, remainder))
        }.joinToString(" ")
    }
}
