package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.FilterFields
import uniffi.musicindex_ffi.ListFilter
import uniffi.musicindex_ffi.NodeOptions

/**
 * The filter of a catalog list before the node options arrive and with no saved text. A list with no filter hides the
 * explicit items. The app shows them until it has the toggle of musicindex ADR 0164. The node fields have no use here,
 * and one value for all nodes prevents a second request for the same first page.
 */
val noSavedFilter = ListFilter(text = "", fields = FilterFields(emptyMap(), emptyMap()), showExplicit = true)

fun catalogFilter(text: String, options: NodeOptions?): ListFilter =
    if (options == null || text.isBlank()) noSavedFilter
    else ListFilter(text = text, fields = options.filterFields, showExplicit = true)
