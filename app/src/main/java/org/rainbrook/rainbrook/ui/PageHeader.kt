package org.rainbrook.rainbrook.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.LibraryItemState
import org.rainbrook.rainbrook.page.pageBarTitle
import org.rainbrook.rainbrook.player.PlayButtonAction
import org.rainbrook.rainbrook.player.PlaybackCenter
import uniffi.musicindex_ffi.*

/** True for the actions of a header with a glow. Their buttons then have a tint plate (musicindex ADR 0131 R-ACT-14 item 1). */
private val LocalHeaderGlow = compositionLocalOf { false }

/** The height of the top bar below the status bar. */
internal val PAGE_BAR_HEIGHT = 64.dp

/** The glow needs a cover, and the blur needs API 31. */
internal fun hasHeaderGlow(cover: Cover?, sdk: Int = Build.VERSION.SDK_INT): Boolean =
    cover != null && sdk >= Build.VERSION_CODES.S

/**
 * A release, artist or playlist page (musicindex ADR 0166): the top bar over a list. The first list item is the
 * header with the glow of the cover. The bar shows the title only after the header title goes under the bar
 * (R-PAGEHEADER-1 item 2). [menu] gives the items of ⋯, or `null` for a page with no ⋯.
 */
@Composable
internal fun PageScaffold(
    title: String?,
    cover: Cover?,
    onBack: () -> Unit,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)?,
    header: @Composable (titlePlaced: (LayoutCoordinates) -> Unit) -> Unit,
    list: LazyListState = rememberLazyListState(),
    selectionAction: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    earlyRows: List<EarlyRow> = emptyList(),
    information: InformationSheet? = null,
    beforeInformation: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    var informationOpen by rememberSaveable { mutableStateOf(false) }
    val openTarget = LocalInformationTarget.current
    var bottomHeight by remember { mutableIntStateOf(0) }
    val bottomPadding = with(androidx.compose.ui.platform.LocalDensity.current) { bottomHeight.toDp() }
    val dark = isSystemInDarkTheme()
    val background = MaterialTheme.colorScheme.background
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var titleBottom by remember { mutableIntStateOf(Int.MAX_VALUE) }
    var barHeight by remember { mutableIntStateOf(0) }
    val barTitle by remember(title) { derivedStateOf {
        pageBarTitle(title, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, titleBottom - barHeight)
    } }
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    val titlePlaced: (LayoutCoordinates) -> Unit = { placed ->
        root?.takeIf { it.isAttached }?.let { titleBottom = (it.localPositionOf(placed, Offset.Zero).y + placed.size.height).toInt() }
    }
    Box(Modifier.fillMaxSize().background(background)) {
        EarlyCovers(list, earlyRows)
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = bottomPadding)) {
            item(key = "page-header") {
                Box(Modifier.onGloballyPositioned { root = it }) {
                    HeaderGlow(cover, dark, Modifier.matchParentSize())
                    Column {
                        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                        Spacer(Modifier.height(PAGE_BAR_HEIGHT))
                        CompositionLocalProvider(LocalHeaderGlow provides hasHeaderGlow(cover)) {
                            header(titlePlaced)
                        }
                    }
                }
            }
            content()
        }
        PageBar(barTitle, onBack, Modifier.onGloballyPositioned { barHeight = it.size.height },
            containerColor = if (scrolled) background else Color.Transparent, actions = {
                if (selectionAction != null) selectionAction() else {
                    beforeInformation?.invoke()
                    information?.let {
                        AccentIconButton(onClick = { informationOpen = true }) {
                            Icon(painterResource(R.drawable.info_default), it.title)
                        }
                    }
                    menu?.let { PageMoreButton(it) }
                }
            })
        Box(Modifier.align(Alignment.BottomCenter).onGloballyPositioned { bottomHeight = it.size.height }) { bottomBar?.invoke() }
    }
    if (informationOpen && information != null) {
        TextSheet(information.title, R.string.done, onClose = { informationOpen = false }) {
            InformationContent(information) {
                informationOpen = false
                openTarget(it)
            }
        }
    }
}

/** ⋯ of the top bar (R-PAGEHEADER-1 item 3). */
@Composable
private fun PageMoreButton(items: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AccentIconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) { items { expanded = false } }
    }
}

