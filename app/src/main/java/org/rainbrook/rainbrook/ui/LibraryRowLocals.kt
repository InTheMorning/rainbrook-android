package org.rainbrook.rainbrook.ui

import androidx.compose.runtime.compositionLocalOf
import org.rainbrook.rainbrook.library.LibraryRowModel

val LocalLibraryRows = compositionLocalOf<LibraryRowModel?> { null }
val LocalDurationColumn = compositionLocalOf<String?> { null }

fun durationColumnText(seconds: Iterable<Long?>): String? {
    val longest = seconds.filterNotNull().maxOrNull() ?: return null
    return PlayTimeText.text(maxOf(600L, longest).toDouble()).map { if (it.isDigit()) '0' else it }.joinToString("")
}
