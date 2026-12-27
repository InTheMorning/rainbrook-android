package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.station.StationErrorSaver
import uniffi.musicindex_ffi.stationErrorText
import uniffi.musicindex_ffi.StationError
import java.net.URI
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.search.shownNote
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

@Composable
fun LiveRoot(model: StationsModel, listState: LazyListState, onStation: (StationRow) -> Unit,
    onEditor: (String?) -> Unit, onDeleted: (StationDeletion) -> Unit,
    live: LiveModel, library: LibraryContent, onPlay: (LiveTabRow) -> Unit, onPage: (Page) -> Unit,
    stationPlays: Boolean = false) {
    val stations by model.views.collectAsState()
    val view by live.views.collectAsState()
    var error by rememberSaveable(stateSaver = StationErrorSaver) { mutableStateOf<StationError?>(null) }
    LaunchedEffect(model, live) {
        library.awaitLoaded()
        val content = library.views.value
        live.open(content.followedFeeds)
    }
    DisposableEffect(model, live) {
        onDispose { live.hide() }
    }
    StationListWhileVisible(model, view.segment)
    val segment = if (view.segment == LiveSegment.MUSIC) view.music else view.podcasts
    val earlyRows = if (view.segment == LiveSegment.MY_STATIONS) {
        remember(stations.rows, view.liveNow, view.startingSoon, view.recentlyLive) {
            stations.rows.filter { it.kind is StationKind.Feed }.map { station ->
                earlyCoverRow(station.id) { station.rowCover() }
            } + liveEarlyRows(R.string.live_now, view.liveNow) +
                liveEarlyRows(R.string.live_starting_soon, view.startingSoon) +
                liveEarlyRows(R.string.live_recently_live, view.recentlyLive)
        }
    } else {
        remember(segment.liveNow, segment.startingSoon) {
            liveEarlyRows(R.string.live_now, segment.liveNow) +
                liveEarlyRows(R.string.live_starting_soon, segment.startingSoon)
        }
    }
    val scrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    Column(Modifier.fillMaxSize()) {
        RootBar(Destination.Live, scrolled)
        Tray(view.segments, view.segment, label = { segment ->
            stringResource(when (segment) {
                LiveSegment.MY_STATIONS -> R.string.live_my_stations
                LiveSegment.MUSIC -> R.string.live_music
                LiveSegment.PODCASTS -> R.string.live_podcasts
            })
        }, onSelect = live::select, modifier = Modifier.padding(horizontal = 16.dp))
        EarlyCovers(listState, earlyRows)
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            if (view.segment == LiveSegment.MY_STATIONS) {
                item { Text(stringResource(R.string.stations), Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
                items(stations.rows, key = { it.id }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    val selected = item.id == stations.selected
                    val nowPlaying = stringResource(R.string.now_playing)
                    val feed = item.kind as? StationKind.Feed
                    ListItem(
                        supportingContent = {
                            when (val state = item.state) {
                                StationState.OffAir -> Text(stringResource(R.string.off_air))
                                is StationState.Failed -> Text(state.text)
                                else -> if (item.kind == StationKind.Typed) {
                                    Text(runCatching { URI(item.stream.orEmpty()).host }.getOrNull().orEmpty())
                                }
                            }
                        },
                        leadingContent = if (feed != null) ({
                            TrackArtwork(item.rowCover(),
                                CoverUse.Page, size = 48.dp)
                        }) else null,
                        trailingContent = {
                            Row {
                                RadioButton(selected = selected, onClick = null)
                                Box {
                                    AccentIconButton(onClick = { menu = true }) {
                                        Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, item.name))
                                    }
                                    StationMenu(item, menu, onDismiss = { menu = false }, onEdit = { onEditor(item.id) },
                                        onDelete = {
                                            model.send(StationEvent.Delete(item.id), onError = { error = it }) { result ->
                                                result.deletion?.let(onDeleted)
                                            }
                                        })
                                }
                            }
                        },
                        modifier = Modifier.selectable(selected = selected, enabled = item.canPlay,
                            role = Role.RadioButton, onClick = { onStation(item) })
                            // The selected station of the player reads "Now playing", as a track row does.
                            .semantics { if (selected && stationPlays) stateDescription = nowPlaying },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.showsLiveDot) {
                                val liveLabel = stringResource(R.string.live_now)
                                LiveDot(Modifier.padding(top = 6.dp).semantics { contentDescription = liveLabel })
                            }
                            Text(item.name)
                        }
                    }
                }
                item { AddStationRow { onEditor(null) } }
                liveStatus(view.filter, view.state, live::retry)
                liveRows(R.string.live_now, view.liveNow, false, live, model, onPlay, onPage)
                liveRows(R.string.live_starting_soon, view.startingSoon, false, live, model, onPlay, onPage)
                liveRows(R.string.live_recently_live, view.recentlyLive, false, live, model, onPlay, onPage)
            } else {
                liveStatus(segment.filter, segment.state, live::retry)
                // musicindex ADR 0140 R-LIVETAB-1 item 4: a node with no podcasts gives the note in place of the rows.
                segment.note?.let { note -> item(key = "note") {
                    Text(note, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                liveRows(R.string.live_now, segment.liveNow, true, live, model, onPlay, onPage)
                liveRows(R.string.live_starting_soon, segment.startingSoon, true, live, model, onPlay, onPage)
                if (segment.note == null && segment.liveNow.isEmpty() && segment.startingSoon.isEmpty() &&
                    (segment.state == ListState.Idle || segment.state is ListState.Failed)) item {
                    Text(stringResource(R.string.live_empty), Modifier.padding(16.dp))
                }
            }
            error?.let { code -> item {
                Text(stationErrorText(code, stringResource(R.string.language_tag)), Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error)
            } }
        }
    }
}

