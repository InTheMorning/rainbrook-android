package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R

/**
 * True inside an item of the Library selection. The item then has no tap of its own, no state icon and no More
 * (Rainbrook ADR 0044 item 17).
 */
internal val LocalSelecting = compositionLocalOf { false }

/**
 * The selection of one item: its state, whether it can be selected, its toggle and its TalkBack label. The item has
 * one TalkBack stop with the label and the check box state.
 */
internal class ItemSelect(val selected: Boolean, val enabled: Boolean, val label: String, val toggle: () -> Unit)

/** The check circle of an item (iPhone `SelectionCircle`). The toggle of the item gives the state to TalkBack. */
@Composable
internal fun SelectionCircle(selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    Icon(painterResource(if (selected) R.drawable.check_circle_fill1 else R.drawable.radio_button_unchecked_default), null,
        modifier.alpha(if (enabled) 1f else 0.38f),
        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun Modifier.selectItem(select: ItemSelect) = testTag("library-select-item")
    .semantics { contentDescription = select.label }
    .toggleable(value = select.selected, enabled = select.enabled, role = Role.Checkbox) { select.toggle() }

/** The content of a selected item has no TalkBack text of its own. A row merges its own text, so it must be cleared. */
private val selectionContent = Modifier.clearAndSetSemantics {}

/** A row in the selection: the circle at the start, then the row with no controls. */
@Composable
internal fun SelectableRow(select: ItemSelect, row: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().selectItem(select), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 16.dp).size(24.dp)) { SelectionCircle(select.selected, select.enabled) }
        Box(Modifier.weight(1f).then(selectionContent)) { CompositionLocalProvider(LocalSelecting provides true) { row() } }
    }
}

/**
 * A tile in the selection: the circle on the top start corner of the square cover, so the cover keeps its size. The
 * circle has a disc of the card color behind it, so it looks the same on a cover and on a tile with no cover.
 */
@Composable
internal fun SelectableTile(select: ItemSelect, tile: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().selectItem(select)) {
        Box(selectionContent) { CompositionLocalProvider(LocalSelecting provides true) { tile() } }
        Box(Modifier.padding(6.dp).size(28.dp).background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f), CircleShape),
            contentAlignment = Alignment.Center) {
            SelectionCircle(select.selected, select.enabled, Modifier.size(24.dp))
        }
    }
}

/**
 * The selection bar has Done, the count and the icons (Rainbrook ADR 0044 items 19 to 22).
 * Pages can add the Library icon or use the playlist removal icon. Each icon shows when its button is unavailable.
 */
@Composable
internal fun LibrarySelectionBar(
    count: String,
    canDownload: Boolean,
    canRemoveDownload: Boolean,
    canRemove: Boolean,
    onDone: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onRemove: () -> Unit,
    canAdd: Boolean? = null,
    onAdd: () -> Unit = {},
    removesFromPlaylist: Boolean = false,
    removesPrivate: Boolean = false,
) {
    val textRemoval = removesPrivate && !removesFromPlaylist
    val summary: @Composable RowScope.() -> Unit = {
        TextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
        Text(count, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val actions: @Composable () -> Unit = {
        canAdd?.let { SelectionAction(R.drawable.add_default, R.string.library_add, it, onAdd) }
        SelectionAction(R.drawable.download_default, R.string.download, canDownload, onDownload)
        SelectionAction(requireNotNull(Removal.DOWNLOAD.drawable()), R.string.remove_download, canRemoveDownload, onRemoveDownload)
        Spacer(Modifier.width(4.dp))
        if (textRemoval) {
            TextButton(onClick = onRemove, enabled = canRemove,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(R.string.library_remove))
            }
        } else {
            val removal = if (removesFromPlaylist) Removal.PLAYLIST else Removal.LIBRARY
            SelectionAction(requireNotNull(removal.drawable()),
                if (removesFromPlaylist) R.string.remove_from_playlist else R.string.library_remove, canRemove, onRemove, danger = true)
        }
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).testTag("library-selection-bar")) {
        HorizontalDivider()
        val bar = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        if (textRemoval) {
            Layout({
                Row(verticalAlignment = Alignment.CenterVertically, content = summary)
                Row(verticalAlignment = Alignment.CenterVertically) { actions() }
            }, bar) { (summaryRow, actionRow), constraints ->
                val width = constraints.maxWidth
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val separate = summaryRow.maxIntrinsicWidth(Constraints.Infinity) +
                    actionRow.maxIntrinsicWidth(Constraints.Infinity) > width
                val buttons = actionRow.measure(loose)
                val room = if (separate) width else width - buttons.width
                val heading = summaryRow.measure(loose.copy(minWidth = room, maxWidth = room))
                val height = if (separate) heading.height + buttons.height else maxOf(heading.height, buttons.height)
                layout(width, height) {
                    heading.placeRelative(0, if (separate) 0 else (height - heading.height) / 2)
                    buttons.placeRelative(width - buttons.width, if (separate) heading.height else (height - buttons.height) / 2)
                }
            }
        } else {
            Row(bar, verticalAlignment = Alignment.CenterVertically) {
                summary()
                actions()
            }
        }
    }
}

@Composable
private fun SelectionAction(icon: Int, label: Int, enabled: Boolean, onClick: () -> Unit, danger: Boolean = false) {
    val glyph = @Composable { Icon(painterResource(icon), stringResource(label)) }
    if (danger) IconButton(onClick, enabled = enabled, content = glyph,
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error))
    else AccentIconButton(onClick, enabled = enabled, content = glyph)
}
