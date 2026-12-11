package org.rainbrook.rainbrook.search

import kotlin.math.floor
import kotlin.math.roundToInt

object RailLetters {
    val all: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }
    fun letterFor(progress: Float): String = all[progress.roundToInt().coerceIn(0, all.lastIndex)]
    fun letterAt(y: Float, height: Float): String =
        all[if (height <= 0f) 0 else floor(y / height * all.size).toInt().coerceIn(0, all.lastIndex)]
    fun shownLetters(height: Float, letterHeight: Float): List<String> {
        val count = if (letterHeight <= 0f) all.size else floor(height / letterHeight).toInt().coerceIn(2, all.size)
        return (0 until count).map { all[(it.toFloat() * all.lastIndex / (count - 1)).roundToInt()] }
    }
}

fun railLetter(selected: String?, settledKey: Any?, firstKey: Any?, firstLetter: String?): String =
    if (selected != null && settledKey != null && settledKey == firstKey) selected else firstLetter ?: "#"

internal fun showLetterRail(sort: uniffi.musicindex_ffi.ArtistBrowseSort, hasRows: Boolean, jumping: Boolean): Boolean =
    sort == uniffi.musicindex_ffi.ArtistBrowseSort.A_TO_Z && (hasRows || jumping)
