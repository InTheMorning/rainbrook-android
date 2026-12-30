package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import uniffi.musicindex_ffi.ReleaseSection
import uniffi.musicindex_ffi.ReleaseSectionKind

/** The rows of the sections in the shown sequence. */
internal fun <T> List<ReleaseSection>.shownRows(rows: List<T>): List<T> =
    flatMap { section -> section.rows.map { rows[it.toInt()] } }

/**
 * The sections of an artist page: "Albums and EPs", then "Singles" (musicindex ADR 0169 R-SINGLES-5). The crate gives
 * the sections, their titles and their counts.
 */
internal fun <T> LazyListScope.releaseSections(sections: List<ReleaseSection>, rows: List<T>, key: (T) -> Any,
    row: @Composable (T) -> Unit) {
    sections.forEach { section ->
        item(key = "section:${section.kind}") { ReleaseSectionHeading(section.title, section.count) }
        items(section.rows.map { rows[it.toInt()] }, key = key) { row(it) }
    }
}

@Composable
internal fun ReleaseSectionHeading(title: String, count: UInt? = null) {
    val locale = labelLocale()
    Row(Modifier.fillMaxWidth().padding(16.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium)
        count?.let {
            Text(NumberFormat.getIntegerInstance(locale).format(it.toLong()), Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Scrolls one time to the section of singles of a page that opens there (musicindex ADR 0169 R-SINGLES-6 item 4).
 * [before] is the number of list items above the first section. [loading] tells that more rows can come. A scroll of
 * the person ends the wait. The result tells that the page still waits for the section.
 */
@Composable
internal fun rememberSinglesScroll(wanted: Boolean, list: LazyListState, sections: List<ReleaseSection>, before: Int,
    loading: Boolean): Boolean {
    var waiting by rememberSaveable { mutableStateOf(wanted) }
    if (!waiting) return false
    val index = sections.indexOfFirst { it.kind == ReleaseSectionKind.SINGLES }
    val bar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this) + PAGE_BAR_HEIGHT.roundToPx() }
    val target = if (index < 0) null else before + sections.take(index).sumOf { it.rows.size + 1 }
    val moved by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    LaunchedEffect(target, moved, loading) {
        if (moved || (target == null && !loading)) waiting = false
        else if (target != null) {
            list.scrollToItem(target, -bar)
            waiting = false
        }
    }
    return true
}
