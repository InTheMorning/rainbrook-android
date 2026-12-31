package org.rainbrook.rainbrook.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import org.rainbrook.rainbrook.navigation.Destination
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.staticCompositionLocalOf
import org.rainbrook.rainbrook.library.ListSelectionsStore
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.search.shownNote
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.AllSection
import org.rainbrook.rainbrook.search.SearchModel
import org.rainbrook.rainbrook.search.allSections
import org.rainbrook.rainbrook.search.fieldPanelRows
import org.rainbrook.rainbrook.search.isShownIn
import org.rainbrook.rainbrook.search.open
import uniffi.musicindex_ffi.NodeOptionsState
import uniffi.musicindex_ffi.ListMenu
import uniffi.musicindex_ffi.ListLayout
import uniffi.musicindex_ffi.PhoneList
import uniffi.musicindex_ffi.BrowseTab
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.LibrarySearchRow
import uniffi.musicindex_ffi.SearchListScope
import uniffi.musicindex_ffi.SearchListSort
import uniffi.musicindex_ffi.exampleQueries
import uniffi.musicindex_ffi.nodeOptions
import uniffi.musicindex_ffi.searchScopeTitle

private val SearchListSort.title: Int get() = when (this) {
    SearchListSort.RELEVANCE -> R.string.sort_relevance
    SearchListSort.A_TO_Z -> R.string.sort_a_to_z
    SearchListSort.Z_TO_A -> R.string.sort_z_to_a
    SearchListSort.NEWEST -> R.string.sort_newest
    SearchListSort.OLDEST -> R.string.sort_oldest
}

