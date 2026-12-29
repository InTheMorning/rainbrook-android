package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** The small title of a `CenterAlignedTopAppBar`, 17 sp and semibold as on the iPhone (ADR 0012 R-LOOK-2 items 4 and 5). */
@Composable
internal fun SmallBarTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null,
    accent: Boolean = false, onClick: (() -> Unit)? = null) {
    val target = if (onClick == null) Modifier else Modifier.heightIn(min = PLAYER_BUTTON)
        .widthIn(min = PLAYER_BUTTON).clickable(role = Role.Button, onClick = onClick)
    Column(target, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, modifier, color = if (accent) MaterialTheme.colorScheme.primary else Color.Unspecified,
            style = MaterialTheme.typography.titleMedium, fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
