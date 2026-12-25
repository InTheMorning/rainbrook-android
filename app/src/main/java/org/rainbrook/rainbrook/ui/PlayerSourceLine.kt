package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.QualityEntry
import uniffi.musicindex_ffi.SourceEntry
import uniffi.musicindex_ffi.SourceGroup
import uniffi.musicindex_ffi.SourceSelection

@Composable
internal fun PlayerSourceLine(
    selection: SourceSelection,
    modifier: Modifier = Modifier,
    onSelectQuality: (QualityEntry) -> Unit = {},
    onSelect: (SourceEntry) -> Unit,
) {
    if (!selection.showsControl) return
    var open by remember { mutableStateOf(false) }
    val groups = selection.entries.groupBy { it.group }
    val title: (SourceGroup) -> String = { group ->
        when (group) {
            SourceGroup.FORMAT -> selection.formatsTitle
            SourceGroup.VERSION -> selection.versionsTitle
        }
    }
    val color = SuiteColors.value("text-muted", isSystemInDarkTheme())
    val label = groups.keys.firstOrNull()?.let { selection.currentLabel ?: title(it) } ?: selection.qualityTitle
    Box(modifier) {
        Row(
            Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.choose_source)) { open = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f, fill = false),
                color = color, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(painterResource(R.drawable.arrow_drop_down_default), contentDescription = null, tint = color)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            groups.forEach { (group, entries) ->
                SourceMenuTitle(title(group), color)
                entries.forEach { entry ->
                    SourceMenuEntry(entry.label, entry.isCurrent) {
                        open = false
                        onSelect(entry)
                    }
                }
            }
            if (selection.qualityEntries.isNotEmpty()) {
                SourceMenuTitle(selection.qualityTitle, color)
                selection.qualityEntries.forEach { entry ->
                    SourceMenuEntry(entry.label, entry.isCurrent) {
                        open = false
                        onSelectQuality(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceMenuTitle(title: String, color: Color) {
    Text(title, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = color)
}

@Composable
private fun SourceMenuEntry(label: String, isCurrent: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        modifier = Modifier.semantics { selected = isCurrent },
        trailingIcon = if (isCurrent) {
            { Icon(painterResource(R.drawable.check_default), contentDescription = null) }
        } else null,
    )
}
