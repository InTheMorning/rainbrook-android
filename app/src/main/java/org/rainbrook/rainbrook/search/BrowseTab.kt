package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.NodeOptions

enum class BrowseTab { Releases, Artists, Tracks }

fun browseTabs(options: NodeOptions?): List<BrowseTab> =
    if (options?.recentTracks == true) BrowseTab.entries else listOf(BrowseTab.Releases, BrowseTab.Artists)

fun shownBrowseTab(selected: BrowseTab, tabs: List<BrowseTab>): BrowseTab =
    selected.takeIf { it in tabs } ?: BrowseTab.Releases
