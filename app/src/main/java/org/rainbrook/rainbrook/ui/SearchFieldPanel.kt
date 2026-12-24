package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.search.FieldPanelRow
import uniffi.musicindex_ffi.SearchFieldChoice

@Composable
internal fun SearchFieldPanel(
    rows: List<FieldPanelRow>,
    note: String?,
    error: String?,
    namesError: String?,
    onChoice: (SearchFieldChoice) -> Unit,
) {
    if (rows.isEmpty() && note == null && error == null && namesError == null) return

    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        items(rows, key = { it.id }) { row ->
            val spoken = if (row.isExplicit) "${row.title.withExplicitLabel(true)}, ${row.detail}" else row.spoken
            val isName = row.choice is SearchFieldChoice.Name
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onChoice(row.choice) }
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExplicitTitle(
                    row.title, row.isExplicit,
                    if (isName) Modifier.weight(1f, fill = false) else Modifier,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                if (row.detail.isNotEmpty()) {
                    Text(
                        row.detail,
                        if (isName) Modifier else Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = false,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        note?.let { item(key = "names-filter") { SearchFieldPanelMessage(it) } }
        error?.let { item(key = "field-error") { SearchFieldPanelMessage(it) } }
        namesError?.let { item(key = "names-error") { SearchFieldPanelMessage(it) } }
    }
}

@Composable
private fun SearchFieldPanelMessage(text: String) {
    Text(text, Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.onSurfaceVariant)
}
