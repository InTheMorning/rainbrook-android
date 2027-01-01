package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.navigation.Destination
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryShow
import uniffi.musicindex_ffi.ListSort
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.dot
import org.rainbrook.rainbrook.library.filterRows
import org.rainbrook.rainbrook.library.listIndex
import uniffi.musicindex_ffi.LibraryArtistRoute
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.FollowKind
import uniffi.musicindex_ffi.isPrivateKey
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import org.rainbrook.rainbrook.library.MenuEntry
import org.rainbrook.rainbrook.library.MenuGroup
import uniffi.musicindex_ffi.PlaylistsSection
import uniffi.musicindex_ffi.PlaylistsSectionsView
import uniffi.musicindex_ffi.PersonalPlaylist
import uniffi.musicindex_ffi.headingLetter
import uniffi.musicindex_ffi.orderKey
import uniffi.musicindex_ffi.playlistsSections
import uniffi.musicindex_ffi.playlistsSectionTitle
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.shownNote
import androidx.activity.compose.BackHandler
import org.rainbrook.rainbrook.library.LibrarySelection
import org.rainbrook.rainbrook.library.LibrarySelectionItems
import uniffi.musicindex_ffi.PodcastView
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.LibrarySection
import uniffi.musicindex_ffi.LibraryFollowRow
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.CountUnit
import uniffi.musicindex_ffi.boostCountText
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.FeedPageKind
import uniffi.musicindex_ffi.NewRow
import uniffi.musicindex_ffi.NewRowKind
import uniffi.musicindex_ffi.ReportKind
import uniffi.musicindex_ffi.ReportSubject
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowActions
import uniffi.musicindex_ffi.TrackRowPlace

/** The cover size of each entry of a line, in a list with [width] pixels. */
@Composable
internal fun libraryCoverSizes(layout: LibraryLayout, width: Int): List<Dp> =
    if (layout == LibraryLayout.Tiles) with(LocalDensity.current) {
        val tiles = (width - 2 * TILE_HORIZONTAL_PADDING.roundToPx() - TILE_SPACING.roundToPx()).coerceAtLeast(0)
        listOf((tiles / 2).toDp(), (tiles - tiles / 2).toDp())
    } else listOf(48.dp)

internal data class LibraryLine<T>(val key: String, val heading: String, val entries: List<T>)

internal fun <T> libraryLines(
    entries: List<T>, id: (T) -> String, sections: List<LibrarySection>, layout: LibraryLayout,
): List<LibraryLine<T>> {
    val ids = entries.map(id).toSet()
    val headings = sections.mapNotNull { section ->
        section.ids.firstOrNull { it in ids }?.let { it to section.letter }
    }.toMap()
    if (layout == LibraryLayout.Rows) {
        return entries.map { LibraryLine(id(it), headings[id(it)].orEmpty(), listOf(it)) }
    }
    val groups = mutableListOf<MutableList<T>>()
    for (entry in entries) {
        if (groups.isEmpty() || !headings[id(entry)].isNullOrEmpty()) groups += mutableListOf(entry)
        else groups.last() += entry
    }
    return groups.flatMap { group ->
        group.chunked(2).mapIndexed { index, line ->
            val first = id(line.first())
            LibraryLine("tiles:$first", if (index == 0) headings[first].orEmpty() else "", line)
        }
    }
}

internal fun <T> List<LibraryLine<T>>.earlyRows(sizes: List<Dp>, art: (T) -> EntityCoverArt) = map { line ->
    EarlyRow(line.key) { line.entries.flatMapIndexed { index, entry -> art(entry).sizedCovers(sizes[index]) } }
}

private fun libraryCoverArt(url: String?, feedGuid: String) =
    url?.let { EntityCoverArt.Image(Cover(it, keyCoverSource(feedGuid))) } ?: EntityCoverArt.Placeholder

private fun playlistFollowRows(sections: PlaylistsSectionsView, section: PlaylistsSection) = when (section) {
    PlaylistsSection.YOURS -> emptyList()
    PlaylistsSection.CURATORS -> sections.curators
    PlaylistsSection.PUBLIC_LIST -> sections.publicRows
}

private fun personalPlaylistKey(playlist: PersonalPlaylist) = "personal:${playlist.id}"

