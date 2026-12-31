package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.library.LibraryLayout
import uniffi.musicindex_ffi.ListLayout
import uniffi.musicindex_ffi.PhoneList
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import uniffi.musicindex_ffi.ReleaseSection
import uniffi.musicindex_ffi.ReleaseSectionKind

internal val ListLayout.libraryLayout get() = if (this == ListLayout.TILES) LibraryLayout.Tiles else LibraryLayout.Rows

internal fun <T> ReleaseSection.lines(rows: List<T>, key: (T) -> String): List<LibraryLine<T>> =
    libraryLines(this.rows.map { rows[it.toInt()] }, key, emptyList(), layout.libraryLayout)

internal fun <T> List<ReleaseSection>.sectionEarlyRows(rows: List<T>, key: (T) -> String, tileSizes: List<Dp>,
    cover: (T) -> Cover?): List<EarlyRow> = flatMap { section ->
    section.lines(rows, key).earlyRows(if (section.layout == ListLayout.TILES) tileSizes else listOf(48.dp)) {
        cover(it)?.let { image -> EntityCoverArt.Image(image) } ?: EntityCoverArt.Placeholder
    }
}

internal fun <T> LazyListScope.releaseSections(sections: List<ReleaseSection>, rows: List<T>, key: (T) -> String,
    onChange: (ReleaseSectionKind) -> Unit = {}, tile: @Composable (T) -> Unit = {},
    row: @Composable (T) -> Unit) {
    sections.forEach { section ->
        val list = when (section.kind) {
            ReleaseSectionKind.ALBUMS_AND_EPS -> PhoneList.ALBUMS_AND_EPS
            ReleaseSectionKind.SINGLES -> PhoneList.SINGLES
        }
        item(key = "section:${section.kind}") {
            ReleaseSectionHeading(section.title, section.count) {
                PhoneListMenu(list, section.menu) { onChange(section.kind) }
            }
        }
        items(section.lines(rows, key), key = { it.key }) { line ->
            if (section.layout == ListLayout.ROWS) row(line.entries.single())
            else LibraryTileRow(line.entries.map { value -> { tile(value) } })
        }
    }
}

internal fun sectionHeadingIndex(sections: List<ReleaseSection>, kind: ReleaseSectionKind, before: Int): Int? {
    val index = sections.indexOfFirst { it.kind == kind }
    if (index < 0) return null
    return before + sections.take(index).sumOf { section ->
        1 + if (section.layout == ListLayout.TILES) (section.rows.size + 1) / 2 else section.rows.size
    }
}

@Composable
internal fun sectionScroll(list: LazyListState, sections: List<ReleaseSection>, before: Int): (ReleaseSectionKind) -> Unit {
    val bar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this) + PAGE_BAR_HEIGHT.roundToPx() }
    return { kind -> sectionHeadingIndex(sections, kind, before)?.let { list.requestScrollToItem(it, -bar) } }
}

@Composable
internal fun ReleaseSectionHeading(title: String, count: UInt? = null, menu: @Composable () -> Unit = {}) {
    val locale = labelLocale()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.weight(1f, fill = false).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            count?.let {
                Text(NumberFormat.getIntegerInstance(locale).format(it.toLong()), Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        menu()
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
    val bar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this) + PAGE_BAR_HEIGHT.roundToPx() }
    val target = sectionHeadingIndex(sections, ReleaseSectionKind.SINGLES, before)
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
