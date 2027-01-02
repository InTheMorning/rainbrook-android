package org.rainbrook.rainbrook.library

/** Rainbrook ADR 0044 items 17, 18 and 24: the selection of selectable Library items. The iPhone has `ListSelection`. */
data class LibrarySelection(val isActive: Boolean = false, val selected: Set<String> = emptySet()) {
    fun start() = copy(isActive = true)
    fun end() = LibrarySelection()
    fun keep(ids: Set<String>): LibrarySelection {
        if (ids.containsAll(selected)) return this
        return copy(selected = selected intersect ids)
    }

    fun toggle(id: String, selectable: Set<String>): LibrarySelection {
        if (!isActive || id !in selectable) return this
        return copy(selected = if (id in selected) selected - id else selected + id)
    }
    /** True when the button shows Clear, false when it shows Select all. */
    fun allSelected(selectable: Set<String>) = selectable.isNotEmpty() && selected.containsAll(selectable)
    fun toggleAll(selectable: Set<String>): LibrarySelection {
        if (!isActive) return this
        return copy(selected = if (allSelected(selectable)) emptySet() else selectable)
    }
}

/** The selected items of one Library segment, with the titles for the undo pill (Rainbrook ADR 0044 item 23). */
sealed interface LibrarySelectionItems {
    val titles: List<String>
    val item: uniffi.musicindex_ffi.RemovedItem
    data class Artists(val feedGuids: Set<String>, override val titles: List<String>) : LibrarySelectionItems {
        override val item get() = uniffi.musicindex_ffi.RemovedItem.ARTIST
    }
    data class Releases(val feedGuids: List<String>, override val titles: List<String>) : LibrarySelectionItems {
        override val item get() = uniffi.musicindex_ffi.RemovedItem.RELEASE
    }
    data class Tracks(val trackGuids: List<String>, override val titles: List<String>) : LibrarySelectionItems {
        override val item get() = uniffi.musicindex_ffi.RemovedItem.TRACK
    }
}
