package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.station.StationErrorSaver
import uniffi.musicindex_ffi.stationErrorText
import uniffi.musicindex_ffi.StationError
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.rainbrook.rainbrook.push.PushCenter
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.search.shownNote
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.live.showTitle
import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

/** The space above a card or a heading that follows another card. */
private val CARD_SPACE = 8.dp

/** The separator starts at the text of a row with a cover of 44 dp. */
private val COVER_SEPARATOR = CARD_INSET + 44.dp + 12.dp

@Composable
internal fun LiveRoot(model: StationsModel, listState: LazyListState, onStation: (StationRow) -> Unit,
    onEditor: (String?) -> Unit, onDeleted: (StationDeletion) -> Unit,
    live: LiveModel, library: LibraryContent, onPlay: (LiveTabRow) -> Unit, onPage: (Page) -> Unit,
    playingStation: String? = null, push: PushCenter? = null, onNotifications: () -> Unit = {}) {
    val stations by model.views.collectAsState()
    val view by live.views.collectAsState()
    val options by live.options.collectAsState()
    var error by rememberSaveable(stateSaver = StationErrorSaver) { mutableStateOf<StationError?>(null) }
    val content by library.views.collectAsState()
    var libraryLoaded by remember(library) { mutableStateOf(false) }
    LaunchedEffect(model, live) {
        library.awaitLoaded()
        libraryLoaded = true
        live.open(library.views.value.followedFeeds)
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
        }, onSelect = live::select, modifier = Modifier.padding(horizontal = 16.dp), shrinkLabels = true)
        EarlyCovers(listState, earlyRows)
        LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (view.segment == LiveSegment.MY_STATIONS) {
                item(key = "stations") { StationsHeader { onEditor(null) } }
                if (stations.rows.isEmpty()) item(key = "no-stations") {
                    CardRow() {
                        Text(stringResource(R.string.stations_empty),
                            Modifier.padding(horizontal = CARD_INSET, vertical = 14.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(stations.rows, key = { _, item -> item.id }) { index, item ->
                    CardRow(first = index == 0, last = index == stations.rows.lastIndex, separatorStart = COVER_SEPARATOR) {
                        StationListRow(item, playing = item.id == playingStation, onStation, onEdit = { onEditor(item.id) },
                            onDelete = {
                                model.send(StationEvent.Delete(item.id), onError = { error = it }) { result ->
                                    result.deletion?.let(onDeleted)
                                }
                            }, onPage = onPage)
                    }
                }
                if (options == NodeOptionsState.Known) {
                    view.filter.shownNote()?.let { note -> item { CardText(note, Modifier.padding(top = CARD_SPACE)) } }
                }
                // With no follow, no section can get a row, so one text replaces the sections, as on the iPhone.
                if (options != NodeOptionsState.Known) item(key = "options") {
                    NodeOptionsStatus(options, live::retry)
                } else if (libraryLoaded && content.follows.isEmpty()) item(key = "no-follows") {
                    CardText(stringResource(R.string.live_no_follows), Modifier.padding(top = CARD_SPACE),
                        MaterialTheme.colorScheme.onSurface)
                } else {
                    liveStatus(view.state, live::retry)
                    liveRows(R.string.live_now, view.liveNow, false, live, model, onPlay, onPage)
                    liveRows(R.string.live_starting_soon, view.startingSoon, false, live, model, onPlay, onPage)
                    liveRows(R.string.live_recently_live, view.recentlyLive, false, live, model, onPlay, onPage)
                }
            } else if (options != NodeOptionsState.Known) {
                item(key = "options") { NodeOptionsStatus(options, live::retry) }
            } else {
                liveSegmentItems(segment, live, model, onPlay, onPage, push, onNotifications)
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

@Composable
internal fun StationsHeader(onAdd: () -> Unit) {
    // The target is higher than the header text at a usual text size, so the glyph goes up to the center of the text.
    val textHeight = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() } + 16.dp
    val rise = ((48.dp - textHeight) / 2).coerceAtLeast(0.dp)
    CardHeader(stringResource(R.string.stations), action = {
        AccentIconButton(onAdd, Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.add_default), stringResource(R.string.add_station), Modifier.offset(y = -rise))
        }
    })
}

@Composable
internal fun StationListRow(item: StationRow, playing: Boolean, onStation: (StationRow) -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit, onPage: (Page) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val stateStyle = MaterialTheme.typography.bodyMedium
    val typed = item.kind == StationKind.Typed
    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable(enabled = item.canPlay, role = Role.Button, onClick = { onStation(item) })
            .heightIn(min = 56.dp).padding(start = CARD_INSET, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TrackArtwork(item.rowCover(), CoverUse.Page, size = 44.dp) {
                if (typed) {
                    Box(Modifier.fillMaxSize().background(colors.surfaceContainerHighest), Alignment.Center) {
                        Icon(painterResource(R.drawable.sensors_default), null, tint = colors.onSurfaceVariant)
                    }
                } else {
                    MarkPlaceholder(EntityColors.color(RowDotColor.FEED, isSystemInDarkTheme()))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (playing) Icon(painterResource(R.drawable.equalizer_default), null,
                        Modifier.size(14.dp), tint = colors.primary)
                    val nameColor = when {
                        playing -> colors.primary
                        item.rowState == StationRowState.OffAir -> colors.onSurfaceVariant
                        else -> colors.onSurface
                    }
                    Text(item.name, style = MaterialTheme.typography.bodyLarge, color = nameColor,
                        fontWeight = FontWeight.SemiBold)
                }
                if (playing) {
                    Text(stringResource(R.string.station_playing), style = stateStyle, color = colors.onSurfaceVariant)
                } else {
                    when (val state = item.rowState) {
                        StationRowState.LiveNow -> LiveNowLabel(style = stateStyle, color = colors.onSurfaceVariant,
                            mergeDescendants = false)
                        is StationRowState.Next -> {
                            val start = PageDates.startTime(state.startUnix, minuteClock(), labelLocale())
                            Text(stationNextText(start, stringResource(R.string.language_tag)),
                                style = stateStyle, color = colors.onSurfaceVariant)
                        }
                        StationRowState.Stream -> Text(stationStreamText(stringResource(R.string.language_tag)),
                            style = stateStyle, color = colors.onSurfaceVariant)
                        StationRowState.OffAir -> Text(stringResource(R.string.off_air),
                            style = stateStyle, color = colors.onSurfaceVariant)
                        null -> Unit
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { if (typed) onEdit() else menu = true }, Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, item.name),
                    Modifier.rotate(90f), tint = colors.onSurfaceVariant)
            }
            StationMenu(item, menu, onDismiss = { menu = false }, onPage = onPage, onDelete = onDelete)
        }
    }
}

@Composable
private fun LiveRowLayout(label: @Composable (Modifier) -> Unit, controls: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 310.dp || LocalDensity.current.fontScale >= 1.5f
        if (stacked) {
            Column(Modifier.fillMaxWidth().padding(end = 8.dp)) {
                label(Modifier.fillMaxWidth())
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) { controls() }
            }
        } else {
            Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                label(Modifier.weight(1f))
                controls()
            }
        }
    }
}

