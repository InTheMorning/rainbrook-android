package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.NodeOptions

enum class BrowseTab { Releases, Artists, Tracks, Podcasts }

/** Podcasts shows from the first view, also before the node options load (musicindex ADR 0149 R-PODSEARCH-4). */
fun browseTabs(options: NodeOptions?): List<BrowseTab> =
    if (options?.recentTracks == true) BrowseTab.entries
    else listOf(BrowseTab.Releases, BrowseTab.Artists, BrowseTab.Podcasts)

fun shownBrowseTab(selected: BrowseTab, tabs: List<BrowseTab>): BrowseTab =
    selected.takeIf { it in tabs } ?: BrowseTab.Releases
