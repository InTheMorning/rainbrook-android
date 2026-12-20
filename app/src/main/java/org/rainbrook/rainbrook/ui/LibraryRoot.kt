package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryShow
import uniffi.musicindex_ffi.ListSort
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.filterRows
import org.rainbrook.rainbrook.library.listIndex
import uniffi.musicindex_ffi.LibraryArtistRoute
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.FollowKind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import org.rainbrook.rainbrook.library.MenuEntry
import org.rainbrook.rainbrook.library.MenuGroup
import uniffi.musicindex_ffi.PlaylistsSection
import uniffi.musicindex_ffi.playlistsSections
import uniffi.musicindex_ffi.playlistsSectionTitle
import org.rainbrook.rainbrook.navigation.Page
import androidx.activity.compose.BackHandler
import org.rainbrook.rainbrook.library.LibrarySelection
import org.rainbrook.rainbrook.library.LibrarySelectionItems
import uniffi.musicindex_ffi.PodcastView
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.boostCountText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryRoot(
    state: LibraryState,
    content: LibraryContent,
    listState: LazyListState,
    onState: (LibraryState) -> Unit,
    onPage: (Page) -> Unit,
) {
    val view by content.views.collectAsState()
    val rows = view.lists
    val releasesById = if (state.segment == LibrarySegment.Artists) remember(view.releases) {
        view.releases.filter { it.group == MediumGroup.MUSIC }.associateBy { it.feedGuid }
    } else emptyMap()
    val downloadRevision = content.downloads?.revision?.collectAsState()?.value
    val releases = remember(view, content, state.show, state.segment, downloadRevision) {
        if (state.segment == LibrarySegment.Releases) state.show.filterRows(rows.releases,
            itemState = { content.itemState(LibraryItem.Release(it.feedGuid, it.group)) },
            isPrivate = { keyCoverSource(it.feedGuid) == CoverSource.PrivateFeed })
        else rows.releases
    }
    val snapshot by content.playlistSnapshot.collectAsState()
    val podcasts = rows.podcasts
    val sort = rows.sorts[LibrarySegment.Playlists.listIndex]
    val sections = remember(snapshot, view, sort) { playlistsSections(snapshot, view, sort) }
    LaunchedEffect(content) { content.refreshPrivateFeeds() }
    LaunchedEffect(state.segment) { content.shown(state.segment) }
    var menuOpen by remember { mutableStateOf(false) }
    // Rainbrook ADR 0044 items 17 to 24. A change of the segment or of Show ends the selection.
    var selection by rememberPageSelection(state.segment, state.show)
    BackHandler(enabled = selection.isActive) { selection = selection.end() }
    val selectable: Set<String> = when (state.segment) {
        LibrarySegment.Releases -> releases.filter { it.tracks.isNotEmpty() }.map { it.feedGuid }.toSet()
        LibrarySegment.Artists -> rows.artists.filter { it.feedGuids.isNotEmpty() }.map { it.id }.toSet()
        LibrarySegment.Tracks -> rows.tracks.map { it.trackGuid }.toSet()
        LibrarySegment.Playlists, LibrarySegment.Podcasts -> emptySet()
    }
    fun select(id: String, label: String) =
        ItemSelect(id in selection.selected, id in selectable, label) { selection = selection.toggle(id, selectable) }
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.destination_library, actions = {
            // R-NAV-13 item 3: Select shows while the segment has rows. Playlists has no selection, as on the iPhone.
            val hasRows = when (state.segment) {
                LibrarySegment.Releases -> releases.isNotEmpty()
                LibrarySegment.Artists -> rows.artists.isNotEmpty()
                LibrarySegment.Tracks -> rows.tracks.isNotEmpty()
                LibrarySegment.Playlists, LibrarySegment.Podcasts -> false
            }
            if (selection.isActive) TextButton(onClick = { selection = selection.toggleAll(selectable) }) {
                Text(stringResource(if (selection.allSelected(selectable)) R.string.clear else R.string.select_all))
            } else if (hasRows) TextButton(onClick = { selection = selection.start() }) { Text(stringResource(R.string.select)) }
            val list = state.segment.list
            if (list != null) Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.sort_default), stringResource(R.string.sort_and_view))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    state.menu(rows.sorts[state.segment.listIndex]).forEachIndexed { index, group ->
                        if (index > 0) HorizontalDivider()
                        Text(
                            stringResource(group.group.title),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        group.entries.forEach { entry ->
                            DropdownMenuItem(
                                text = { Text(stringResource(entry.title)) },
                                onClick = {
                                    if (entry is MenuEntry.Sort) content.sort(list, entry.value)
                                    else onState(state.choose(entry))
                                    menuOpen = false
                                },
                                modifier = Modifier.semantics { selected = entry == group.selected },
                                leadingIcon = if (entry == group.selected) {
                                    { Icon(painterResource(R.drawable.check_default), null) }
                                } else null,
                            )
                        }
                    }
                }
            }
        })
        Tray(rows.segments.map(LibrarySegment::fromBinding), state.segment, label = { stringResource(it.title) },
            onSelect = {
                if (it != state.segment && (it == LibrarySegment.Podcasts || state.segment == LibrarySegment.Podcasts)) {
                    listState.requestScrollToItem(0)
                }
                onState(state.select(it))
            }, modifier = Modifier.padding(horizontal = 16.dp), fitLabels = true)
        if (state.segment == LibrarySegment.Podcasts) {
            Tray(podcasts.views, podcasts.view, label = { stringResource(it.title) },
                onSelect = {
                    if (it != podcasts.view) {
                        listState.requestScrollToItem(0)
                        content.selectPodcastView(it)
                    }
                }, modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp))
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            fun androidx.compose.foundation.lazy.LazyListScope.heading(text: String) {
                if (text.isNotEmpty()) item { Text(text, Modifier.padding(16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium) }
            }
            // ADR 0013 R-NAV-13 item 4: the View menu selects rows or a grid of two tiles on each line.
            fun <T> androidx.compose.foundation.lazy.LazyListScope.entries(list: List<T>, id: (T) -> String,
                label: (T) -> String, row: @Composable (T) -> Unit, tile: @Composable (T) -> Unit) {
                val visibleIds = list.map(id).toSet()
                val headings = rows.sections.getOrNull(state.segment.listIndex).orEmpty().mapNotNull { section ->
                    section.ids.firstOrNull { it in visibleIds }?.let { it to section.letter }
                }.toMap()
                fun letter(id: String) = headings[id].orEmpty()
                if (state.view == LibraryLayout.Rows) list.forEach { entry ->
                    heading(letter(id(entry)))
                    item(key = id(entry)) {
                        if (selection.isActive) SelectableRow(select(id(entry), label(entry))) { row(entry) } else row(entry)
                    }
                } else {
                    val sections = mutableListOf<MutableList<T>>()
                    list.forEach { entry ->
                        if (sections.isEmpty() || letter(id(entry)).isNotEmpty()) sections += mutableListOf(entry)
                        else sections.last() += entry
                    }
                    sections.forEach { section ->
                        heading(letter(id(section.first())))
                        section.chunked(2).forEach { line ->
                            item(key = "tiles:" + id(line.first())) { LibraryTileRow(line.map { entry -> {
                                if (selection.isActive) SelectableTile(select(id(entry), label(entry))) { tile(entry) } else tile(entry)
                            } }) }
                        }
                    }
                }
            }
            fun androidx.compose.foundation.lazy.LazyListScope.note(empty: Boolean, text: Int) {
                if (empty) item {
                    Text(stringResource(text), Modifier.padding(16.dp).politeLiveRegion(),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            fun androidx.compose.foundation.lazy.LazyListScope.showNote(empty: Boolean, defaultText: Int, filterText: Int) {
                if (!empty) return
                if (state.show == LibraryShow.AllReleases) {
                    note(true, defaultText)
                } else {
                    note(true, filterText)
                    item {
                        TextButton(
                            onClick = { onState(state.choose(MenuEntry.Show(LibraryShow.AllReleases))) },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) { Text(stringResource(R.string.show_all_releases_action)) }
                    }
                }
            }
            when (state.segment) {
                LibrarySegment.Releases -> {
                    entries(releases, { it.feedGuid }, ::releaseLabel,
                        { row -> LibraryReleaseRow(row) { onPage(libraryReleasePage(row.feedGuid, row.title, row.group)) } },
                        { row -> LibraryReleaseTile(row) { onPage(libraryReleasePage(row.feedGuid, row.title, row.group)) } })
                    // R-NAV-13 item 6: Add Private Feed… is the last row of Releases. It does not show in the selection.
                    if (!selection.isActive) item { ListItem(modifier = Modifier.clickable(role = Role.Button) { onPage(Page.AddPrivateFeed) }) {
                        Text(stringResource(R.string.add_private_feed_row), color = MaterialTheme.colorScheme.primary)
                    } }
                    showNote(releases.isEmpty(), R.string.note_releases, R.string.no_release_matches_filter)
                }
                LibrarySegment.Tracks -> {
                    entries(rows.tracks, { it.trackGuid }, ::trackLabel,
                        { row -> LibraryTracksSegmentRow(row) { onPage(libraryReleasePage(row.feedGuid, row.releaseTitle, row.group)) } },
                        { row -> LibraryTrackTile(row) { onPage(libraryReleasePage(row.feedGuid, row.releaseTitle, row.group)) } })
                    note(rows.tracks.isEmpty(), R.string.note_tracks)
                }
                LibrarySegment.Artists -> {
                    entries(rows.artists, { it.id }, { it.title }, { row ->
                        val artwork = remember(row, releasesById) { EntityArtworkInput.libraryArtist(row, releasesById).resolve() }
                        EntityRow(row.title, null, false, null, row.linkState?.let { RowDotColor.ARTIST to row.hollow },
                            row.typeWord, null, linkState = row.linkState, artwork = artwork) {
                            openArtist(row.route, onPage)
                        }
                    }, { row ->
                        val artwork = remember(row, releasesById) { EntityArtworkInput.libraryArtist(row, releasesById).resolve() }
                        LibraryTile(row.title, null, null, row.linkState?.let { RowDotColor.ARTIST }, row.hollow, row.typeWord,
                            { openArtist(row.route, onPage) }, linkState = row.linkState, artwork = artwork)
                    })
                    note(rows.artists.isEmpty(), R.string.note_artists)
                }
                LibrarySegment.Podcasts -> when (podcasts.view) {
                    PodcastView.SHOWS -> {
                        items(podcasts.shows, key = { it.feedGuid }) { show ->
                            EntityRow(show.title, show.artist, false, show.artworkUrl, null, null, null,
                                entity = RowDotColor.FEED) {
                                onPage(Page.LibraryShow(show.feedGuid, show.title))
                            }
                        }
                        note(podcasts.showsEmpty, R.string.library_shows_empty)
                    }
                    PodcastView.EPISODES -> {
                        items(podcasts.episodes, key = { it.trackGuid }) { episode ->
                            LibraryTracksSegmentRow(episode) { onPage(Page.LibraryShow(episode.feedGuid, episode.releaseTitle)) }
                        }
                        note(podcasts.episodesEmpty, R.string.library_episodes_empty)
                    }
                }
                LibrarySegment.Playlists -> {
                    item { PlaylistError(content) }
                    sections.sections.forEach { section ->
                        item { Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(playlistsSectionTitle(section), Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                            if (section == PlaylistsSection.YOURS) TextButton(onClick = { content.playlistDraft = emptyList(); onPage(Page.NewPlaylist) }) {
                                Icon(painterResource(R.drawable.add_default), null)
                                Text(stringResource(R.string.new_action))
                            }
                        } }
                        if (section == PlaylistsSection.YOURS) {
                            if (sections.personal.isEmpty()) item { Text(stringResource(R.string.playlists_empty), Modifier.padding(16.dp)) }
                            items(sections.personal, key = { "personal:${it.id}" }) { playlist ->
                                PersonalPlaylistRow(playlist) { onPage(Page.PersonalPlaylist(playlist.id, playlist.name)) }
                            }
                        }
                        val publicRows = when (section) {
                            PlaylistsSection.YOURS -> emptyList()
                            PlaylistsSection.CURATORS -> sections.curators
                            PlaylistsSection.PUBLIC_LIST -> sections.publicRows
                        }
                        items(publicRows, key = { it.id }) { row ->
                            EntityRow(row.title, row.note, false, row.artworkUrl, null, row.curator?.label, null) {
                                onPage(if (row.route.kind == FollowKind.CURATOR) Page.Curator(row.route.key, row.route.name)
                                    else Page.Playlist(row.route.key, row.route.name))
                            }
                        }
                    }
                }
            }
        }
        if (selection.isActive) LibrarySelectionFooter(state.segment, rows, selection.selected intersect selectable, content) {
            selection = selection.end()
        }
    }
}

/** The selection bar with the actions of the iPhone Library (Rainbrook ADR 0044 items 19 to 24). */
@Composable
private fun LibrarySelectionFooter(segment: LibrarySegment, rows: uniffi.musicindex_ffi.LibraryListsView,
    chosen: Set<String>, content: LibraryContent, end: () -> Unit) {
    content.downloads?.revision?.collectAsState()?.value
    val all by content.views.collectAsState()
    val artists = rows.artists.filter { it.id in chosen }
    val releases = rows.releases.filter { it.feedGuid in chosen }
    val trackRows = rows.tracks.filter { it.trackGuid in chosen }
    // Item 23: a selected artist stands for the Library tracks of its feeds.
    val tracks: List<LibraryTrack> = when (segment) {
        LibrarySegment.Artists -> artists.flatMap { it.feedGuids }.toSet().let { feeds -> all.allTracks.filter { it.feedGuid in feeds } }
        LibrarySegment.Releases -> releases.flatMap { it.tracks }
        else -> trackRows
    }
    val items = when (segment) {
        LibrarySegment.Artists -> LibrarySelectionItems.Artists(artists.flatMap { it.feedGuids }.toSet(), artists.map { it.title })
        LibrarySegment.Releases -> LibrarySelectionItems.Releases(releases.map { it.feedGuid }, releases.map { it.title })
        else -> LibrarySelectionItems.Tracks(trackRows.map { it.trackGuid }, trackRows.map { it.title })
    }
    val (one, many) = when (segment) {
        LibrarySegment.Artists -> R.string.unit_artist to R.string.unit_artists
        LibrarySegment.Releases -> R.string.unit_release to R.string.unit_releases
        else -> R.string.unit_track to R.string.unit_tracks
    }
    val count = boostCountText(chosen.size.toLong(), stringResource(one), stringResource(many))
    val downloads = content.downloads
    LibrarySelectionBar(count,
        canDownload = tracks.any { downloads?.canDownload(it.trackGuid) == true },
        canRemoveDownload = tracks.any { downloads?.hasDownload(it.trackGuid) == true },
        canRemove = chosen.isNotEmpty(),
        onDone = { content.action(); end() },
        onDownload = { content.action(); end(); content.downloadTracks(tracks) },
        onRemoveDownload = { end(); content.removeSelectedDownloads(tracks, items.titles) },
        onRemove = { end(); content.removeSelection(items) })
}

private fun openArtist(route: LibraryArtistRoute?, onPage: (Page) -> Unit) = when (route) {
    is LibraryArtistRoute.Publisher -> onPage(Page.ArtistPublisher(route.feedGuid, route.name))
    is LibraryArtistRoute.Name -> onPage(Page.ArtistName(route.key, route.name))
    null -> Unit
}

private val LibrarySegment.title: Int get() = when (this) {
    LibrarySegment.Releases -> R.string.scope_releases
    LibrarySegment.Artists -> R.string.scope_artists
    LibrarySegment.Tracks -> R.string.scope_tracks
    LibrarySegment.Playlists -> R.string.library_playlists
    LibrarySegment.Podcasts -> R.string.scope_podcasts
}

private val PodcastView.title: Int get() = when (this) {
    PodcastView.SHOWS -> R.string.library_shows
    PodcastView.EPISODES -> R.string.library_episodes
}

private val MenuGroup.title: Int get() = when (this) {
    MenuGroup.Sort -> R.string.sort
    MenuGroup.Show -> R.string.menu_show
    MenuGroup.View -> R.string.menu_view
}

private val MenuEntry.title: Int get() = when (this) {
    is MenuEntry.Sort -> when (value) {
        ListSort.NEWEST -> R.string.sort_newest
        ListSort.OLDEST -> R.string.sort_oldest
        ListSort.A_TO_Z -> R.string.sort_a_to_z
        ListSort.Z_TO_A -> R.string.sort_z_to_a
    }
    is MenuEntry.Show -> when (value) {
        LibraryShow.AllReleases -> R.string.show_all_releases
        LibraryShow.DownloadedOnly -> R.string.show_downloaded_only
        LibraryShow.PrivateFeedsOnly -> R.string.show_private_feeds_only
    }
    is MenuEntry.View -> when (value) {
        LibraryLayout.Rows -> R.string.view_rows
        LibraryLayout.Tiles -> R.string.view_tiles
    }
}
