package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.EntityCoverArt

@Composable
internal fun EntityArtworkView(
    artwork: EntityCoverArt,
    size: Dp,
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    placeholder: @Composable () -> Unit,
) {
    if (artwork is EntityCoverArt.Mosaic) {
        val radius = (size.value * .06f).roundToInt().coerceAtLeast(4).dp
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(modifier.size(size).clip(RoundedCornerShape(radius))) {
                Column(Modifier.fillMaxSize().testTag("entity-artwork-mosaic")) {
                    artwork.cells.chunked(2).forEach { cells ->
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            cells.forEach { cover ->
                                TrackArtwork(cover, CoverUse.Page,
                                    Modifier.weight(1f).fillMaxSize().testTag("entity-artwork-cell"),
                                    size = size / 2, shape = RectangleShape) {
                                    Box(Modifier.fillMaxSize().background(color.copy(alpha = .45f)))
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        TrackArtwork((artwork as? EntityCoverArt.Image)?.cover, CoverUse.Page, modifier, size, shape,
            placeholder = placeholder)
    }
}
