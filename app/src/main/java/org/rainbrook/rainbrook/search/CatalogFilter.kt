package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.ListFilter
import uniffi.musicindex_ffi.NodeOptions

fun catalogFilter(text: String, options: NodeOptions): ListFilter? =
    if (text.trim().isEmpty()) null else ListFilter(text, options.filterFields)
