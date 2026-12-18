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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryShow
import uniffi.musicindex_ffi.ListSort
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.list
import org.rainbrook.rainbrook.library.listIndex
import uniffi.musicindex_ffi.LibraryArtistRoute
import uniffi.musicindex_ffi.FollowKind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import org.rainbrook.rainbrook.library.MenuEntry
import org.rainbrook.rainbrook.library.MenuGroup
import uniffi.musicindex_ffi.PlaylistsSection
import uniffi.musicindex_ffi.playlistsSections
import uniffi.musicindex_ffi.playlistsSectionTitle
import org.rainbrook.rainbrook.navigation.Page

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
    val snapshot by content.playlistSnapshot.collectAsState()
    val sort = rows.sorts[LibrarySegment.Playlists.listIndex]
    val sections = remember(snapshot, view, sort) { playlistsSections(snapshot, view, sort) }
    LaunchedEffect(content) { content.refreshPrivateFeeds() }
    LaunchedEffect(state.segment) { content.shown(state.segment) }
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.destination_library, actions = {
            val hasRows = when (state.segment) {
                LibrarySegment.Releases -> rows.releases.isNotEmpty()
                LibrarySegment.Artists -> rows.artists.isNotEmpty()
                LibrarySegment.Tracks -> rows.tracks.isNotEmpty()
                LibrarySegment.Playlists -> rows.publicRows.isNotEmpty()
            }
            if (hasRows) TextButton(onClick = {}) { Text(stringResource(R.string.select)) }
            Box {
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
                                    if (entry is MenuEntry.Sort) content.sort(state.segment.list, entry.value)
                                    else onState(state.choose(entry))
                                    menuOpen = false
                                },
                                leadingIcon = if (entry == group.selected) {
                                    { Icon(painterResource(R.drawable.check_default), null) }
                                } else null,
                            )
                        }
                    }
                }
            }
        })
        Tray(LibrarySegment.entries, state.segment, label = { stringResource(it.title) },
            onSelect = { onState(state.select(it)) }, modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            fun letter(id: String): String = rows.sections.getOrNull(state.segment.listIndex)
                ?.firstOrNull { it.ids.firstOrNull() == id }?.letter.orEmpty()
            fun androidx.compose.foundation.lazy.LazyListScope.heading(text: String) {
                if (text.isNotEmpty()) item { Text(text, Modifier.padding(16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium) }
            }
            // ADR 0013 R-NAV-13 item 4: the View menu selects rows or a grid of two tiles on each line.
            fun <T> androidx.compose.foundation.lazy.LazyListScope.entries(list: List<T>, id: (T) -> String,
                row: @Composable (T) -> Unit, tile: @Composable (T) -> Unit) {
                if (state.view == LibraryLayout.Rows) list.forEach { entry ->
                    heading(letter(id(entry)))
                    item(key = id(entry)) { row(entry) }
                } else {
                    val sections = mutableListOf<MutableList<T>>()
                    list.forEach { entry ->
                        if (sections.isEmpty() || letter(id(entry)).isNotEmpty()) sections += mutableListOf(entry)
                        else sections.last() += entry
                    }
                    sections.forEach { section ->
                        heading(letter(id(section.first())))
                        section.chunked(2).forEach { line ->
                            item(key = "tiles:" + id(line.first())) { LibraryTileRow(line.map { { tile(it) } }) }
                        }
                    }
                }
            }
            fun androidx.compose.foundation.lazy.LazyListScope.note(empty: Boolean) {
                if (empty && state.segment != LibrarySegment.Playlists) item {
                    Text(stringResource(when (state.segment) {
                        LibrarySegment.Releases -> R.string.note_releases
                        LibrarySegment.Artists -> R.string.note_artists
                        else -> R.string.note_tracks
                    }), Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (state.segment) {
                LibrarySegment.Releases -> {
                    entries(rows.releases, { it.feedGuid },
                        { row -> LibraryReleaseRow(row) { onPage(libraryReleasePage(row.feedGuid, row.title)) } },
                        { row -> LibraryReleaseTile(row) { onPage(libraryReleasePage(row.feedGuid, row.title)) } })
                    // R-NAV-13 item 6: Add Private Feed… is the last row of Releases.
                    item { ListItem(modifier = Modifier.clickable(role = Role.Button) { onPage(Page.AddPrivateFeed) }) {
                        Text(stringResource(R.string.add_private_feed_row), color = MaterialTheme.colorScheme.primary)
                    } }
                    note(rows.releases.isEmpty())
                }
                LibrarySegment.Tracks -> {
                    entries(rows.tracks, { it.trackGuid },
                        { row -> LibraryTracksSegmentRow(row) { onPage(libraryReleasePage(row.feedGuid, row.releaseTitle)) } },
                        { row -> LibraryTrackTile(row) { onPage(libraryReleasePage(row.feedGuid, row.releaseTitle)) } })
                    note(rows.tracks.isEmpty())
                }
                LibrarySegment.Artists -> {
                    entries(rows.artists, { it.id }, { row ->
                        EntityRow(row.title, null, false, row.artworkUrl, row.linkState?.let { uniffi.musicindex_ffi.RowDotColor.ARTIST to row.hollow }, row.typeWord, null, linkState = row.linkState) {
                            openArtist(row.route, onPage)
                        }
                    }, { row ->
                        LibraryTile(row.title, null, row.artworkUrl?.let { org.rainbrook.rainbrook.cover.Cover(it, org.rainbrook.rainbrook.cover.CoverSource.Index) },
                            row.linkState?.let { uniffi.musicindex_ffi.RowDotColor.ARTIST }, row.hollow, row.typeWord,
                            { openArtist(row.route, onPage) }, linkState = row.linkState)
                    })
                    note(rows.artists.isEmpty())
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
    }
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
