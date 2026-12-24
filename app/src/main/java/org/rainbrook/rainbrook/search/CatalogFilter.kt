package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.FilterFields
import uniffi.musicindex_ffi.ListFilter
import uniffi.musicindex_ffi.NodeOptions

private val emptyFilterFields = FilterFields(emptyMap(), emptyMap())

/** The filter before the node options arrive and with no saved text. */
val noSavedFilter = ListFilter(text = "", fields = emptyFilterFields, showExplicit = false)

/**
 * The filter of a catalog list. The node fields are in the filter only when the list has a use for them, so a list
 * that shows all items has one value for each node.
 */
fun catalogFilter(text: String, options: NodeOptions?, showExplicit: Boolean = false): ListFilter =
    ListFilter(
        text = if (options == null || text.isBlank()) "" else text,
        fields = if (showExplicit && text.isBlank()) emptyFilterFields else options?.filterFields ?: emptyFilterFields,
        showExplicit = showExplicit,
    )
