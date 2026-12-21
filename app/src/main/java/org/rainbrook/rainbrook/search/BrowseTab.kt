package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.BrowseTab
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.browseTabs

fun browseTabs(options: NodeOptions?): List<BrowseTab> =
    browseTabs().filter { it != BrowseTab.TRACKS || options?.recentTracks == true }

fun shownBrowseTab(selected: BrowseTab, tabs: List<BrowseTab>): BrowseTab =
    selected.takeIf { it in tabs } ?: BrowseTab.RELEASES