internal fun PageMenuItem.menuGlyph(following: Boolean = false): Int? = when (this) {
    PageMenuItem.PLAY_NEXT -> TrackRowAction.PLAY_NEXT.glyph().drawable
    PageMenuItem.ADD_TO_QUEUE -> TrackRowAction.ADD_TO_QUEUE.glyph().drawable
    PageMenuItem.ADD_TO_LIBRARY -> TrackRowAction.ADD_TO_LIBRARY.glyph().drawable
    PageMenuItem.DOWNLOAD -> TrackRowAction.DOWNLOAD.glyph().drawable
    PageMenuItem.STOP_DOWNLOADS -> R.drawable.stop_fill1
    PageMenuItem.REMOVE_DOWNLOADS -> TrackRowAction.REMOVE_DOWNLOAD.glyph().drawable
    PageMenuItem.ADD_TO_PLAYLIST -> TrackRowAction.ADD_TO_PLAYLIST.glyph().drawable
    PageMenuItem.AUTO_BOOST -> R.drawable.bolt_default
    PageMenuItem.SUPPORT_LINKS -> R.drawable.link_default
    PageMenuItem.SELECT -> R.drawable.check_circle_default
    PageMenuItem.REVERSE_ORDER -> R.drawable.swap_vert_default
    PageMenuItem.FOLLOW -> if (following) R.drawable.check_default else R.drawable.add_default
    // Only a public release page has this item, so it has the symbol of a public item (ADR 0154 R-SLIDEICON-1).
    PageMenuItem.REMOVE_FROM_LIBRARY -> Removal.LIBRARY.drawable()
    PageMenuItem.REPORT -> TrackRowAction.REPORT.glyph().drawable
    PageMenuItem.SHARE -> null
}

/**
 * The items of ⋯ that the crate gives for a page (R-PAGEHEADER-1 item 3). [onUpNext] and [onPlaylist] act on all
 * tracks of the page. Support links opens a second menu with the links. Download shows only with [onDownload].
 * Reverse order shows only with [reverse] and [onReverse]. The crate gives its word, its name and its state.
 */