@Composable
internal fun StationListWhileVisible(model: StationsModel, segment: LiveSegment) {
    if (segment == LiveSegment.MY_STATIONS) {
        LifecycleStartEffect(model) {
            model.open()
            onStopOrDispose { model.leave() }
        }
    }
}

/** The iPhone LiveItemLabel: cover, title, feed title, then the live dot or the start date, and a play icon. */
@Composable
private fun LiveItemLabel(row: LiveTabRow, modifier: Modifier, onClick: () -> Unit) {
    val playLabel = stringResource(R.string.action_play)
    Row(modifier.clickable(onClickLabel = if (row.canPlay) playLabel else null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        ListItem(
            modifier = Modifier.weight(1f),
            leadingContent = {
                TrackArtwork(row.rowCover(), CoverUse.Page, size = 48.dp,
                    shape = MaterialTheme.shapes.small) {
                    MarkPlaceholder(EntityColors.color(RowDotColor.FEED, isSystemInDarkTheme()))
                }
            },
            headlineContent = { ExplicitTitle(row.title, row.isExplicit) },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.feedTitle?.let { Text(it) }
                    if (row.showsLiveDot) Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LiveDot()
                        Text(stringResource(R.string.live_now), style = MaterialTheme.typography.bodySmall)
                    } else if (row.section == LiveTabSection.STARTING_SOON) row.scheduledStart?.let { start ->
                        Text(PageDates.dateTime(start, labelLocale()),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
        )
        if (row.canPlay) Icon(painterResource(R.drawable.play_arrow_fill1), null, Modifier.padding(end = 8.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LiveDot(modifier: Modifier = Modifier) {
    val color = EntityColors.live(isSystemInDarkTheme())
    Canvas(modifier.size(EntityColors.dotSize.dp)) { drawCircle(color) }
}

private fun LazyListScope.liveHeading(title: Int) {
    item(key = "heading:$title") {
        Text(stringResource(title), Modifier.padding(16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
    }
}

private fun LazyListScope.liveStatus(filter: FilterState, state: ListState, retry: () -> Unit) {
    filter.shownNote()?.let { note -> item { Text(note, Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    item { BrowseListEnd(state, retry) }
}

private fun StationRow.rowCover(): Cover? {
    val feed = kind as? StationKind.Feed ?: return null
    return imageUrl?.let { Cover(it, keyCoverSource(feed.feedGuid)) }
}

private fun LiveTabRow.rowCover() = imageUrl?.let { Cover(it, keyCoverSource(feedGuid)) }

private fun liveRowKey(title: Int, row: LiveTabRow) = "live:$title:${row.feedGuid}:${row.id}"

private fun liveEarlyRows(title: Int, rows: List<LiveTabRow>) = rows.map { row ->
    earlyCoverRow(liveRowKey(title, row)) {
        if (row.section == LiveTabSection.RECENTLY_LIVE) row.imageUrl?.let { Cover(it, CoverSource.Index) }
        else row.rowCover()
    }
}

private fun LazyListScope.liveRows(title: Int, rows: List<LiveTabRow>, showsAdd: Boolean,
    live: LiveModel, stations: StationsModel, onPlay: (LiveTabRow) -> Unit, onPage: (Page) -> Unit) {
    if (rows.isEmpty()) return
    liveHeading(title)
    items(rows, key = { liveRowKey(title, it) }) { row ->
        var error by remember(row.id) { mutableStateOf<StationError?>(null) }
        var adding by remember(row.id) { mutableStateOf(false) }
        Column {
            if (row.section == LiveTabSection.RECENTLY_LIVE) {
                RecentFeedRowContent(row.feedGuid, row.title, row.feedTitle, false, row.imageUrl, onPage, isExplicit = row.isExplicit)
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                // The iPhone LiveStationAddRow: the label plays the row, and Add is at the end of the same line.
                LiveItemLabel(row, Modifier.weight(1f)) {
                    if (row.canPlay) onPlay(row) else onPage(if (row.group == MediumGroup.PODCAST) Page.Podcast(row.feedGuid, null, row.feedTitle ?: row.title)
                        else Page.Release(row.feedGuid, row.feedTitle ?: row.title))
                }
                val addName = stringResource(R.string.live_add_named, row.title)
                if (showsAdd) TextButton(enabled = !row.added && !adding,
                    modifier = Modifier.padding(end = 8.dp).widthIn(min = 88.dp)
                        .semantics { if (!row.added) contentDescription = addName }, onClick = {
                    adding = true
                    error = null
                    live.add(row, stations, onError = { error = it }) { adding = false }
                }) {
                    // Add has the name with the row title, so TalkBack does not read the text "Add" a second time.
                    Text(stringResource(if (row.added) R.string.live_added else R.string.live_add),
                        if (row.added) Modifier else Modifier.clearAndSetSemantics {})
                }
            }
            error?.let { Text(stationErrorText(it, stringResource(R.string.language_tag)), Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** The menu of a station. A station of a feed has the report as its last item (musicindex ADR 0164 R-EXPLICIT-6). */
@Composable
internal fun StationMenu(item: StationRow, expanded: Boolean, onDismiss: () -> Unit, onEdit: () -> Unit,
    onDelete: () -> Unit) {
    val report = LocalReportContent.current
    val subject = item.reportSubject()
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (item.kind == StationKind.Typed) DropdownMenuItem(
            text = { Text(stringResource(R.string.edit_station_action)) }, onClick = { onDismiss(); onEdit() })
        DropdownMenuItem(text = { Text(stringResource(R.string.delete_station)) },
            onClick = { onDismiss(); onDelete() })
        if (subject != null) DropdownMenuItem(
            text = { Text(reportLabel(stringResource(R.string.language_tag))) },
            onClick = { onDismiss(); report(subject) })
    }
}

/** A row that does an action has the accent color (ADR 0012 R-LOOK-2 item 3). */
@Composable
internal fun AddStationRow(onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    ListItem(leadingContent = { Icon(painterResource(R.drawable.add_default), null, tint = accent) },
        modifier = Modifier.clickable(onClick = onClick)) { Text(stringResource(R.string.add_station), color = accent) }
}
