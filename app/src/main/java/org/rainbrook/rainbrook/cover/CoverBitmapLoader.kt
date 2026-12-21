@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.cover

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.datasource.DataSourceBitmapLoader
import coil3.ImageLoader
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.*

/** Gives the covers of the shared loader to the system controls. Media3 keeps the last cover itself. */
class CoverBitmapLoader(
    private val context: Context,
    private val loader: ImageLoader = CoverLoader.get(context),
) : BitmapLoader {
    private val decoder = DataSourceBitmapLoader.Builder(context).build()
    override fun supportsMimeType(mimeType: String) = decoder.supportsMimeType(mimeType)
    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = decoder.decodeBitmap(data)
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = load(Cover(uri.toString(), CoverSource.PrivateFeed))
    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        metadata.artworkData?.let { return decodeBitmap(it) }
        return metadata.artworkUri?.let { load(Cover(it.toString(), metadata.coverSource())) }
    }

    private fun load(cover: Cover): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                // A bitmap in software memory, as the Media3 loader gives. The system controls draw it in a different process.
                when (val result = loader.execute(coverRequest(context, cover, 512, CoverUse.Playback, animate = false)
                    .newBuilder().allowHardware(false).build())) {
                    is SuccessResult -> future.set(result.image.toBitmap())
                    is ErrorResult -> future.setException(result.throwable)
                }
            } catch (e: CancellationException) {
                future.cancel(false)
            } catch (e: Exception) {
                future.setException(e)
            } finally {
                scope.cancel()
            }
        }
        future.addListener({ if (future.isCancelled) scope.cancel() }, MoreExecutors.directExecutor())
        return future
    }
}
