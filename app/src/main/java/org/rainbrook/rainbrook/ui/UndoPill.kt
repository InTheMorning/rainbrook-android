package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.cover.EntityCoverArt
import uniffi.musicindex_ffi.Pill
import uniffi.musicindex_ffi.RowDotColor

@Composable
fun UndoPill(pill: Pill, artwork: EntityCoverArt? = null, onUndo: (ULong) -> Unit) {
    val number = pill.undo
    MessagePill(pill.text, pill.undoWord.takeIf { number != null }, artwork) {
        number?.let(onUndo)
    }
}

@Composable
internal fun MessagePill(text: String, action: String?, artwork: EntityCoverArt? = null, spoken: String = text, onAction: () -> Unit) {
    val wraps = wrapsRowText()
    Surface(
        shape = if (wraps) RoundedCornerShape(24.dp) else RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(
                start = if (text.isEmpty() || artwork != null) 8.dp else 20.dp,
                end = if (action == null) 20.dp else 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (artwork != null) {
                val color = EntityColors.color(RowDotColor.FEED, isSystemInDarkTheme())
                EntityArtworkView(artwork, 32.dp, color, Modifier.testTag("pill-artwork")) {
                    MarkPlaceholder(color)
                }
            }
            if (text.isNotEmpty()) {
                Text(text, Modifier.weight(1f, fill = false).padding(vertical = 12.dp).politeLiveRegion()
                    .then(if (spoken == text) Modifier else Modifier.semantics { contentDescription = spoken }))
            }
            if (action != null) {
                TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(action, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
