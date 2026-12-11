package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.ArtistBrowseRow

sealed interface BrowseItem {
    val key: String
    data class Heading(val letter: String, val rowId: String) : BrowseItem {
        override val key get() = "heading:$rowId"
    }
    data class Row(val row: ArtistBrowseRow) : BrowseItem {
        override val key get() = row.id
    }
}

fun browseItems(rows: List<ArtistBrowseRow>): List<BrowseItem> = buildList {
    var previous: String? = null
    rows.forEach { row ->
        val letter = row.heading
        if (letter != null && letter != previous) add(BrowseItem.Heading(letter, row.id))
        add(BrowseItem.Row(row))
        previous = letter
    }
}

fun jumpIndex(items: List<BrowseItem>, rowId: String): Int? {
    val index = items.indexOfFirst { it is BrowseItem.Row && it.row.id == rowId }
    if (index < 0) return null
    return if (items.getOrNull(index - 1) is BrowseItem.Heading) index - 1 else index
}

/** The index of the item with this key. Earlier rows can move a heading to a different row. The row then gives the index. */
fun anchorIndex(items: List<BrowseItem>, key: String?): Int? {
    val index = items.indexOfFirst { it.key == key }
    if (index >= 0) return index
    return key?.removePrefix("heading:")?.let { jumpIndex(items, it) }
}
