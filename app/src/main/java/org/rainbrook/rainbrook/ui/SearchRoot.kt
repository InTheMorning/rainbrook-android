package org.rainbrook.rainbrook.ui

import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import org.rainbrook.rainbrook.search.shownNote
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.AllSection
import org.rainbrook.rainbrook.search.SearchModel
import org.rainbrook.rainbrook.search.allSections
import org.rainbrook.rainbrook.search.fieldPanelRows
import org.rainbrook.rainbrook.search.isShownIn
import org.rainbrook.rainbrook.search.open
import uniffi.musicindex_ffi.ArtistBrowseSort
import uniffi.musicindex_ffi.BrowseTab
import uniffi.musicindex_ffi.ListState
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
    val listedSorts = browseStates.keys.filter { model.artistBrowser(it) != null }.associateWith { tab ->
        key(tab) { rememberSaveable { mutableStateOf(ArtistBrowseSort.A_TO_Z) } }
    }
    val artistSort = artistView?.sort
    LaunchedEffect(query.isEmpty(), browseTab, browseFilter, artistSort) {
        if (query.isEmpty()) {
            val listedFilter = listedFilters.getValue(browseTab)
            val listedSort = listedSorts[browseTab]
            if (listedFilter.value != browseFilter || (artistSort != null && artistSort != listedSort?.value)) {
                listedFilter.value = browseFilter
                if (artistSort != null) listedSort?.value = artistSort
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
        RootBar(R.string.destination_search, actions = {
            if (query.isNotEmpty()) {
                SortMenu(view.sort.title, SearchListSort.entries, { it.title }, model::sort)
            } else if (artistBrowser != null && artistView != null && artistView.sorts.size > 1) {
                SortMenu(artistView.sort.title, artistView.sorts, { it.title }, artistBrowser::sort)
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
        if (focused) {
            val currentNames = names?.takeIf { it.first == fields.names }
            val panelRows = fieldPanelRows(fields, currentNames, stringResource(R.string.name_row_source),
                libraryNames, stringResource(R.string.library_name_row_source))
            val namesNote = currentNames?.second?.filter?.shownNote()
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                if (field.text.isEmpty()) {
                    item { Text(stringResource(R.string.examples), Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall) }
                    items(examples, key = { "example:$it" }) { example ->
                        TextButton(onClick = {
                            model.submit(example)
                            focusManager.clearFocus()
                            keyboard?.hide()
                        }, modifier = Modifier.fillMaxWidth()) { Text(example, Modifier.fillMaxWidth()) }
                    }
                } else {
                    items(panelRows, key = { it.id }) { row ->
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                            model.applyRow(row.choice)?.let { edit ->
                                field = TextFieldValue(edit.text, TextRange(edit.cursor.toInt()))
                            }
                        }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp)
                            .semantics(mergeDescendants = true) { contentDescription = row.spoken }) {
                            Text(row.title, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall)
                            if (row.values.isNotEmpty()) Text(row.values, Modifier.clearAndSetSemantics {},
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (row.detail.isNotEmpty()) Text(row.detail, Modifier.clearAndSetSemantics {},
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    namesNote?.let { value -> item(key = "names-filter") {
                        Text(value, Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                    fields.error?.let { error -> item {
                        Text(error, Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                }
            }
        }
        if (query.isNotEmpty()) {
            val scopes = listOf<SearchListScope?>(null) + view.scopes.map { it.scope }
            Tray(scopes, selected, label = { scope ->
                if (scope == null) stringResource(R.string.scope_all) else {
                    val part = view.scopes.first { it.scope == scope }
                    val title = searchScopeTitle(scope)
                    val count = part.rows.size
                    if (count == 0 && part.hasMore) title else "$title $count${if (part.hasMore) "+" else ""}"
                }
            }, accessibilityLabel = { scope ->
                if (scope == null) stringResource(R.string.scope_all) else {
                    val part = view.scopes.first { it.scope == scope }
                    val title = searchScopeTitle(scope)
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
            CompositionLocalProvider(LocalDurationColumn provides durationColumnText(durations)) {
                LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                    // The list keeps this fixed first item in view, so rows that arrive later go in below it.
                    item(key = "top") { Spacer(Modifier.fillMaxWidth().height(1.dp)) }
                    filterNote?.let { value -> item(key = "filter") {
                        Text(value, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                    note?.let { value -> item(key = "note") {
                        Column(Modifier.padding(16.dp)) {
                            Text(value.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                            Text(value.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } }
                    failed?.let { value -> item(key = "failure") {
                        Column(Modifier.politeLiveRegion()) { BrowseListEnd(value) { model.retryFailed(selected) } }
                    } }
                    groups.forEach { section ->
                        when (section) {
                            is AllSection.Library -> {
                                item(key = "heading:library") {
                                    Text(stringResource(R.string.search_in_library), Modifier.padding(16.dp).semantics { heading() },
                                        style = MaterialTheme.typography.titleMedium)
                                }
                                items(section.rows, key = { row -> when (row) {
                                    is uniffi.musicindex_ffi.LibrarySearchRow.Release -> row.id
                                    is uniffi.musicindex_ffi.LibrarySearchRow.Track -> row.id
                                } }) { row -> LibrarySearchRow(row, onPage) }
                            }
                            is AllSection.Index -> {
                                val title = section.title
                                val rows = section.rows
                                if (rows.isNotEmpty()) {
                                    if (title != null) item(key = "heading:$title") {
                                        Text(stringResource(title), Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                                    }
                                    items(rows, key = { "${title ?: selected}:${it.id}" }) { row ->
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
                    if (!typingDelay && !canLoadMore && openedText == query && shown.all { it.state == ListState.Idle } && empty && note == null) {
                        item(key = "empty") { SearchEmptyResult(query) }
                        items(examples, key = { "example:$it" }) { example ->
                            TextButton(onClick = { model.submit(example) }) { Text(example) }
                        }
                    }
                }
            }
        }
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
internal fun SearchEmptyResult(query: String) {
    Text(stringResource(R.string.no_results, query), Modifier.padding(16.dp).politeLiveRegion(),
        maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun <T> SortMenu(currentTitle: Int, values: List<T>, title: (T) -> Int, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = stringResource(currentTitle)
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.semantics { stateDescription = current }) {
            Icon(painterResource(R.drawable.sort_default), stringResource(R.string.sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { value ->
                val valueTitle = title(value)
                DropdownMenuItem(text = { Text(stringResource(valueTitle)) }, onClick = {
                    expanded = false
                    onSelect(value)
                }, modifier = Modifier.semantics { selected = valueTitle == currentTitle }, leadingIcon = if (valueTitle == currentTitle) { {
                    Icon(painterResource(R.drawable.check_default), null)
                } } else null)
            }
        }
    }
}

internal val ArtistBrowseSort.title: Int get() = when (this) {
    ArtistBrowseSort.A_TO_Z -> R.string.sort_a_to_z
    ArtistBrowseSort.NEWEST -> R.string.sort_newest
}