@Composable
internal fun ColumnScope.PageMenuItems(items: List<PageMenuItem>, close: () -> Unit, onUpNext: (UpNextPlace) -> Unit,
    onPlaylist: () -> Unit, links: List<RelaySupportLink> = emptyList(), onDownload: (() -> Unit)? = null,
    onAutoBoost: (() -> Unit)? = null, autoBoostLabel: String = stringResource(R.string.auto_boost), onSelect: (() -> Unit)? = null,
    reverse: PageReverseItem? = null, onReverse: (() -> Unit)? = null,
    downloadWord: String? = null, removeDownloadsWord: String? = null, onRemoveDownloads: (() -> Unit)? = null,
    stopDownloadsWord: String? = null, onStopDownloads: (() -> Unit)? = null,
    onAddToLibrary: (() -> Unit)? = null, onRemoveFromLibrary: (() -> Unit)? = null,
    follow: Follow? = null, library: LibraryContent? = null, report: ReportSubject? = null) {
    val reportContent = LocalReportContent.current
    val language = stringResource(R.string.language_tag)
    var showLinks by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    if (showLinks) {
        links.forEach { link ->
            DropdownMenuItem(text = { Text(link.shownText) }, onClick = { close(); uriHandler.openUri(link.url) })
        }
        return
    }
    items.forEach { item ->
        val glyph = item.menuGlyph() ?: return@forEach
        val leadingIcon: @Composable () -> Unit = { Icon(painterResource(glyph), null) }
        when (item) {
            PageMenuItem.REPORT -> if (report != null) DropdownMenuItem(text = { Text(reportLabel(language)) },
                leadingIcon = leadingIcon,
                onClick = { close(); reportContent(report) })
            PageMenuItem.SELECT -> if (onSelect != null) DropdownMenuItem(text = { Text(stringResource(R.string.select)) },
                leadingIcon = leadingIcon,
                onClick = { close(); onSelect() })
            // musicindex ADR 0054 R-LIST-14: the text "Reverse", a check in the reversed order, the pressed state and
            // the accessible name.
            PageMenuItem.REVERSE_ORDER -> if (reverse != null && onReverse != null) {
                DropdownMenuItem(text = { Text(reverse.title, Modifier.clearAndSetSemantics {}) },
                    leadingIcon = leadingIcon,
                    trailingIcon = if (reverse.isOn) { { Icon(painterResource(R.drawable.check_default), null) } } else null,
                    modifier = Modifier.semantics {
                        contentDescription = reverse.accessibleName
                        role = Role.Checkbox
                        toggleableState = ToggleableState(reverse.isOn)
                    },
                    onClick = { close(); onReverse() })
            }
            PageMenuItem.PLAY_NEXT -> DropdownMenuItem(text = { Text(stringResource(R.string.play_next)) },
                leadingIcon = leadingIcon,
                onClick = { close(); onUpNext(UpNextPlace.NEXT) })
            PageMenuItem.ADD_TO_QUEUE -> DropdownMenuItem(text = { Text(stringResource(R.string.add_to_queue)) },
                leadingIcon = leadingIcon,
                onClick = { close(); onUpNext(UpNextPlace.END) })
            PageMenuItem.AUTO_BOOST -> if (onAutoBoost != null) DropdownMenuItem(text = { Text(autoBoostLabel) },
                leadingIcon = leadingIcon,
                onClick = { close(); onAutoBoost() })
            PageMenuItem.DOWNLOAD -> if (onDownload != null) DropdownMenuItem(
                text = { Text(downloadWord ?: stringResource(R.string.download)) },
                leadingIcon = leadingIcon,
                onClick = { close(); onDownload() })
            PageMenuItem.REMOVE_DOWNLOADS -> if (onRemoveDownloads != null && removeDownloadsWord != null) DropdownMenuItem(
                text = { Text(removeDownloadsWord) }, leadingIcon = leadingIcon, onClick = { close(); onRemoveDownloads() })
            PageMenuItem.STOP_DOWNLOADS -> if (onStopDownloads != null && stopDownloadsWord != null) DropdownMenuItem(
                text = { Text(stopDownloadsWord) }, leadingIcon = leadingIcon, onClick = { close(); onStopDownloads() })
            PageMenuItem.ADD_TO_LIBRARY -> if (onAddToLibrary != null) DropdownMenuItem(
                text = { Text(stringResource(R.string.library_add)) }, leadingIcon = leadingIcon,
                onClick = { close(); onAddToLibrary() })
            PageMenuItem.REMOVE_FROM_LIBRARY -> if (onRemoveFromLibrary != null) DropdownMenuItem(
                text = { Text(stringResource(R.string.library_remove)) }, leadingIcon = leadingIcon,
                onClick = { close(); onRemoveFromLibrary() })
            PageMenuItem.ADD_TO_PLAYLIST -> {
                DropdownMenuItem(text = { Text(stringResource(R.string.add_to_playlist)) },
                    leadingIcon = leadingIcon,
                    onClick = { close(); onPlaylist() })
            }
            PageMenuItem.FOLLOW -> if (follow != null && library != null) ReleaseFollowMenuItem(follow, library, close)
            PageMenuItem.SUPPORT_LINKS -> if (links.isNotEmpty()) DropdownMenuItem(
                text = { Text(stringResource(R.string.support_links)) },
                leadingIcon = leadingIcon,
                onClick = { showLinks = true })
            PageMenuItem.SHARE -> Unit
        }
    }
}

@Composable
internal fun ReleaseFollowMenuItem(follow: Follow, library: LibraryContent, close: () -> Unit) {
    val selected by remember(library, follow) { library.isFollowed(follow) }.collectAsState(false)
    val glyph = requireNotNull(PageMenuItem.FOLLOW.menuGlyph(selected))
    DropdownMenuItem(
        text = { Text(pageFollowWord(selected, stringResource(R.string.language_tag))) },
        leadingIcon = { Icon(painterResource(glyph), null) },
        onClick = {
            close()
            if (selected) library.unfollow(follow) else library.follow(follow)
        },
    )
}

/**
 * The header of a page (R-PAGEHEADER-2): the artwork, the title, the credit line, the metadata line, the action row
 * and the description. Each part with no value shows nothing.
 */
