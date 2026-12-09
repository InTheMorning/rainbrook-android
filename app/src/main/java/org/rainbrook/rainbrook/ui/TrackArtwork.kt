package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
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
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.google.common.util.concurrent.MoreExecutors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.rainbrook.rainbrook.R

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TrackArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
    shape: Shape = MaterialTheme.shapes.small,
    colorFilter: ColorFilter? = null,
    placeholder: @Composable () -> Unit = {
        Icon(painterResource(R.drawable.sensors_default), null,
            modifier = Modifier.size(size), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    },
) {
    val context = LocalContext.current
    val loader = remember(context) { DataSourceBitmapLoader.Builder(context).build() }
    val bitmap by produceState<Bitmap?>(null, url, loader) {
        value = null
        if (url == null) return@produceState
        val future = runCatching { loader.loadBitmap(url.toUri()) }.getOrNull() ?: return@produceState
        value = suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { future.cancel(true) }
            future.addListener({
                continuation.resume(runCatching { future.get() }.getOrNull())
            }, MoreExecutors.directExecutor())
        }
    }
    Box(modifier.size(size).clip(shape)) {
        placeholder()
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(shape),
                colorFilter = colorFilter,
            )
        }
    }
}