/** The glyph is only a drawing: a tap on the label plays the row. */
@Composable
private fun PlayGlyph() = Icon(painterResource(R.drawable.play_arrow_fill1), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun LiveItemLabel(row: LiveTabRow, cover: Cover?, modifier: Modifier, onClick: () -> Unit,
    startInset: Dp = CARD_INSET) {
    val playLabel = stringResource(R.string.action_play)
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.clickable(onClickLabel = if (row.canPlay) playLabel else null, onClick = onClick)
        .heightIn(min = 56.dp).padding(start = startInset, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TrackArtwork(cover, CoverUse.Page, size = 44.dp) {
            MarkPlaceholder(EntityColors.color(RowDotColor.FEED, isSystemInDarkTheme()))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ExplicitTitle(row.title, row.isExplicit)
            row.feedTitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = secondary) }
            if (row.showsLiveDot) LiveNowLabel()
            else if (row.section == LiveTabSection.STARTING_SOON) row.scheduledStart?.let { UpcomingStart(it) }
        }
        if (row.canPlay) PlayGlyph()
    }
}

@Composable
internal fun UpcomingStart(start: Long) {
    val text = startTimeText(PageDates.startTime(start, minuteClock(), labelLocale()), stringResource(R.string.language_tag))
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Medium)
}

@Composable
internal fun minuteClock(): Long {
    val now by produceState(System.currentTimeMillis() / 1000) {
        while (isActive) {
            val millis = System.currentTimeMillis()
            value = millis / 1000
            delay(60_000 - millis % 60_000)
        }
    }
    return now
}