@Composable
internal fun PageHeaderContent(
    titlePlaced: (LayoutCoordinates) -> Unit,
    artwork: (@Composable () -> Unit)?,
    title: String,
    credit: String? = null,
    onCredit: (() -> Unit)? = null,
    creditState: uniffi.musicindex_ffi.LinkState? = null,
    metadata: String? = null,
    play: PagePlay,
    onPlay: (PlayButtonAction) -> Unit,
    onShuffle: (() -> Unit)?,
    right: (@Composable () -> Unit)? = null,
    playLabel: String? = null,
    description: String? = null,
    below: @Composable () -> Unit = {},
    isExplicit: Boolean = false,
) {
    val dark = isSystemInDarkTheme()
    val muted = SuiteColors.value("text-muted", dark)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (artwork != null) {
            artwork()
            Spacer(Modifier.height(16.dp))
        }
        ExplicitTitle(title, isExplicit, Modifier.onGloballyPositioned(titlePlaced).padding(horizontal = 16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, color = SuiteColors.value("text", dark))
        credit?.let { text ->
            val stateLabel = creditStateLabel(creditState, stringResource(R.string.language_tag))
            Text(buildAnnotatedString {
                append(text)
                stateLabel?.let { label ->
                    withStyle(SpanStyle(MaterialTheme.colorScheme.onSurfaceVariant)) { append(" · $label") }
                }
            }, Modifier.padding(horizontal = 16.dp).then(if (onCredit != null)
                Modifier.heightIn(min = 48.dp).clickable(onClick = onCredit).wrapContentHeight(Alignment.CenterVertically)
                else Modifier.padding(top = 4.dp)),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center)
        }
        metadata?.let { text ->
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium,
                color = muted, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(12.dp))
        PageActionRow(play, playLabel, onPlay, onShuffle, right)
        below()
        description?.let { PageDescription(it, title, muted) }
    }
}

@Composable
internal fun PlayButtonAction.label(): String = stringResource(when (this) {
    PlayButtonAction.PLAY -> R.string.action_play
    PlayButtonAction.PLAY_NEXT -> R.string.play_next
    PlayButtonAction.ADD_TO_QUEUE -> R.string.add_to_queue
})

private fun PlayButtonAction.glyph(): Int = when (this) {
    PlayButtonAction.PLAY -> R.drawable.play_arrow_fill1
    PlayButtonAction.PLAY_NEXT -> requireNotNull(PageMenuItem.PLAY_NEXT.menuGlyph())
    PlayButtonAction.ADD_TO_QUEUE -> requireNotNull(PageMenuItem.ADD_TO_QUEUE.menuGlyph())
}

/**
 * The action row (musicindex ADR 0166 R-PAGEHEADER-3): Shuffle at the left, the large Play button in the center and one
 * circular button at the right. The two sides have equal width, of 48 dp or more, so Play stays in the center. A page that
 * cannot play shows Play and Shuffle as not available (item 4). A curator page has only [right], in the center
 * (item 5). [playLabel] is the text of "Play N Singles". That button has no menu, and the setting **Play button** does
 * not change it (musicindex ADR 0169 R-SINGLES-6).
 */
@Composable
internal fun PageActionRow(play: PagePlay, playLabel: String?, onPlay: (PlayButtonAction) -> Unit,
    onShuffle: (() -> Unit)?, right: (@Composable () -> Unit)?) {
    if (play == PagePlay.NONE && right == null) return
    val enabled = play == PagePlay.AVAILABLE
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val centerWidth = (maxWidth - 96.dp).coerceAtLeast(0.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (play != PagePlay.NONE) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (onShuffle != null) CircleButton(
                    R.drawable.shuffle_default, stringResource(R.string.shuffle), enabled, onShuffle)
            }
            if (play != PagePlay.NONE) {
                val modifier = Modifier.widthIn(max = centerWidth).sizeIn(minWidth = 132.dp, minHeight = 48.dp)
                PagePlayButton(playLabel, enabled, modifier, onPlay)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { right?.invoke() }
        }
    }
}

@Composable
private fun PagePlayButton(playLabel: String?, enabled: Boolean, modifier: Modifier, onPlay: (PlayButtonAction) -> Unit) {
    val selected by PlaybackCenter.playButtonAction.collectAsState()
    val action = if (playLabel == null) selected else PlayButtonAction.PLAY
    val label = playLabel ?: action.label()
    val actions = if (enabled && playLabel == null) PlayButtonAction.entries.map { it to it.label() } else emptyList()
    var expanded by remember(enabled, playLabel) { mutableStateOf(false) }
    val more = stringResource(R.string.more)
    val menuActions = if (actions.isEmpty()) Modifier else Modifier.semantics {
        customActions = actions.map { (choice, text) -> CustomAccessibilityAction(text) { onPlay(choice); true } }
    }
    val colors = ButtonDefaults.buttonColors()
    Box {
        Surface(
            modifier = modifier.clip(ButtonDefaults.shape).combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = more.takeIf { actions.isNotEmpty() },
                onLongClick = if (actions.isEmpty()) null else { { expanded = true } },
                onClick = { onPlay(action) },
            ).then(menuActions),
            shape = ButtonDefaults.shape,
            color = if (enabled) colors.containerColor else colors.disabledContainerColor,
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
        ) {
            Row(Modifier.padding(ButtonDefaults.ContentPadding), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(action.glyph()), null)
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (actions.isNotEmpty()) DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { (choice, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    leadingIcon = { Icon(painterResource(choice.glyph()), null) },
                    onClick = { expanded = false; onPlay(choice) },
                )
            }
        }
    }
}

