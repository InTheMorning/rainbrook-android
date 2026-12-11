package org.rainbrook.rainbrook.search

fun railLetter(selected: String?, settledKey: Any?, firstKey: Any?, firstLetter: String?): String =
    if (selected != null && settledKey != null && settledKey == firstKey) selected else firstLetter ?: "#"
