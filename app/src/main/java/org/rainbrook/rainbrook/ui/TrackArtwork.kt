package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.cover.*
import coil3.request.SuccessResult
import coil3.toBitmap
import androidx.compose.ui.platform.LocalDensity
import org.rainbrook.rainbrook.R

@Composable
fun TrackArtwork(
    cover: Cover?,
    use: CoverUse,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
    shape: Shape = MaterialTheme.shapes.small,
    colorFilter: ColorFilter? = null,
    side: Int? = null,
    placeholder: @Composable () -> Unit = {
        Icon(painterResource(R.drawable.sensors_default), null,
            modifier = Modifier.size(size), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    },
) {
    val context = LocalContext.current
    val loader = remember(context) { CoverLoader.get(context) }
    val density = LocalDensity.current
    val pixels = side ?: coverSide(with(density) { size.roundToPx() })
    val bitmap by produceState<Bitmap?>(null, cover, pixels, use, loader) {
        value = null
        if (cover == null) return@produceState
        val result = loader.execute(coverRequest(context, cover, pixels, use))
        value = (result as? SuccessResult)?.image?.toBitmap()
    }
    Box(modifier.size(size).clip(shape)) {
        val loaded = bitmap
        if (loaded == null) placeholder() else Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().clip(shape),
            colorFilter = colorFilter,
        )
    }
}

/** The logo shape in the entity color, for an item with no image (musicindex ADR 0021 R-ART-2). */
@Composable
internal fun MarkPlaceholder(entity: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.mark_shape), null,
            modifier = Modifier.fillMaxSize(.65f), tint = entity.copy(alpha = .45f))
    }
}
