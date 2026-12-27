package org.rainbrook.rainbrook.ui

import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * An [IconButton] with its glyph in the accent color, as the root tint of the iPhone app gives it (ADR 0012 R-LOOK-5
 * item 9). A button that is not active keeps the gray default.
 */
@Composable
internal fun AccentIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable () -> Unit) {
    IconButton(onClick, modifier, enabled, content = content, colors = IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
        disabledContentColor = LocalContentColor.current.copy(alpha = .38f),
    ))
}
