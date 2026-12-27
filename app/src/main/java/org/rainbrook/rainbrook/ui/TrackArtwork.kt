package org.rainbrook.rainbrook.ui

import android.annotation.SuppressLint
import android.graphics.drawable.Animatable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.cover.*
import coil3.request.transformations
import coil3.DrawableImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImageModelEqualityDelegate
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalAsyncImageModelEqualityDelegate
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.useExistingImageAsPlaceholder
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.PlaybackService
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/** The art radius: 6 % of the edge, rounded to a full dp, with a minimum of 4 dp (musicindex ADR 0021 R-ART-4 item 5). */
internal fun artShape(edge: Dp) = RoundedCornerShape((edge.value * .06f).roundToInt().coerceAtLeast(4).dp)

internal val TrackArtworkAnimated = SemanticsPropertyKey<Boolean>("TrackArtworkAnimated")

@Composable
@OptIn(ExperimentalCoilApi::class)
@SuppressLint("UnusedBoxWithConstraintsScope")
fun TrackArtwork(
    cover: Cover?,
    use: CoverUse,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
    shape: Shape = artShape(size),
    colorFilter: ColorFilter? = null,
    side: Int? = null,
    animate: Boolean = true,
    thenOriginal: Boolean = false,
    blurred: Boolean = false,
    onFailure: () -> Unit = {},
    placeholder: @Composable () -> Unit = {
        // The iPhone glyph has a space of 10 pt at each side of a cover of 52 pt, and the Material glyph has its own space.
        Box(Modifier.size(size), Alignment.Center) {
            Icon(painterResource(R.drawable.radio_default), null, Modifier.size(size * .73f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },
) {
    val artworkModifier = modifier.size(size).clip(shape)
    if (cover == null) {
        Box(artworkModifier.testTag("track-artwork-placeholder")) { placeholder() }
        return
    }
    val context = LocalContext.current
    val loader = remember(context) { CoverLoader.get(context) }
    val density = LocalDensity.current
    val requestedSide = side ?: coverSide(with(density) { size.roundToPx() })
    val pixels = if (thenOriginal) requestedSide.coerceAtLeast(512) else requestedSide
    val canAnimate = rememberCoverAnimation(animate)
    val request = remember(context, cover, pixels, use, canAnimate, blurred) {
        coverRequest(context, cover, pixels, use, canAnimate).newBuilder()
            .useExistingImageAsPlaceholder(true)
            .apply { extras[finishDownloadKey] = true }
            .apply { if (blurred) transformations(BlurredCover) }
            .build()
    }
    var firstCopy by remember(request, thenOriginal) { mutableStateOf<AsyncImagePainter.State.Success?>(null) }
    val displayedRequest = remember(request, firstCopy != null) {
        if (firstCopy == null) request else request.newBuilder()
            .apply { extras[coverInputKey] = null }
            .build()
    }
    var animation by remember { mutableStateOf<Animatable?>(null) }
    CompositionLocalProvider(
        LocalAsyncImageModelEqualityDelegate provides AsyncImageModelEqualityDelegate.AllProperties,
    ) {
        val painter = rememberAsyncImagePainter(
            model = displayedRequest,
            imageLoader = loader,
            contentScale = ContentScale.Crop,
            transform = { state ->
                if (state is AsyncImagePainter.State.Error) firstCopy ?: state else state
            },
            onState = { state ->
                when (state) {
                    is AsyncImagePainter.State.Success -> {
                        animation = (state.result.image as? DrawableImage)?.drawable as? Animatable
                        if (thenOriginal && firstCopy == null && state.result.request.extras[copyDownloadKey] == true) {
                            firstCopy = state
                        }
                    }
                    is AsyncImagePainter.State.Error -> {
                        animation = null
                        onFailure()
                    }
                    else -> Unit
                }
            },
        )
        if (use == CoverUse.Playback) {
            LaunchedEffect(painter, cover) {
                val loads = painter.state.map {
                    when (it) {
                        is AsyncImagePainter.State.Error -> ArtworkLoad.Missing
                        is AsyncImagePainter.State.Success -> ArtworkLoad.Image
                        else -> ArtworkLoad.Pending
                    }
                }
                retryPlaybackArtwork(loads, PlaybackService.artworkNetworkReturns, painter::restart)
            }
        }
        SideEffect {
            if (!canAnimate) animation?.stop()
        }
        // Coil checks the memory cache before this content composes during layout.
        BoxWithConstraints(artworkModifier) {
            val state by painter.state.collectAsState()
            if (state.painter == null) {
                Box(Modifier.testTag("track-artwork-placeholder")) { placeholder() }
            } else {
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().testTag("track-artwork-image").semantics {
                        if (state is AsyncImagePainter.State.Success) {
                            this[TrackArtworkAnimated] = animation != null
                        }
                    },
                    colorFilter = colorFilter,
                )
            }
        }
    }
}

@Composable
internal fun rememberCoverAnimation(animate: Boolean = true): Boolean {
    if (!animate) return false
    val reduceMotion = rememberReduceMotion()
    val powerSaveMode = rememberPowerSaveMode()
    return !reduceMotion && !powerSaveMode
}

/** The logo shape in the entity color, for an item with no image (musicindex ADR 0021 R-ART-2). */
@Composable
internal fun MarkPlaceholder(entity: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.mark_shape), null,
            modifier = Modifier.fillMaxSize(), tint = entity.copy(alpha = .45f))
    }
}
