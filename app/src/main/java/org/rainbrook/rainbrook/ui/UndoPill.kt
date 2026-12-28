package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uniffi.musicindex_ffi.Pill

@Composable
fun UndoPill(pill: Pill, onUndo: (ULong) -> Unit) {
    val number = pill.undo
    MessagePill(pill.text, pill.undoWord.takeIf { number != null }) {
        number?.let(onUndo)
    }
}

@Composable
internal fun MessagePill(text: String, action: String?, onAction: () -> Unit) {
    val wraps = wrapsRowText()
    Surface(
        shape = if (wraps) RoundedCornerShape(24.dp) else RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = if (text.isEmpty()) 8.dp else 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (text.isNotEmpty()) {
                Text(text, Modifier.weight(1f, fill = false).padding(vertical = 12.dp).politeLiveRegion())
            }
            if (action != null) {
                TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(action, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
