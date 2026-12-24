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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

internal fun EntityCoverArt.sizedCovers(size: Dp): List<SizedCover> = when (this) {
    is EntityCoverArt.Image -> listOf(SizedCover(cover, size))
    is EntityCoverArt.Mosaic -> cells.map { SizedCover(it, size / 2) }
    EntityCoverArt.Placeholder -> emptyList()
}

@Composable
internal fun EntityArtworkView(
    artwork: EntityCoverArt,
    size: Dp,
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    placeholder: @Composable () -> Unit,
) {
    var displayed by remember(artwork) { mutableStateOf(artwork) }
    when (val current = displayed) {
        is EntityCoverArt.Mosaic -> {
            val radius = (size.value * .06f).roundToInt().coerceAtLeast(4).dp
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(modifier.size(size).clip(RoundedCornerShape(radius))) {
                    Column(Modifier.fillMaxSize().testTag("entity-artwork-mosaic")) {
                        current.sizedCovers(size).chunked(2).forEach { cells ->
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                cells.forEach { (cover, cellSize) ->
                                    TrackArtwork(cover, CoverUse.Page,
                                        Modifier.weight(1f).fillMaxSize().testTag("entity-artwork-cell"),
                                        size = cellSize, shape = RectangleShape) {
                                        Box(Modifier.fillMaxSize().background(color.copy(alpha = .45f)))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        is EntityCoverArt.Image -> {
            val (cover, imageSize) = current.sizedCovers(size).single()
            TrackArtwork(cover, CoverUse.Page, modifier, imageSize, shape,
                onFailure = { displayed = current.next }, placeholder = placeholder)
        }
        EntityCoverArt.Placeholder -> TrackArtwork(null, CoverUse.Page, modifier, size, shape,
            placeholder = placeholder)
    }
}