/** The lines of the segment Playlists. The list and the early covers use the same lines. */
internal class PlaylistLines(
    private val order: List<PlaylistsSection>,
    val personal: List<LibraryLine<PersonalPlaylist>>,
    val follows: Map<PlaylistsSection, List<LibraryLine<LibraryFollowRow>>>,
) {
    fun earlyRows(sizes: List<Dp>): List<EarlyRow> = order.flatMap { section ->
        if (section == PlaylistsSection.YOURS) {
            personal.earlyRows(sizes) { EntityArtworkInput.personalPlaylist(it).resolve() }
        } else {
            follows.getValue(section).earlyRows(sizes) { row ->
                row.artworkUrl?.let { EntityCoverArt.Image(Cover(it, CoverSource.Index)) } ?: EntityCoverArt.Placeholder
            }
        }
    }
}

/** [headings] gives the letter above the first personal playlist of each letter. */
internal fun playlistLines(sections: PlaylistsSectionsView, headings: Map<String, String>, layout: LibraryLayout) =
    PlaylistLines(
        sections.sections,
        libraryLines(sections.personal, ::personalPlaylistKey, sections.personal.mapNotNull { playlist ->
            headings[playlist.id]?.let { LibrarySection(letter = it, ids = listOf(personalPlaylistKey(playlist))) }
        }, layout),
        sections.sections.associateWith { section ->
            libraryLines(playlistFollowRows(sections, section), { it.id }, emptyList(), layout)
        },
    )