@Composable
private fun headerIconButtonColors(): IconButtonColors {
    val colors = IconButtonDefaults.filledTonalIconButtonColors()
    if (!LocalHeaderGlow.current) return colors
    return colors.copy(containerColor = TintedButtonLook.fill(
        dark = isSystemInDarkTheme(),
        pressed = false,
        plate = true,
        below = MaterialTheme.colorScheme.background,
    ))
}

/** A circular button with an icon and no text. Its word is the accessibility label (R-PAGEHEADER-3 item 2). */
@Composable
internal fun CircleButton(icon: Int, label: String, enabled: Boolean = true, onClick: () -> Unit,
    toggled: Boolean? = null, state: String? = null) {
    FilledTonalIconButton(onClick = onClick, enabled = enabled, colors = headerIconButtonColors(),
        modifier = Modifier.size(48.dp).semantics {
            contentDescription = label
            toggled?.let { toggleableState = ToggleableState(it) }
            state?.let { stateDescription = it }
        }) {
        Icon(painterResource(icon), null)
    }
}

/** Shows the text of the state icon of a public release page in the pill (musicindex ADR 0174 R-NOTICE-8 item 5). */
internal val LocalReleaseStateNotice = compositionLocalOf<(ReleaseStateText) -> Unit> { {} }

/**
 * The state icon of a public release page (musicindex ADR 0126 R-LIBRARY-7). It changes nothing and opens no menu. A tap
 * shows the text of the state. [menu] has the items that ⋯ of the page shows. It has no round button shape, because a
 * plus in a round button looks like an action (ADR 0126 open point 5).
 */
@Composable
internal fun ReleaseStatusIcon(state: LibraryItemState, trackCount: UInt, menu: List<PageMenuItem>, adding: Boolean = false) {
    if (adding) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp).loadingLabel(), strokeWidth = 2.dp)
        }
        return
    }
    val label = libraryStateLabel(state)
    val language = stringResource(R.string.language_tag)
    val show = LocalReleaseStateNotice.current
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clip(CircleShape)
            .clickable { show(releaseStateText(state, trackCount, menu, MoreSign.VERTICAL, language)) }
            .semantics { contentDescription = label }.testTag("release-state-icon"))
        ReleaseStateContent(state, stopMark = false)
    }
}

/**
 * The symbol of a release state, with the count below it. It has no effect on the size of its parent, so the action row
 * has one height in each state (musicindex ADR 0166 R-PAGEHEADER-3 item 4).
 */
@Composable
private fun ReleaseStateContent(state: LibraryItemState, stopMark: Boolean, modifier: Modifier = Modifier) {
    // The place is on the button and not in it, so the circle does not clip a wide count or a large text.
    Column(modifier.wrapContentSize(unbounded = true), horizontalAlignment = Alignment.CenterHorizontally) {
        LibraryStateSymbol(state, Modifier.size(24.dp), stopMark)
        LibraryPartlyCount(state)
    }
}

/** The state of [item], which follows each change of the Library and of the downloads. */
@Composable
internal fun releaseItemState(item: LibraryItem, library: LibraryContent): LibraryItemState {
    library.downloads?.revision?.collectAsState()?.value
    library.views.collectAsState().value
    return library.itemState(item)
}

/**
 * The right button of a private release page: the symbol of the Library state in a circular button with the taps of
 * musicindex ADR 0126 R-LIBRARY-2. Its accessibility label is the label of that state (R-LIBRARY-3).
 */
