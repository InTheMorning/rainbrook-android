package org.rainbrook.rainbrook.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The colors of `color/dark` and `color/light` in `tokens/tokens.json` of musicindex-assets, as ARGB values. The owner
 * line of `tokens.json` names the musicindex ADR of each value. An rgba alpha becomes the nearest step of 255.
 */
object SuiteColors {
    fun value(name: String, dark: Boolean): Color = Color(if (dark) darkValues.getValue(name) else lightValues.getValue(name))

    /**
     * The warning color of `status` in `tokens.json` for an icon and a text (musicindex ADR 0068 R-STATUS-1): `dark`
     * in the dark theme and `light-icon-and-text` in the light theme.
     */
    fun warning(dark: Boolean): Color = Color(if (dark) WARNING_DARK else WARNING_LIGHT_TEXT)

    /** The grouped colors of ADR 0012 R-LOOK-1 item 1, with alpha rounded to the nearest step of 255. */
    data class GroupedColors(
        val page: Color,
        val card: Color,
        val raisedFill: Color,
        val text: Color,
        val secondaryText: Color,
        val separator: Color,
    )

    fun grouped(dark: Boolean): GroupedColors = if (dark) GroupedColors(
        Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFF2C2C2E),
        Color(0xFFFFFFFF), value("text-muted", dark), Color(0xA6545458),
    ) else GroupedColors(
        Color(0xFFF2F2F7), Color(0xFFFFFFFF), Color(0xFFF2F2F7),
        Color(0xFF000000), value("text-muted", dark), Color(0x4A3C3C43),
    )

    const val WARNING_DARK = 0xFFFF9F0AL
    const val WARNING_LIGHT_TEXT = 0xFFA05A00L

    // The values of the Material roles with no token. The commit body lists them.
    private const val OUTLINE_DARK = 0xFF8E8E93L
    private const val OUTLINE_LIGHT = 0xFF6E6E73L

    /** The Material color scheme of the suite. The app does not use dynamic color, so each device has these colors. */
    fun scheme(dark: Boolean): ColorScheme {
        val token = { name: String -> value(name, dark) }
        val grouped = grouped(dark)
        val base = if (dark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = token("accent"),
            onPrimary = token("on-accent"),
            primaryContainer = token("accent-tint"),
            onPrimaryContainer = token("accent-on-tint"),
            inversePrimary = token("accent-on-tint"),
            secondary = token("accent"),
            onSecondary = token("on-accent"),
            secondaryContainer = token("accent-tint"),
            onSecondaryContainer = token("accent-on-tint"),
            tertiary = token("accent"),
            onTertiary = token("on-accent"),
            tertiaryContainer = token("accent-tint"),
            onTertiaryContainer = token("accent-on-tint"),
            background = grouped.page,
            onBackground = grouped.text,
            // ADR 0012 R-LOOK-1 item 2: a top bar and a plain row are on the page. A card draws the card color itself.
            surface = grouped.page,
            onSurface = grouped.text,
            surfaceVariant = grouped.raisedFill,
            onSurfaceVariant = grouped.secondaryText,
            surfaceTint = Color.Transparent,
            inverseSurface = grouped.text,
            inverseOnSurface = token("background"),
            error = token("danger"),
            onError = token("on-accent"),
            errorContainer = token("danger-tint"),
            onErrorContainer = token("danger"),
            outline = Color(if (dark) OUTLINE_DARK else OUTLINE_LIGHT),
            outlineVariant = grouped.separator,
            surfaceBright = token("surface-raised"),
            surfaceDim = token("background"),
            surfaceContainerLowest = grouped.page,
            surfaceContainerLow = grouped.card,
            surfaceContainer = grouped.card,
            surfaceContainerHigh = grouped.raisedFill,
            surfaceContainerHighest = grouped.raisedFill,
        )
    }

    val darkValues: Map<String, Long> = mapOf(
        "background" to 0xFF0B0B0DL,
        "sidebar" to 0xFF141417L,
        "sidebar-glow-top" to 0x172D7BFFL,
        "surface" to 0xFF1C1C1FL,
        "surface-raised" to 0xFF26262AL,
        "text" to 0xFFF5F5F7L,
        "text-muted" to 0xFFA1A1A6L,
        "separator" to 0x1AFFFFFFL,
        "accent" to 0xFF2D7BFFL,
        "focus" to 0xFF2D7BFFL,
        "danger" to 0xFFFF6961L,
        "danger-tint" to 0x29FF6961L,
        "accent-tint" to 0x2E2D7BFFL,
        "on-accent" to 0xFF0B0D13L,
        "accent-on-tint" to 0xFF6BA2FFL,
        "selected-top" to 0x3D2D7BFFL,
        "selected-bottom" to 0x1F2D7BFFL,
        "selected-edge" to 0x572D7BFFL,
        "selected-highlight" to 0x24FFFFFFL,
        "button-fill" to 0x3D767680L,
        "button-fill-hover" to 0x1FFFFFFFL,
        "share" to 0xFF2D7BFFL,
        "share-track" to 0x332D7BFFL,
        "changed" to 0xFF4FD3DFL,
        "changed-tint" to 0x2130C8D6L,
        "changed-edge" to 0x7330C8D6L,
        "code-element" to 0xFFD2A8FFL,
        "code-attribute" to 0xFF79C0FFL,
        "code-value" to 0xFFA5D6FFL,
        "fill-soft" to 0x24767680L,
    )

    val lightValues: Map<String, Long> = mapOf(
        "background" to 0xFFFFFFFFL,
        "sidebar" to 0xFFF5F5F7L,
        "sidebar-glow-top" to 0x170A5BD6L,
        "surface" to 0xFFFFFFFFL,
        "surface-raised" to 0xFFECECEFL,
        "text" to 0xFF1D1D1FL,
        "text-muted" to 0xFF5C5C62L,
        "separator" to 0x293C3C43L,
        "accent" to 0xFF0A5BD6L,
        "focus" to 0xFF005BD3L,
        "danger" to 0xFFC41E3AL,
        "danger-tint" to 0x1AC41E3AL,
        "accent-tint" to 0x1F0A5BD6L,
        "on-accent" to 0xFFFFFFFFL,
        "accent-on-tint" to 0xFF0954C6L,
        "selected-top" to 0x330A5BD6L,
        "selected-bottom" to 0x1A0A5BD6L,
        "selected-edge" to 0x660A5BD6L,
        "selected-highlight" to 0xB3FFFFFFL,
        "button-fill" to 0x24787880L,
        "button-fill-hover" to 0x2E787880L,
        "share" to 0xFF1A56C0L,
        "share-track" to 0x291A56C0L,
        "changed" to 0xFF006B78L,
        "changed-tint" to 0x1C0096A5L,
        "changed-edge" to 0x73007D8CL,
        "code-element" to 0xFF6639BAL,
        "code-attribute" to 0xFF0550AEL,
        "code-value" to 0xFF0A3069L,
        "fill-soft" to 0x14787880L,
    )
}
