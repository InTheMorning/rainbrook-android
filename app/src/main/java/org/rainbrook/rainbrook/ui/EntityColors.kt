package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import uniffi.musicindex_ffi.RowDotColor

object EntityColors {
    fun live(dark: Boolean): Color = Color(if (dark) 0xFFFF453A else 0xFFD70015)

    const val dotSize = 8f
    const val ringWidth = 1.5f

    @Composable
    fun color(dot: RowDotColor, dark: Boolean): Color =
        if (dot == RowDotColor.NEUTRAL) MaterialTheme.colorScheme.onSurfaceVariant
        else Color((if (dark) darkValues else lightValues).getValue(dot))

    val darkValues: Map<RowDotColor, Long> = mapOf(
        RowDotColor.FEED to 0xFFC4965BL,
        RowDotColor.TRACK to 0xFF008B99L,
        RowDotColor.PLAYLIST to 0xFF8EDFADL,
        RowDotColor.ARTIST to 0xFFFAB5E5L,
        RowDotColor.HOST to 0xFFFFB4D9L,
        RowDotColor.AUTHOR to 0xFFF3B7F0L,
        RowDotColor.CURATOR to 0xFFEAB9F9L,
        RowDotColor.LABEL to 0xFF875CCFL,
        RowDotColor.PRODUCER to 0xFF9158C8L,
        RowDotColor.NETWORK to 0xFF9A54C0L,
        RowDotColor.HOSTING to 0xFF7065D8L,
        RowDotColor.SPONSOR to 0xFFA251B7L,
    )

    val lightValues: Map<RowDotColor, Long> = mapOf(
        RowDotColor.FEED to 0xFF8A5E21L,
        RowDotColor.TRACK to 0xFF008E9CL,
        RowDotColor.PLAYLIST to 0xFF006238L,
        RowDotColor.ARTIST to 0xFF723763L,
        RowDotColor.HOST to 0xFF763559L,
        RowDotColor.AUTHOR to 0xFF6D396BL,
        RowDotColor.CURATOR to 0xFF663C73L,
        RowDotColor.LABEL to 0xFF8D62D5L,
        RowDotColor.PRODUCER to 0xFF975ECFL,
        RowDotColor.NETWORK to 0xFFA05BC7L,
        RowDotColor.HOSTING to 0xFF756BDFL,
        RowDotColor.SPONSOR to 0xFFA957BEL,
    )
}
