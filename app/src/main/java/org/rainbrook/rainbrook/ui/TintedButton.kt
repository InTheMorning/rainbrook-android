package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

object TintedButtonLook {
    fun fill(dark: Boolean, pressed: Boolean, plate: Boolean, below: Color): Color {
        val tint = SuiteColors.value("accent-tint", dark)
        return tint.copy(alpha = (tint.alpha + if (pressed) .03f else 0f).coerceAtMost(1f))
            .compositeOver(if (plate) SuiteColors.value("background", dark) else below)
    }
}

@Composable
fun TintedButton(onClick: () -> Unit, dark: Boolean, plate: Boolean = false,
    below: Color = MaterialTheme.colorScheme.background, content: @Composable RowScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(Modifier.heightIn(min = 48.dp).clip(CircleShape)
        .background(TintedButtonLook.fill(dark, pressed, plate, below))
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CompositionLocalProvider(LocalContentColor provides SuiteColors.value("accent-on-tint", dark)) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}
