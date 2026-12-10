package org.rainbrook.rainbrook.ui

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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.search.shownNote
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.AllSection
import org.rainbrook.rainbrook.search.SearchModel
import org.rainbrook.rainbrook.search.allSections
import org.rainbrook.rainbrook.search.fieldPanelRows
import org.rainbrook.rainbrook.search.page
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.SearchListScope
import uniffi.musicindex_ffi.SearchListSort
import uniffi.musicindex_ffi.exampleQueries
import uniffi.musicindex_ffi.nodeOptions

private val SearchListScope.title: Int get() = when (this) {
    SearchListScope.RELEASES -> R.string.scope_releases
    SearchListScope.TRACKS -> R.string.scope_tracks
    SearchListScope.ARTISTS -> R.string.scope_artists
    SearchListScope.LABELS -> R.string.scope_labels
}

private val SearchListSort.title: Int get() = when (this) {
    SearchListSort.RELEVANCE -> R.string.sort_relevance
    SearchListSort.A_TO_Z -> R.string.sort_a_to_z
    SearchListSort.Z_TO_A -> R.string.sort_z_to_a
    SearchListSort.NEWEST -> R.string.sort_newest
    SearchListSort.OLDEST -> R.string.sort_oldest
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchRoot(model: SearchModel, library: org.rainbrook.rainbrook.library.LibraryContent, listState: LazyListState, onPage: (Page) -> Unit) {
    val text by model.text.collectAsState()
    val typingDelay by model.typingDelay.collectAsState()
    val openedText by model.openedText.collectAsState()
    val view by model.views.collectAsState()
    val libraryView by library.views.collectAsState()
    val libraryRows = libraryView.lists.search
    val options by model.options.collectAsState()
    val recent by model.recent.collectAsState()
    val fields by model.fields.collectAsState()
    val names by model.names.collectAsState()
    val namesPrefix by model.namesPrefix.collectAsState()
    val query = text.trim()
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(text)) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(text) {
        // A collected text can be older than the last IME edit. Only the current model text replaces the field.
        if (text == model.text.value && text != field.text) field = TextFieldValue(text, TextRange(text.length))
    }
    var selected by rememberSaveable { mutableStateOf<SearchListScope?>(null) }
    var sortOpen by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val shown = if (selected == null) view.scopes else view.scopes.filter { it.scope == selected }
    val scopeView = shown.firstOrNull()
    val note = if (selected == null) view.all.note else scopeView?.note
    val filterNote = if (selected == null) view.all.filter.shownNote() else scopeView?.filter?.shownNote()
    val groups = if (selected == null) allSections(libraryRows, view.all)
        else listOf(AllSection.Index(selected!!.title, scopeView?.rows ?: emptyList()))
    val empty = groups.all { section ->
        when (section) {
            is AllSection.Library -> section.rows.isEmpty()
            is AllSection.Index -> section.rows.isEmpty()
        }
    }
    val failed = shown.mapNotNull { (it.state as? ListState.Failed)?.text }.firstOrNull()
    val examples = remember(options) { exampleQueries((options ?: nodeOptions(0u, ByteArray(0))).list.plan) }
    var scopeChanged by remember { mutableStateOf(false) }
    // The crate gives canLoadMore = true also after a failure. The screen sends one LoadMore for each page key, so a
    // failure does not start a retry loop. A row that shows again after a page or a rotation can send it again.
    val canLoadMore = selected != null && scopeView?.canLoadMore == true
    var sentPages by remember(openedText) { mutableStateOf(setOf<String>()) }
    val requestMore: (String) -> Unit = { key ->
        if (key !in sentPages) {
            sentPages = sentPages + key
            model.loadMore(selected!!)
        }
    }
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
                Box {
                    val sortTitle = stringResource(view.sort.title)
                    IconButton(onClick = { sortOpen = true }, modifier = Modifier.semantics { stateDescription = sortTitle }) {
                        Icon(painterResource(R.drawable.sort_default), stringResource(R.string.sort))
                    }
                    DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                        SearchListSort.entries.forEach { sort ->
                            DropdownMenuItem(text = { Text(stringResource(sort.title)) }, onClick = {
                                model.sort(sort); sortOpen = false
                            }, leadingIcon = if (sort == view.sort) {
                                { Icon(painterResource(R.drawable.check_default), null) }
                            } else null)
                        }
                    }
                }
            }
        })
        TextField(value = field, onValueChange = {
            field = it
            model.onText(it.text, it.selection.end)
        }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).onFocusChanged { focused = it.isFocused },
            placeholder = { Text(stringResource(R.string.search_field)) },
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
            val panelRows = fieldPanelRows(fields, names, namesPrefix)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                if (field.text.isEmpty()) {
                    item { Text(stringResource(R.string.examples), Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall) }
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
                    fields.error?.let { error -> item {
                        Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                }
            }
        }
        if (query.isNotEmpty()) {
            val index = if (selected == null) 0 else view.scopes.indexOfFirst { it.scope == selected } + 1
            PrimaryScrollableTabRow(selectedTabIndex = index, edgePadding = 0.dp, minTabWidth = 0.dp) {
                Tab(selected = selected == null, onClick = { scopeChanged = true; selected = null },
                    text = { Text(stringResource(R.string.scope_all)) })
                view.scopes.forEach { part ->
                    val title = stringResource(part.scope.title)
                    val count = part.rows.size
                    val noCount = count == 0 && part.hasMore
                    val label = if (noCount) title else if (part.hasMore) stringResource(R.string.scope_count_more, title, count)
                        else pluralStringResource(R.plurals.scope_count, count, title, count)
                    Tab(selected = selected == part.scope, onClick = { scopeChanged = true; selected = part.scope },
                        modifier = Modifier.semantics { contentDescription = label },
                        text = { Text(if (noCount) title else "$title $count${if (part.hasMore) "+" else ""}") })
                }
            }
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (typingDelay || shown.any { it.state == ListState.Loading }) {
                    val searchLabel = stringResource(R.string.search_field)
                    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = searchLabel })
                }
            }
        }
        if (query.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (recent.state == ListState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        // Keep the list composed when the query is empty so its saved state remains available.
        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                recent.filter.shownNote()?.let { value -> item(key = "recent-filter") {
                    Text(value, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                (recent.state as? ListState.Failed)?.let { failure -> item(key = "recent-failure") {
                    Text(failure.text, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                item(key = "recent-heading") {
                    Text(stringResource(R.string.scope_releases), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(recent.rows, key = { "recent:${it.id}" }) { row ->
                    EntityRow(row.title, row.subtitle, row.subtitleIsFallback, row.imageUrl, null, null, null) {
                        onPage(Page.Release(row.feedGuid, row.title))
                    }
                }
            } else {
                // The list keeps this fixed first item in view, so rows that arrive later go in below it.
                item(key = "top") { Spacer(Modifier.fillMaxWidth().height(1.dp)) }
                filterNote?.let { value -> item(key = "filter") {
                    Text(value, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                note?.let { value -> item(key = "note") {
                    Column(Modifier.padding(16.dp)) {
                        Text(value.title, style = MaterialTheme.typography.titleMedium)
                        Text(value.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } }
                failed?.let { value -> item(key = "failure") {
                    Text(value, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                groups.forEach { section ->
                    when (section) {
                        is AllSection.Library -> {
                            item(key = "heading:library") {
                                Text(stringResource(R.string.search_in_library), Modifier.padding(16.dp),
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
                                if (selected == null) item(key = "heading:$title") {
                                    Text(stringResource(title), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                                }
                                items(rows, key = { "$title:${it.id}" }) { row ->
                                    SearchRow(row) { onPage(row.target.page()) }
                                    // As on iPhone, the last row asks for the next page when it appears. The row count
                                    // is in the key because a sort can keep the same last row after a new page.
                                    if (selected != null && row.id == rows.last().id) {
                                        val key = "$selected:${view.sort}:${row.id}:${rows.size}"
                                        LaunchedEffect(key, canLoadMore) { if (canLoadMore) requestMore(key) }
                                    }
                                }
                            }
                        }
                    }
                }
                // A scope with no rows yet can have rows on the next page, because Artists and Labels share one request.
                if (selected != null && empty) {
                    val key = "$selected:${view.sort}::0"
                    item(key = "more") { LaunchedEffect(key, canLoadMore) { if (canLoadMore) requestMore(key) } }
                }
                if (!typingDelay && !canLoadMore && openedText == query && shown.all { it.state == ListState.Idle } && empty && note == null) {
                    item(key = "empty") { Text(stringResource(R.string.no_results, query), Modifier.padding(16.dp)) }
                    items(examples, key = { "example:$it" }) { example ->
                        TextButton(onClick = { model.submit(example) }) { Text(example) }
                    }
                }
            }
        }
    }
}
