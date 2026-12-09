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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryShow
import org.rainbrook.rainbrook.library.LibrarySort
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.library.LibraryView
import org.rainbrook.rainbrook.library.MenuEntry
import org.rainbrook.rainbrook.library.MenuGroup
import org.rainbrook.rainbrook.library.PlaylistSection
import org.rainbrook.rainbrook.navigation.Page

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryRoot(
    state: LibraryState,
    listState: LazyListState,
    onState: (LibraryState) -> Unit,
    onPage: (Page) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        RootBar(R.string.destination_library, actions = {
            if (state.hasRows) TextButton(onClick = {}) { Text(stringResource(R.string.select)) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.sort_default), stringResource(R.string.sort_and_view))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    state.menu.forEachIndexed { index, group ->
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
                                    onState(state.choose(entry))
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
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            LibrarySegment.entries.forEachIndexed { index, segment ->
                SegmentedButton(
                    selected = state.segment == segment,
                    onClick = { onState(state.select(segment)) },
                    shape = SegmentedButtonDefaults.itemShape(index, LibrarySegment.entries.size),
                    icon = {},
                ) { Text(stringResource(segment.title), maxLines = 1) }
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            items(state.items) { item ->
                when (item) {
                    LibraryItem.AddPrivateFeed -> ListItem(
                        modifier = Modifier.clickable(role = Role.Button) { onPage(Page.AddPrivateFeed) },
                        headlineContent = {
                            Text(stringResource(R.string.add_private_feed_row), color = MaterialTheme.colorScheme.primary)
                        },
                    )
                    is LibraryItem.SectionHeading -> Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(item.section.title),
                            modifier = Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (item.hasNew) TextButton(onClick = { onPage(Page.NewPlaylist) }) {
                            Icon(painterResource(R.drawable.add_default), null)
                            Text(stringResource(R.string.new_action))
                        }
                    }
                    is LibraryItem.Note -> Text(
                        stringResource(when (item.segment) {
                            LibrarySegment.Releases -> R.string.note_releases
                            LibrarySegment.Artists -> R.string.note_artists
                            LibrarySegment.Tracks -> R.string.note_tracks
                            LibrarySegment.Playlists -> error("Playlists has no note")
                        }),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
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
        LibrarySort.Newest -> R.string.sort_newest
        LibrarySort.Oldest -> R.string.sort_oldest
        LibrarySort.AToZ -> R.string.sort_a_to_z
        LibrarySort.ZToA -> R.string.sort_z_to_a
    }
    is MenuEntry.Show -> when (value) {
        LibraryShow.AllReleases -> R.string.show_all_releases
        LibraryShow.DownloadedOnly -> R.string.show_downloaded_only
        LibraryShow.PrivateFeedsOnly -> R.string.show_private_feeds_only
    }
    is MenuEntry.View -> when (value) {
        LibraryView.Rows -> R.string.view_rows
        LibraryView.Tiles -> R.string.view_tiles
    }
}

private val PlaylistSection.title: Int get() = when (this) {
    PlaylistSection.YourPlaylists -> R.string.your_playlists
    PlaylistSection.CuratorsYouFollow -> R.string.curators_you_follow
    PlaylistSection.PublicPlaylists -> R.string.public_playlists
}
