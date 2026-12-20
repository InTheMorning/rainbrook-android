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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.Pill

@Composable
fun UndoPill(pill: Pill, onUndo: (ULong) -> Unit) {
    val wraps = wrapsRowText()
    Surface(
        shape = if (wraps) RoundedCornerShape(24.dp) else RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(pill.text, Modifier.weight(1f, fill = false).padding(vertical = 12.dp).politeLiveRegion(),
                maxLines = if (wraps) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            pill.undo?.let { number ->
                TextButton(onClick = { onUndo(number) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