@Composable
fun LibraryRoot(
    state: LibraryState,
    content: LibraryContent,
    listState: LazyListState,
    onState: (LibraryState) -> Unit,
    onPage: (Page) -> Unit,
) {
    val firstSegment by content.firstSegment.collectAsState()
    val segment = state.shownSegment(firstSegment)
    if (segment == null) {
        Column(Modifier.fillMaxSize()) {
            RootBar(Destination.Library)
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(16.dp).loadingLabel())
        }
    } else {
        CompositionLocalProvider(LocalLibraryList provides true) {
            LibrarySegmentContent(state.copy(segment = segment), content, listState, onState, onPage)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibrarySegmentContent(
    state: LibraryState,
    content: LibraryContent,
    listState: LazyListState,
    onState: (LibraryState) -> Unit,
    onPage: (Page) -> Unit,
) {
    val language = stringResource(R.string.language_tag)
    val view by content.views.collectAsState()
    val rows = view.lists
    val tracksByGuid = if (state.segment == LibrarySegment.New && rows.new.count > 0u)
        remember(view.allTracks) { view.allTracks.associateBy { it.trackGuid } }
    else emptyMap()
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
    val playlistHeadings = remember(sections.personal, sort) { personalPlaylistHeadings(sections.personal, sort) }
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
        LibrarySegment.New, LibrarySegment.Playlists, LibrarySegment.Podcasts -> emptySet()
    }
    fun select(id: String, label: String) =
        ItemSelect(id in selection.selected, id in selectable, label) { selection = selection.toggle(id, selectable) }
    val letterSections = rows.sections.getOrNull(state.segment.listIndex).orEmpty()
    val releaseLines = remember(releases, letterSections, state.view, state.segment) {
        if (state.segment == LibrarySegment.Releases) libraryLines(releases, { it.feedGuid }, letterSections, state.view)
        else emptyList()
    }
    val trackLines = remember(rows.tracks, letterSections, state.view, state.segment) {
        if (state.segment == LibrarySegment.Tracks) libraryLines(rows.tracks, { it.trackGuid }, letterSections, state.view)
        else emptyList()
    }
    val artistLines = remember(rows.artists, letterSections, state.view, state.segment) {
        if (state.segment == LibrarySegment.Artists) libraryLines(rows.artists, { it.id }, letterSections, state.view)
        else emptyList()
    }
    val shownPlaylists = remember(sections, playlistHeadings, state.view) {
        playlistLines(sections, playlistHeadings, state.view)
    }
    Column(Modifier.fillMaxSize()) {
        RootBar(Destination.Library, actions = {
            // R-NAV-13 item 3: Select shows while the segment has rows. Playlists has no selection, as on the iPhone.
            val hasRows = when (state.segment) {
                LibrarySegment.Releases -> releases.isNotEmpty()
                LibrarySegment.Artists -> rows.artists.isNotEmpty()
                LibrarySegment.Tracks -> rows.tracks.isNotEmpty()
                LibrarySegment.New, LibrarySegment.Playlists, LibrarySegment.Podcasts -> false
            }
            if (selection.isActive) TextButton(onClick = { selection = selection.toggleAll(selectable) }) {
                Text(stringResource(if (selection.allSelected(selectable)) R.string.clear_selection else R.string.select_all))
            } else if (hasRows) TextButton(onClick = { selection = selection.start() }) { Text(stringResource(R.string.select)) }
            val list = state.segment.list
            if (list != null) Box {
                AccentIconButton(onClick = { menuOpen = true }) {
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
        Tray(rows.segments.map(LibrarySegment::fromBinding), state.segment, label = {
            if (it == LibrarySegment.New && rows.new.count > 0u) stringResource(R.string.library_new_count, rows.new.count.toLong())
            else stringResource(it.title)
        }, onSelect = {
                if (it != state.segment && (it.list == null || state.segment.list == null)) {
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
        val list: LazyListScope.() -> Unit = {
            fun androidx.compose.foundation.lazy.LazyListScope.heading(text: String) {
                if (text.isNotEmpty()) item { Text(text, Modifier.padding(16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium) }
            }
            // ADR 0013 R-NAV-13 item 4: the View menu selects rows or a grid of two tiles on each line.
            fun <T> LazyListScope.entries(lines: List<LibraryLine<T>>, id: (T) -> String,
                label: @Composable (T) -> String, row: @Composable (T) -> Unit, tile: @Composable (T) -> Unit) {
                lines.forEach { line ->
                    heading(line.heading)
                    item(key = line.key) {
                        if (state.view == LibraryLayout.Rows) {
                            val entry = line.entries.single()
                            if (selection.isActive) SelectableRow(select(id(entry), label(entry))) { row(entry) } else row(entry)
                        } else {
                            LibraryTileRow(line.entries.map { entry -> {
                                if (selection.isActive) SelectableTile(select(id(entry), label(entry))) { tile(entry) } else tile(entry)
                            } })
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
                LibrarySegment.New -> {
                    if (rows.new.count == 0u) item {
                        Column(Modifier.padding(16.dp).politeLiveRegion()) {
                            Text(stringResource(R.string.library_new_empty_title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.library_new_empty_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    rows.new.sections.forEach { section ->
                        heading(section.headingText)
                        items(section.rows, key = { it.id }) { row ->
                            val open = row.pageOpen as FeedPageEvent.Open
                            val track = open.trackGuid?.let(tracksByGuid::get)
                            val title = track?.releaseTitle?.takeIf { it.isNotBlank() } ?: row.title
                            LibraryNewRow(row, open, track, content::markHeard) {
                                onPage(if (open.kind == FeedPageKind.PUBLIC_PLAYLIST) Page.Playlist(open.feedGuid, title)
                                    else libraryReleasePage(open.feedGuid, title, open.group, open.trackGuid))
                            }
                        }
                    }
                }
                LibrarySegment.Releases -> {
                    entries(releaseLines, { it.feedGuid }, { releaseLabel(it, language) },
                        { row -> LibraryReleaseRow(row) { onPage(libraryReleasePage(row.feedGuid, row.title, row.group)) } },
                        { row -> LibraryReleaseTile(row) { onPage(libraryReleasePage(row.feedGuid, row.title, row.group)) } })
                    // R-NAV-13 item 6: Add Private Feed… is the last row of Releases. It does not show in the selection.
                    if (!selection.isActive) item { ListItem(modifier = Modifier.clickable(role = Role.Button) { onPage(Page.AddPrivateFeed) }) {
                        Text(stringResource(R.string.add_private_feed_row), color = MaterialTheme.colorScheme.primary)
                    } }
                    showNote(releases.isEmpty(), R.string.note_releases, R.string.no_release_matches_filter)
                }
                LibrarySegment.Tracks -> {
                    entries(trackLines, { it.trackGuid }, { trackLabel(it, language) },
                        { row ->
                            val page = libraryTrackPage(row, view)
                            LibraryTracksSegmentRow(row, onClick = page?.let { { onPage(it) } })
                        },
                        { row -> LibraryTrackTile(row) { libraryTrackPage(row, view)?.let(onPage) } })
                    note(rows.tracks.isEmpty(), R.string.note_tracks)
                }
                LibrarySegment.Artists -> {
                    entries(artistLines, { it.id }, { row ->
                        listOfNotNull(row.title.withExplicitLabel(row.isExplicit), row.lines.spoken()).joinToString(", ")
                    }, { row ->
                        val artwork = remember(row, releasesById) { EntityArtworkInput.libraryArtist(row, releasesById).resolve() }
                        EntityRow(row.title, row.lines, null, entity = row.linkState?.let { RowDotColor.ARTIST },
                            linkState = row.linkState, artwork = artwork, isExplicit = row.isExplicit) {
                            openArtist(row.route, onPage)
                        }
                    }, { row ->
                        val artwork = remember(row, releasesById) { EntityArtworkInput.libraryArtist(row, releasesById).resolve() }
                        LibraryArtistTile(row, artwork) { openArtist(row.route, onPage) }
                    })
                    note(rows.artists.isEmpty(), R.string.note_artists)
                }
                LibrarySegment.Podcasts -> when (podcasts.view) {
                    PodcastView.SHOWS -> {
                        items(podcasts.shows, key = { it.feedGuid }) { show ->
                            LibraryShowEntry(show) {
                                onPage(Page.LibraryShow(show.feedGuid, show.title))
                            }
                        }
                        note(podcasts.showsEmpty, R.string.library_shows_empty)
                    }
                    PodcastView.EPISODES -> {
                        items(podcasts.episodes, key = { it.trackGuid }) { episode ->
                            val page = if (keyCoverSource(episode.feedGuid) == CoverSource.PrivateFeed)
                                libraryTrackPage(episode, view) else Page.LibraryShow(episode.feedGuid, episode.releaseTitle)
                            LibraryTracksSegmentRow(episode, RowList.LibraryEpisodes, page?.let { { onPage(it) } })
                        }
                        note(podcasts.episodesEmpty, R.string.library_episodes_empty)
                    }
                }
                LibrarySegment.Playlists -> {
                    item { PlaylistError(content) }
                    sections.sections.forEach { section ->
                        item { Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(playlistsSectionTitle(section, stringResource(R.string.language_tag)), Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                            if (section == PlaylistsSection.YOURS) TextButton(onClick = { content.playlistDraft = null; onPage(Page.NewPlaylist) }) {
                                Icon(painterResource(R.drawable.add_default), null)
                                Text(stringResource(R.string.new_action))
                            }
                        } }
                        if (section == PlaylistsSection.PUBLIC_LIST) {
                            view.publicFilter.shownNote()?.let { note ->
                                item(key = "public-playlists-filter") { FilterNoteRow(note) }
                            }
                        }
                        if (section == PlaylistsSection.YOURS) {
                            if (sections.personal.isEmpty()) item { Text(stringResource(R.string.playlists_empty), Modifier.padding(16.dp)) }
                            entries(shownPlaylists.personal, ::personalPlaylistKey, { it.name }, { playlist ->
                                PersonalPlaylistRow(playlist) { onPage(Page.PersonalPlaylist(playlist.id, playlist.name)) }
                            }, { playlist ->
                                LibraryPersonalPlaylistTile(playlist) { onPage(Page.PersonalPlaylist(playlist.id, playlist.name)) }
                            })
                        }
                        entries(shownPlaylists.follows.getValue(section), { it.id }, { it.title }, { row ->
                            EntityRow(row.title, row.lines, row.artworkUrl, entity = row.curator?.dot()?.first,
                                isExplicit = row.isExplicit, titleMaxLines = 2.takeIf { row.route.kind != FollowKind.CURATOR }) {
                                openFollow(row, onPage)
                            }
                        }, { row -> LibraryFollowTile(row) { openFollow(row, onPage) } })
                    }
                }
            }
        }
        val scope = rememberCoroutineScope()
        var refreshing by remember(content) { mutableStateOf(false) }
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = {
            if (!refreshing) {
                refreshing = true
                scope.launch {
                    try { content.refreshPrivateFeeds() }
                    finally { refreshing = false }
                }
            }
        }, modifier = Modifier.weight(1f), state = refreshState, indicator = {
            val position = Modifier.align(Alignment.TopCenter)
            PullToRefreshDefaults.Indicator(state = refreshState, isRefreshing = refreshing,
                modifier = if (refreshing) position.loadingLabel() else position)
        }) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val sizes = libraryCoverSizes(state.view, constraints.maxWidth)
                val early = when (state.segment) {
                    LibrarySegment.New -> remember(rows.new.sections) {
                        rows.new.sections.flatMap { section ->
                            section.rows.map { row -> earlyCoverRow(row.id) { row.imageUrl?.let { Cover(it, CoverSource.Index) } } }
                        }
                    }
                    LibrarySegment.Releases -> remember(releaseLines, sizes) {
                        releaseLines.earlyRows(sizes) { libraryCoverArt(it.artworkUrl, it.feedGuid) }
                    }
                    LibrarySegment.Artists -> remember(artistLines, releasesById, sizes) {
                        artistLines.earlyRows(sizes) { EntityArtworkInput.libraryArtist(it, releasesById).resolve() }
                    }
                    LibrarySegment.Tracks -> remember(trackLines, sizes) {
                        trackLines.earlyRows(sizes) { libraryCoverArt(it.artworkUrl, it.feedGuid) }
                    }
                    LibrarySegment.Podcasts -> remember(podcasts.view, podcasts.shows, podcasts.episodes) {
                        when (podcasts.view) {
                            PodcastView.SHOWS -> podcasts.shows.map { show ->
                                earlyCoverRow(show.feedGuid) { show.artworkUrl?.let { Cover(it, CoverSource.Index) } }
                            }
                            PodcastView.EPISODES -> podcasts.episodes.map { episode ->
                                earlyCoverRow(episode.trackGuid, EPISODE_COVER_SIZE) {
                                    episode.artworkUrl?.let { Cover(it, keyCoverSource(episode.feedGuid)) }
                                }
                            }
                        }
                    }
                    LibrarySegment.Playlists -> remember(shownPlaylists, sizes) { shownPlaylists.earlyRows(sizes) }
                }
                EarlyCovers(listState, early)
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), content = list)
            }
        }
        if (selection.isActive) LibrarySelectionFooter(state.segment, rows, selection.selected intersect selectable, content) {
            selection = selection.end()
        }
    }
}

private fun personalPlaylistHeadings(playlists: List<PersonalPlaylist>, sort: ListSort): Map<String, String> {
    if (sort != ListSort.A_TO_Z && sort != ListSort.Z_TO_A) return emptyMap()
    return buildMap {
        var previous: String? = null
        for (playlist in playlists) {
            val letter = headingLetter(orderKey(playlist.name))
            if (letter != previous) put(playlist.id, letter)
            previous = letter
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
    val unit = when (segment) {
        LibrarySegment.Artists -> CountUnit.ARTIST
        LibrarySegment.Releases -> CountUnit.RELEASE
        else -> CountUnit.TRACK
    }
    val count = boostCountText(chosen.size.toLong(), unit, stringResource(R.string.language_tag))
    val downloads = content.downloads
    val removesPrivate = when (segment) {
        LibrarySegment.Artists -> artists.any { it.feedGuids.any(::isPrivateKey) }
        LibrarySegment.Releases -> releases.any { isPrivateKey(it.feedGuid) }
        else -> trackRows.any { isPrivateKey(it.feedGuid) }
    }
    LibrarySelectionBar(count,
        canDownload = tracks.any { downloads?.canDownload(it.trackGuid) == true },
        canRemoveDownload = tracks.any { downloads?.hasDownload(it.trackGuid) == true },
        canRemove = chosen.isNotEmpty(),
        onDone = { content.action(); end() },
        onDownload = { end(); content.downloadTracks(tracks) },
        onRemoveDownload = { end(); content.removeSelectedDownloads(tracks, items.titles) },
        onRemove = { end(); content.removeSelection(items) },
        removesPrivate = removesPrivate)
}

private fun openFollow(row: LibraryFollowRow, onPage: (Page) -> Unit) =
    onPage(if (row.route.kind == FollowKind.CURATOR) Page.Curator(row.route.key, row.route.name)
        else Page.Playlist(row.route.key, row.route.name))

internal fun openArtist(route: LibraryArtistRoute?, onPage: (Page) -> Unit) = when (route) {
    is LibraryArtistRoute.Publisher -> onPage(Page.ArtistPublisher(route.feedGuid, route.name))
    is LibraryArtistRoute.Name -> onPage(Page.ArtistName(route.key, route.name))
    null -> Unit
}

private val LibrarySegment.title: Int get() = when (this) {
    LibrarySegment.New -> R.string.library_new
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
        ListSort.PAGE_ORDER, ListSort.PAGE_ORDER_REVERSED -> error("Page order is unavailable in the Library menu.")
    }
    is MenuEntry.Show -> when (value) {
        LibraryShow.AllReleases -> R.string.show_all_releases
        LibraryShow.DownloadedOnly -> R.string.show_downloaded_only
        LibraryShow.PrivateFeedsOnly -> R.string.show_private_feeds_only
    }
    is MenuEntry.View -> value.title
}

internal val LibraryLayout.title: Int get() = when (this) {
    LibraryLayout.Rows -> R.string.view_rows
    LibraryLayout.Tiles -> R.string.view_tiles
}

@Composable
internal fun LibraryNewRow(row: NewRow, open: FeedPageEvent.Open, track: LibraryTrack?,
    onHeard: (String) -> Unit, onClick: () -> Unit) {
    val block = if (row.kind == NewRowKind.TRACK) trackPlayBlock(row.isExplicit || track?.isExplicit == true) else null
    val click = trackClick(block, onClick)
    val titleColor = if (block != null) blockedTrackColor() else androidx.compose.ui.graphics.Color.Unspecified
    val controls = if (row.kind == NewRowKind.TRACK) {
        val item = LibraryItem.Track(open.feedGuid, requireNotNull(open.trackGuid), open.group)
        val playlists = LocalPlaylistContent.current
        trackRowControls(item, track?.let { it.audioUrl.isNotBlank() || it.candidates.isNotEmpty() } == true,
            place = TrackRowPlace.NEW, title = row.title, playBlock = block,
            playlist = { if (track != null) playlists?.selectPlaylist(listOf(track)) },
            markHeard = { onHeard(row.id) })
    } else {
        val report = LocalReportContent.current
        // A curator row is a new playlist of a followed curator, so its GUID is that of the playlist.
        val kind = if (row.kind == NewRowKind.RELEASE) ReportKind.RELEASE else ReportKind.PLAYLIST
        val slide = row.menu.filter { it.action == TrackRowAction.MARK_HEARD }
        TrackRowControls(TrackRowActions(row.menu, emptyList(), null, slide, TrackRowAction.MARK_HEARD),
            privateItem = false) { action ->
            when (action) {
                TrackRowAction.MARK_HEARD -> onHeard(row.id)
                TrackRowAction.REPORT -> report(ReportSubject(kind, row.title, open.feedGuid, null))
                else -> Unit
            }
        }
    }
    val entity = when (row.kind) {
        NewRowKind.RELEASE -> RowDotColor.FEED
        NewRowKind.TRACK -> RowDotColor.TRACK
        NewRowKind.PLAYLIST, NewRowKind.CURATOR -> RowDotColor.PLAYLIST
    }
    val placeholder = EntityColors.color(entity, isSystemInDarkTheme())
    val spoken = row.accessibilityLabel.replaceFirst(row.title, row.title.withExplicitLabel(row.isExplicit))
    TrackRowSlide(controls.actions, controls.privateItem, controls.run) { modifier ->
        ListItem(
            modifier = modifier.clickable(role = Role.Button, onClick = click).blockedTrackSemantics(block)
                .semantics { contentDescription = spoken },
            leadingContent = {
                TrackArtwork(row.imageUrl?.let { Cover(it, CoverSource.Index) }, CoverUse.Page,
                    size = 48.dp) { MarkPlaceholder(placeholder) }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LibraryTrackMenu(row.title, controls.actions, controls.privateItem, controls.run)
                    NewTrackDot()
                }
            },
        ) {
            Column(Modifier.clearAndSetSemantics {}) {
                val titleLines = if (wrapsRowText()) Int.MAX_VALUE else 2
                ExplicitTitle(row.title, row.isExplicit, style = MaterialTheme.typography.bodyLarge, color = titleColor,
                    maxLines = titleLines) { titleModifier, onEnd ->
                    WordWrapText(row.title, titleModifier, style = MaterialTheme.typography.bodyLarge, color = titleColor,
                        maxLines = titleLines, onLastLineEnd = onEnd)
                }
                WordWrapText(row.subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = if (block != null) titleColor else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