/** Asks for more rows of `scope` while the end of the list is in the composition. */
@Composable
private fun NeedRows(model: SearchModel, scope: SearchListScope, lastRow: String?, rows: Int) {
    DisposableEffect(model, scope, lastRow, rows) {
        val need = model.needRows(scope, lastRow, rows)
        onDispose { model.releaseRows(need) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchRoot(model: SearchModel, library: org.rainbrook.rainbrook.library.LibraryContent, listState: LazyListState, browseStates: Map<BrowseTab, LazyListState>, onPage: (Page) -> Unit, onSearch: (String) -> Unit) {
    val text by model.text.collectAsState()
    val typingDelay by model.typingDelay.collectAsState()
    val openedText by model.openedText.collectAsState()
    val view by model.views.collectAsState()
    val libraryView by library.views.collectAsState()
    val libraryRows = libraryView.lists.search
    val options by model.options.collectAsState()
    val optionsView by model.optionsView.collectAsState()
    val optionsKnown = optionsView.state == NodeOptionsState.Known
    val browseTab by model.browseTab.collectAsState()
    val artistBrowser = model.artistBrowser(browseTab)
    val artistView = key(browseTab) { artistBrowser?.views?.collectAsState()?.value }
    val fields by model.fields.collectAsState()
    val names by model.names.collectAsState()
    val libraryNames by model.libraryNames.collectAsState()
    val query = text.trim()
    val browseFilter by model.browseFilter.collectAsState()
    val listedFilters = browseStates.keys.associateWith { tab ->
        key(tab) { rememberSaveable { mutableStateOf(browseFilter) } }
    }
    val recent by model.recent.collectAsState()
    val podcasts by model.podcasts.collectAsState()
    val browseList = when (browseTab) {
        BrowseTab.RELEASES -> PhoneList.BROWSE_RELEASES to recent.menu
        BrowseTab.PODCASTS -> PhoneList.BROWSE_PODCASTS to podcasts.menu
        BrowseTab.ARTISTS -> PhoneList.BROWSE_ARTISTS to artistView?.menu
        BrowseTab.BACKSTAGE -> PhoneList.BROWSE_BACKSTAGE to artistView?.menu
        BrowseTab.TRACKS -> null
    }
    LaunchedEffect(query.isEmpty(), browseTab, browseFilter) {
        if (query.isEmpty()) {
            val listedFilter = listedFilters.getValue(browseTab)
            if (listedFilter.value != browseFilter) {
                listedFilter.value = browseFilter
                browseStates.getValue(browseTab).scrollToItem(0)
            }
        }
    }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(text)) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(text) {
        // A collected text can be older than the last IME edit. Only the current model text replaces the field.
        if (text == model.text.value && text != field.text) field = TextFieldValue(text, TextRange(text.length))
    }
    var selected by rememberSaveable { mutableStateOf<SearchListScope?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val connectivity = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    val retryScope by rememberUpdatedState(selected)
    LaunchedEffect(model, connectivity) {
        if (connectivity != null) model.retryWhenNetworkReturns(connectivity.availability()) { retryScope }
    }
    val shown = if (selected == null) view.scopes else view.scopes.filter { it.scope == selected }
    val scopeView = shown.firstOrNull()
    val note = if (selected == null) view.all.note else scopeView?.note
    val filterNote = if (selected == null) view.all.filter.shownNote() else scopeView?.filter?.shownNote()
    val groups = if (selected == null) allSections(libraryRows, view.all)
        else listOf(AllSection.Index(null, scopeView?.rows.orEmpty()))
    val empty = groups.all { section ->
        when (section) {
            is AllSection.Library -> section.rows.isEmpty()
            is AllSection.Index -> section.rows.isEmpty()
        }
    }
    val failed = if (openedText == query && !typingDelay) {
        shown.firstNotNullOfOrNull { if (it.isShownIn(selected)) it.state as? ListState.Failed else null }
    } else null
    // A scope that the crate removes goes back to All. After a 404, Podcasts stays with its note (R-PODSEARCH-2).
    LaunchedEffect(view.scopes.map { it.scope }) {
        if (selected != null && view.scopes.none { it.scope == selected }) selected = null
    }
    val examples = remember(options) { exampleQueries((options ?: nodeOptions(0u, ByteArray(0))).list.plan) }
    var scopeChanged by remember { mutableStateOf(false) }
    val canLoadMore = selected != null && scopeView?.canLoadMore == true
    LaunchedEffect(selected) {
        if (scopeChanged) listState.scrollToItem(0)
    }
    // A new search starts at the top. A return from a page keeps the saved position.
    var listedText by rememberSaveable { mutableStateOf(openedText) }
    LaunchedEffect(openedText) {
        if (openedText != listedText) {
            listedText = openedText
            listState.scrollToItem(0)
        }
    }
    Column(Modifier.fillMaxSize()) {
        RootBar(Destination.Search, actions = {
            if (query.isNotEmpty()) {
                SortMenu(stringResource(view.sort.title), SearchListSort.entries, { stringResource(it.title) }, model::sort)
            } else {
                browseList?.let { (list, menu) ->
                    PhoneListMenu(list, menu) { browseStates.getValue(browseTab).requestScrollToItem(0) }
                }
            }
        })
        val fieldFill = SuiteColors.value("button-fill", isSystemInDarkTheme())
        // The name stays when the field has text, because the placeholder is then not in the tree.
        val fieldLabel = stringResource(R.string.search_field)
        TextField(value = field, onValueChange = {
            field = it
            model.onText(it.text, it.selection.end)
        }, singleLine = true,
            shape = RoundedCornerShape(SuiteShapes.fieldRadius),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = fieldFill, unfocusedContainerColor = fieldFill,
                disabledContainerColor = fieldFill, errorContainerColor = fieldFill,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = fieldLabel },
            placeholder = { Text(fieldLabel) },
            leadingIcon = { Icon(painterResource(R.drawable.search_default), null) },
            trailingIcon = if (text.isNotEmpty()) { {
                IconButton(onClick = { model.onText("") }) {
                    Icon(painterResource(R.drawable.close_default), stringResource(R.string.clear))
                }
            } } else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                // The model puts the cursor at the end on a submit. The field does the same.
                field = TextFieldValue(field.text, TextRange(field.text.length))
                model.submit(field.text); focusManager.clearFocus(); keyboard?.hide() }),
        )
        if (focused && field.text.isNotBlank()) {
            val currentNames = names?.takeIf { it.first == fields.names }
            val panelRows = fieldPanelRows(fields, currentNames, stringResource(R.string.name_row_source),
                libraryNames, stringResource(R.string.library_name_row_source))
            val namesNote = currentNames?.second?.filter?.shownNote()
            val namesError = if (currentNames?.second?.state is ListState.Failed) {
                stringResource(R.string.names_failed)
            } else null
            SearchFieldPanel(panelRows, namesNote, fields.error, namesError) { choice ->
                model.applyRow(choice)?.let { edit ->
                    field = TextFieldValue(edit.text, TextRange(edit.cursor.toInt()))
                }
            }
        }
        if (query.isNotEmpty()) {
            val scopes = listOf<SearchListScope?>(null) + view.scopes.map { it.scope }
            Tray(scopes, selected, label = { scope ->
                if (scope == null) stringResource(R.string.scope_all) else {
                    val part = view.scopes.first { it.scope == scope }
                    val title = searchScopeTitle(scope, stringResource(R.string.language_tag))
                    val count = part.rows.size
                    if (count == 0 && part.hasMore) title else "$title $count${if (part.hasMore) "+" else ""}"
                }
            }, accessibilityLabel = { scope ->
                if (scope == null) stringResource(R.string.scope_all) else {
                    val part = view.scopes.first { it.scope == scope }
                    val title = searchScopeTitle(scope, stringResource(R.string.language_tag))
                    val count = part.rows.size
                    if (count == 0 && part.hasMore) title
                    else if (part.hasMore) stringResource(R.string.scope_count_more, title, count)
                    else pluralStringResource(R.plurals.scope_count, count, title, count)
                }
            }, onSelect = { scopeChanged = true; selected = it }, modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
                fitLabels = true)
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (typingDelay || shown.any { it.state == ListState.Loading }) {
                    val searchLabel = stringResource(R.string.search_field)
                    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = searchLabel })
                }
            }
        }
        if (query.isEmpty()) {
            BrowseTabs(model, browseStates, onPage, onSearch)
        } else {
            val durations = groups.flatMap { section -> when (section) {
                is AllSection.Index -> section.rows.map { it.durationSecs }
                is AllSection.Library -> section.rows.map { row -> when (row) {
                    is uniffi.musicindex_ffi.LibrarySearchRow.Track -> row.track.durationSeconds
                    is uniffi.musicindex_ffi.LibrarySearchRow.Release -> null
                } }
            } }
            EarlyCovers(listState, remember(groups, selected) {
                groups.flatMap { section ->
                    when (section) {
                        is AllSection.Library -> section.rows.map(::librarySearchEarlyRow)
                        is AllSection.Index -> section.rows.map { row ->
                            earlyCoverRow(indexSearchKey(section.title, selected, row.id)) {
                                row.imageUrl?.let { Cover(it, CoverSource.Index) }
                            }
                        }
                    }
                }
            })
            CompositionLocalProvider(LocalDurationColumn provides durationColumnText(durations)) {
                LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                    // The list keeps this fixed first item in view, so rows that arrive later go in below it.
                    item(key = "top") { Spacer(Modifier.fillMaxWidth().height(1.dp)) }
                    filterNote?.let { value -> item(key = "filter") {
                        FilterNoteRow(value)
                    } }
                    note?.let { value -> item(key = "note") {
                        Column(Modifier.padding(16.dp)) {
                            Text(value.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                            Text(value.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } }
                    if (!optionsKnown) item(key = "options") {
                        NodeOptionsStatus(optionsView.state, model::retryOptions)
                    }
                    failed?.let { value -> item(key = "failure") {
                        BrowseListEnd(value) { model.retryFailed(selected) }
                    } }
                    groups.forEach { section ->
                        when (section) {
                            is AllSection.Library -> {
                                item(key = "heading:library") {
                                    Text(stringResource(R.string.search_in_library), Modifier.padding(16.dp).semantics { heading() },
                                        style = MaterialTheme.typography.titleMedium)
                                }
                                items(section.rows, key = ::librarySearchKey) { row -> LibrarySearchRow(row, onPage) }
                            }
                            is AllSection.Index -> {
                                val title = section.title
                                val rows = section.rows
                                if (rows.isNotEmpty()) {
                                    if (title != null) item(key = "heading:$title") {
                                        Text(stringResource(title), Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                                    }
                                    items(rows, key = { indexSearchKey(title, selected, it.id) }) { row ->
                                        SearchRow(row) { row.target.open(onPage, onSearch) }
                                        // As on iPhone, the last row asks for more rows when it appears.
                                        selected?.let { if (row.id == rows.last().id) NeedRows(model, it, rows.lastOrNull()?.id, rows.size) }
                                    }
                                }
                            }
                        }
                    }
                    // Artists and Backstage use the same HTTP call. The next page can fill an empty scope.
                    selected?.let { scope -> if (empty) item(key = "more") { NeedRows(model, scope, null, 0) } }
                    if (optionsKnown && !typingDelay && !canLoadMore && openedText == query && shown.all { it.state == ListState.Idle } && empty && note == null) {
                        item(key = "empty") { SearchEmptyResult(query) }
                        if (examples.isNotEmpty()) item(key = "heading:examples") {
                            Text(stringResource(R.string.examples), Modifier.padding(16.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                        }
                        items(examples, key = { "example:$it" }) { example ->
                            TextButton(
                                onClick = { model.submit(example) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) { Text(example) }
                        }
                    }
                }
            }
        }
    }
}

private fun indexSearchKey(title: Int?, scope: SearchListScope?, id: String) = "${title ?: scope}:$id"

private fun librarySearchKey(row: LibrarySearchRow) = when (row) {
    is LibrarySearchRow.Release -> row.id
    is LibrarySearchRow.Track -> row.id
}

private fun librarySearchEarlyRow(row: LibrarySearchRow) = earlyCoverRow(librarySearchKey(row)) {
    when (row) {
        is LibrarySearchRow.Release -> row.release.artworkUrl?.let { Cover(it, keyCoverSource(row.release.feedGuid)) }
        is LibrarySearchRow.Track -> row.track.artworkUrl?.let { Cover(it, keyCoverSource(row.track.feedGuid)) }
    }
}

private fun ConnectivityManager.availability() = callbackFlow {
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { trySend(true) }
        override fun onLost(network: Network) { trySend(false) }
    }
    trySend(activeNetwork != null)
    registerDefaultNetworkCallback(callback)
    awaitClose { unregisterNetworkCallback(callback) }
}

@Composable
internal fun FilterNoteRow(note: String) {
    Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun SearchEmptyResult(query: String) {
    Text(stringResource(R.string.no_results, query), Modifier.padding(16.dp).politeLiveRegion(),
        maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun <T> SortMenu(currentTitle: String, values: List<T>, title: @Composable (T) -> String,
    onSelect: (T) -> Unit, label: String = stringResource(R.string.sort)) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AccentIconButton(onClick = { expanded = true }, modifier = Modifier.semantics { stateDescription = currentTitle }) {
            Icon(painterResource(R.drawable.sort_default), label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { value ->
                val valueTitle = title(value)
                DropdownMenuItem(text = { Text(valueTitle) }, onClick = {
                    expanded = false
                    onSelect(value)
                }, modifier = Modifier.semantics { selected = valueTitle == currentTitle }, leadingIcon = if (valueTitle == currentTitle) { {
                    Icon(painterResource(R.drawable.check_default), null)
                } } else null)
            }
        }
    }
}

internal val LocalListSelections = staticCompositionLocalOf<ListSelectionsStore?> { null }

@Composable
internal fun PhoneListMenu(list: PhoneList, menu: ListMenu?, inPageBar: Boolean = false, onChange: () -> Unit) {
    if (menu == null) return
    // The page bar also has the back button and three buttons of 48 dp. The name gets the remaining width.
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val nameWidth = if (inPageBar) (windowWidth - 240.dp).coerceIn(48.dp, 160.dp) else 160.dp
    val store = LocalListSelections.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .clearAndSetSemantics {
                contentDescription = menu.accessibleName
                role = Role.Button
                onClick { expanded = true; true }
            }, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (menu.sortName.isNotEmpty()) {
                    Text(menu.sortName, Modifier.widthIn(max = nameWidth).padding(end = 6.dp), maxLines = if (inPageBar) 1 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis)
                }
                Icon(painterResource(if (menu.layout == ListLayout.TILES) R.drawable.grid_view_default
                    else R.drawable.format_list_bulleted_default), null, Modifier.size(20.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (menu.sorts.isNotEmpty()) {
                Text(menu.sortTitle, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() })
                menu.sorts.forEach { entry ->
                    PhoneListMenuEntry(entry.label, entry.checked) {
                        expanded = false
                        if (!entry.checked) {
                            store?.sort(list, entry.sort)
                            onChange()
                        }
                    }
                }
            }
            if (menu.layouts.isNotEmpty()) {
                Text(menu.viewTitle, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() })
                menu.layouts.forEach { entry ->
                    PhoneListMenuEntry(entry.label, entry.checked) {
                        expanded = false
                        if (!entry.checked) {
                            store?.layout(list, entry.layout)
                            onChange()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneListMenuEntry(label: String, checked: Boolean, onSelect: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, onClick = onSelect, modifier = Modifier.semantics { selected = checked },
        leadingIcon = { if (checked) Icon(painterResource(R.drawable.check_default), null) else Spacer(Modifier.size(24.dp)) })
}