@Composable
internal fun LiveNowLabel(style: TextStyle = MaterialTheme.typography.bodySmall, color: Color = Color.Unspecified,
    mergeDescendants: Boolean = true, label: String = stringResource(R.string.live_now)) {
    Row(Modifier.semantics(mergeDescendants = mergeDescendants) {}, horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        LiveDot()
        Text(label, style = style, color = color)
    }
}

@Composable
internal fun LiveDot(modifier: Modifier = Modifier) {
    val color = EntityColors.live(isSystemInDarkTheme())
    Canvas(modifier.size(EntityColors.dotSize.dp)) { drawCircle(color) }
}

private fun LazyListScope.liveSegmentItems(segment: LiveSegmentView, live: LiveModel, stations: StationsModel,
    onPlay: (LiveTabRow) -> Unit, onPage: (Page) -> Unit, push: PushCenter?,
    onNotifications: () -> Unit) {
    var hasItem = false
    fun nextSpace(): Dp {
        val space = if (hasItem) CARD_SPACE else 0.dp
        hasItem = true
        return space
    }
    segment.filter.shownNote()?.let { note ->
        val space = nextSpace()
        item { CardText(note, Modifier.padding(top = space)) }
    }
    if (segment.state == ListState.Loading || segment.state is ListState.Failed) {
        liveStatus(segment.state, live::retry, nextSpace())
    }
    // musicindex ADR 0140 R-LIVETAB-1 item 4: a node with no podcasts gives the note in place of the rows.
    segment.note?.let { note ->
        val space = nextSpace()
        item(key = "note") { CardText(note, Modifier.padding(top = space)) }
    }
    if (segment.liveNow.isNotEmpty()) {
        liveRows(R.string.live_now, segment.liveNow, true, live, stations, onPlay, onPage, nextSpace(), push, onNotifications)
    }
    if (segment.startingSoon.isNotEmpty()) {
        liveRows(R.string.live_starting_soon, segment.startingSoon, true, live, stations, onPlay, onPage, nextSpace(), push, onNotifications)
    }
    if (segment.note == null && segment.liveNow.isEmpty() && segment.startingSoon.isEmpty() &&
        (segment.state == ListState.Idle || segment.state is ListState.Failed)) {
        val space = nextSpace()
        item { CardText(stringResource(R.string.live_empty), Modifier.padding(top = space)) }
    }
}

private fun LazyListScope.liveStatus(state: ListState, retry: () -> Unit, topSpace: Dp = CARD_SPACE) {
    when (state) {
        ListState.Loading -> item { BrowseListEnd(state, retry) }
        is ListState.Failed -> item {
            CardRow(modifier = Modifier.padding(top = topSpace)) {
                Box(Modifier.padding(horizontal = 4.dp)) { ListFailure(state.text, retry) }
            }
        }
        else -> Unit
    }
}

private fun StationRow.rowCover(): Cover? {
    val feed = kind as? StationKind.Feed ?: return null
    return imageUrl?.let { Cover(it, keyCoverSource(feed.feedGuid)) }
}

internal fun LiveTabRow.rowCover() = imageUrl?.let {
    Cover(it, if (section == LiveTabSection.RECENTLY_LIVE) CoverSource.Index else keyCoverSource(feedGuid))
}

private fun liveRowKey(title: Int, row: LiveTabRow) = "live:$title:${row.feedGuid}:${row.id}"

private fun liveEarlyRows(title: Int, rows: List<LiveTabRow>) = rows.map { row ->
    earlyCoverRow(liveRowKey(title, row)) { row.rowCover() }
}

private fun LiveTabRow.page() =
    if (group == MediumGroup.PODCAST) Page.Podcast(feedGuid, null, showTitle) else Page.Release(feedGuid, showTitle)

/** The number of list items of the **Live** section of an artist page. */
internal fun List<LiveTabRow>.sectionSize() = if (isEmpty()) 0 else size + 1

private fun artistLiveKey(row: LiveTabRow) = "live:${row.section}:${row.feedGuid}:${row.id}"

internal fun artistLiveEarlyRows(rows: List<LiveTabRow>) = rows.map { row ->
    earlyCoverRow(artistLiveKey(row)) { row.rowCover() }
}

/**
 * The **Live** section of an artist page (Rainbrook ADR 0058 item 34). A row only plays, or opens its page. It has no
 * bell and no **Add**.
 */