@Composable
internal fun ReleaseStateButton(item: LibraryItem, library: LibraryContent, remove: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val state = releaseItemState(item, library)
    ReleaseStateControl(state, enabled = true, onClick = {
        org.rainbrook.rainbrook.library.performLibraryItemTap(uniffi.musicindex_ffi.libraryItemTap(state), {}, { expanded = true },
            { library.stopDownload(item) }, { library.downloadStored(item) })
    }) {
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DownloadMenuItems(item) { expanded = false }
            LibraryRemoveMenuItem(item) {
                expanded = false
                remove()
            }
        }
    }
}

@Composable
internal fun ReleaseStateControl(
    state: LibraryItemState,
    enabled: Boolean,
    onClick: () -> Unit,
    menu: @Composable () -> Unit = {},
) {
    val label = libraryStateLabel(state)
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        FilledTonalIconButton(onClick = onClick, enabled = enabled, colors = headerIconButtonColors(),
            modifier = Modifier.fillMaxSize().semantics { contentDescription = label }) {}
        ReleaseStateContent(state, stopMark = true, Modifier.alpha(if (enabled) 1f else .38f))
        menu()
    }
}

/** The right button of an artist page and a public playlist page (R-PAGEHEADER-3). */
@Composable
internal fun FollowCircleButton(follow: Follow, library: LibraryContent) {
    val selected by remember(library, follow) { library.isFollowed(follow) }.collectAsState(false)
    CircleButton(if (selected) R.drawable.check_default else R.drawable.add_default,
        stringResource(R.string.follow), toggled = selected,
        state = stringResource(if (selected) R.string.followed else R.string.not_followed),
        onClick = { if (selected) library.unfollow(follow) else library.follow(follow) })
}

/**
 * The description (R-PAGEHEADER-6): two lines, with MORE when the text is longer. A tap opens a sheet with the full
 * text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageDescription(text: String, title: String, color: Color) {
    var overflows by remember(text) { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(false) }
    val more = stringResource(R.string.description_more)
    Row(Modifier.fillMaxWidth().padding(top = 16.dp).clickable(role = Role.Button, onClickLabel = more) { open = true }
        .padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 2,
            overflow = TextOverflow.Ellipsis, onTextLayout = { overflows = it.hasVisualOverflow })
        if (overflows) Text(more, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold, color = SuiteColors.value("text", isSystemInDarkTheme()))
    }
    if (open) TextSheet(title, R.string.close, onClose = { open = false }) {
        Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The text under the last row (R-PAGEHEADER-4 item 2): the date of a release, then the count and the total time. */
internal fun LazyListScope.pageFooter(date: String?, total: String?) {
    if (date == null && total == null) return
    item(key = "page-footer") {
        val muted = SuiteColors.value("text-muted", isSystemInDarkTheme())
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp)) {
            date?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted) }
            total?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted) }
        }
    }
}

/** The artwork of a page header, centered. An artist page has a circular image (R-PAGEHEADER-2 item 1.1). */
@Composable
internal fun PageHeaderArtwork(cover: Cover?, placeholder: Color, circle: Boolean = false) {
    PageHeaderArtwork(cover?.let { EntityCoverArt.Image(it) } ?: EntityCoverArt.Placeholder, placeholder, circle)
}

@Composable
internal fun PageHeaderArtwork(artwork: EntityCoverArt, placeholder: Color, circle: Boolean = false) {
    val edge = 200.dp
    EntityArtworkView(artwork, edge,
        shape = if (circle) CircleShape else artShape(edge),
        color = placeholder) {
        MarkPlaceholder(placeholder)
    }
}

@Composable
private fun HeaderGlow(cover: Cover?, dark: Boolean, modifier: Modifier) {
    val background = MaterialTheme.colorScheme.background
    // The glow has the height of the header and stays in it. The veil ends at the page background.
    BoxWithConstraints(modifier.clipToBounds()) {
        if (hasHeaderGlow(cover)) {
            TrackArtwork(cover, CoverUse.Page, side = 192, size = 700.dp, shape = RoundedCornerShape(0.dp), placeholder = {},
                modifier = Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(maxWidth + 160.dp, 700.dp)
                    .offset(x = (-80).dp, y = (-200).dp).blur(PageGlow.blur.dp).alpha(PageGlow.safeOpacity(dark)),
                colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(PageGlow.saturation) }))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to background.copy(alpha = PageGlow.veilTop(dark)),
            PageGlow.midStop to background.copy(alpha = PageGlow.veilMid(dark)),
            1f to background)))
    }
}