internal fun LazyListScope.artistLiveSection(rows: List<LiveTabRow>, onPlay: (LiveTabRow) -> Unit, onPage: (Page) -> Unit) {
    if (rows.isEmpty()) return
    item(key = "section:live") { ReleaseSectionHeading(stringResource(R.string.destination_live)) }
    items(rows, key = ::artistLiveKey) { row ->
        LiveItemLabel(row, row.rowCover(), Modifier.fillMaxWidth().padding(end = 16.dp),
            if (row.canPlay) ({ onPlay(row) }) else ({ onPage(row.page()) }), startInset = 16.dp)
    }
}

private fun LazyListScope.liveRows(title: Int, rows: List<LiveTabRow>, showsAdd: Boolean,
    live: LiveModel, stations: StationsModel, onPlay: (LiveTabRow) -> Unit, onPage: (Page) -> Unit,
    topSpace: Dp = CARD_SPACE, push: PushCenter? = null, onNotifications: () -> Unit = {}) {
    if (rows.isEmpty()) return
    item(key = "heading:$title") { CardHeader(stringResource(title), Modifier.padding(top = topSpace)) }
    itemsIndexed(rows, key = { _, row -> liveRowKey(title, row) }) { index, row ->
        var error by remember(row.id) { mutableStateOf<StationError?>(null) }
        var adding by remember(row.id) { mutableStateOf(false) }
        CardRow(first = index == 0, last = index == rows.lastIndex, separatorStart = COVER_SEPARATOR) {
            val play = { onPlay(row) }
            val open = { onPage(row.page()) }
            val add: () -> Unit = {
                adding = true
                error = null
                live.add(row, stations, onError = { error = it }) { adding = false }
            }
            if (showsAdd && row.group == MediumGroup.PODCAST) {
                LivePodcastRow(row, adding, play, open, add, push, onNotifications)
            } else {
                LiveTabItemRow(row, showsAdd, adding, play, open, add, push, onNotifications)
            }
            error?.let { Text(stationErrorText(it, stringResource(R.string.language_tag)),
                Modifier.padding(horizontal = CARD_INSET).padding(bottom = 12.dp).politeLiveRegion(),
                color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
internal fun LiveTabItemRow(row: LiveTabRow, showsAdd: Boolean, adding: Boolean, onPlay: () -> Unit,
    onOpen: () -> Unit, onAdd: () -> Unit, push: PushCenter?, onNotifications: () -> Unit) {
    LiveRowLayout(label = { modifier ->
        LiveItemLabel(row, row.rowCover(), modifier, if (row.canPlay) onPlay else onOpen)
    }) {
        if (showsAdd) {
            if (push != null) {
                LiveFeedBell(push, row.feedGuid, row.group, row.showTitle, onNotifications)
            }
            val addName = stringResource(R.string.live_add_named, row.title)
            TextButton(enabled = !row.added && !adding, contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.semantics { if (!row.added) contentDescription = addName }, onClick = onAdd) {
                // Add has the name with the row title, so TalkBack does not read the text "Add" a second time.
                Text(stringResource(if (row.added) R.string.live_added else R.string.live_add),
                    if (row.added) Modifier else Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** The menu of a station. A station of a feed has the report as its last item (musicindex ADR 0164 R-EXPLICIT-6). */
@Composable
internal fun StationMenu(item: StationRow, expanded: Boolean, onDismiss: () -> Unit, onPage: (Page) -> Unit,
    onDelete: () -> Unit) {
    val feed = item.kind as? StationKind.Feed ?: return
    val report = LocalReportContent.current
    val subject = item.reportSubject()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.go_to_show)) },
            trailingIcon = { Icon(painterResource(R.drawable.chevron_right_default), null) },
            onClick = {
                onDismiss()
                onPage(if (feed.group == MediumGroup.PODCAST) Page.Podcast(feed.feedGuid, null, item.name)
                    else Page.Release(feed.feedGuid, item.name))
            })
        HorizontalDivider()
        DropdownMenuItem(text = { Text(stringResource(R.string.delete_station), color = MaterialTheme.colorScheme.error) },
            onClick = {
                onDismiss()
                onDelete()
            })
        if (subject != null) {
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(reportLabel(stringResource(R.string.language_tag))) },
                onClick = {
                    onDismiss()
                    report(subject)
                })
        }
    }
}
