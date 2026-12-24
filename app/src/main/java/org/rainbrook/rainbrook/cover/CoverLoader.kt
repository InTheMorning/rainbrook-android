@file:OptIn(coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.InternalCoilApi::class)

package org.rainbrook.rainbrook.cover

import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.*
import coil3.request.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.rainbrook.rainbrook.RainbrookApplication

/** The one cover loader of the process. Two loaders must not share one disk folder. */
object CoverLoader {
    @Volatile private var shared: ImageLoader? = null
    @Volatile internal var testLoader: ImageLoader? = null

    fun get(context: Context): ImageLoader = testLoader ?: shared ?: synchronized(this) {
        val application = context.applicationContext
        shared ?: createCoverLoader(application, imageCache = {
            (application as? RainbrookApplication)?.node?.services?.value?.imageCache
        }).also { shared = it }
    }
}

internal enum class ArtworkLoad { Pending, Missing, Image }

internal suspend fun retryPlaybackArtwork(
    loads: Flow<ArtworkLoad>,
    networkReturns: StateFlow<Long>,
    restart: () -> Unit,
) {
    val intervals = listOf(2_000L, 5_000L, 10_000L, 30_000L)
    var attempt = 0
    var lastReturn = networkReturns.value
    loads.combine(networkReturns, ::Pair).collectLatest { (load, networkReturn) ->
        val networkReturned = networkReturn != lastReturn
        lastReturn = networkReturn
        if (networkReturned) {
            attempt = 0
            if (load != ArtworkLoad.Image) restart()
        } else if (load == ArtworkLoad.Missing) {
            val interval = intervals.getOrNull(attempt) ?: return@collectLatest
            delay(interval)
            attempt++
            restart()
        }
    }
}

private const val STALE_MILLIS = 7L * 24 * 60 * 60 * 1000

fun createCoverLoader(
    context: Context,
    folder: File = File(context.cacheDir, "covers"),
    memoryBytes: Long = 64L * 1024 * 1024,
    diskBytes: Long = 200_000_000,
    clock: () -> Long = System::currentTimeMillis,
    byteLimit: Long = 41_943_040,
    mainContext: kotlin.coroutines.CoroutineContext = Dispatchers.Main.immediate,
    imageCache: () -> String? = { null },
    copyTimeoutMillis: Long = 2_000,
): ImageLoader {
    val disk = DiskCache.Builder().directory(folder.toOkioPath()).maxSizeBytes(diskBytes).build()
    val stale = StaleCoverInterceptor(disk, clock)
    val copies = CoverCopies(clock)
    return ImageLoader.Builder(context.applicationContext)
        .mainCoroutineContext(mainContext)
        .memoryCache { MemoryCache.Builder().maxSizeBytes(memoryBytes).build() }
        .diskCache(disk)
        .components {
            add(CoverCopyInterceptor(copies, imageCache))
            add(stale)
            if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
            add(NetworkFetcher.Factory(
                // [CoverNetworkClient] owns the limit of downloads, so OkHttp has no limit of its own.
                networkClient = { CoverNetworkClient(OkHttpClient.Builder().dispatcher(Dispatcher().apply {
                    maxRequests = Int.MAX_VALUE
                    maxRequestsPerHost = Int.MAX_VALUE
                }).build(), clock, byteLimit, copies, copyTimeoutMillis) },
                cacheStrategy = { CoverCacheStrategy(disk) },
                concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
            ))
        }.build().also { stale.loader = it }
}

/**
 * Stores each cover with status 200, also without `Cache-Control`, and gives it at any age.
 * [StaleCoverInterceptor] asks the host again. The default strategy of Coil also stores 404 and ignores `no-store`.
 */
internal class CoverCacheStrategy(private val disk: DiskCache) : CacheStrategy {
    override suspend fun read(cacheResponse: NetworkResponse, networkRequest: NetworkRequest, options: Options) =
        CacheStrategy.ReadResult(cacheResponse)

    override suspend fun write(cacheResponse: NetworkResponse?, networkRequest: NetworkRequest,
        networkResponse: NetworkResponse, options: Options): CacheStrategy.WriteResult {
        val key = options.diskCacheKey ?: networkRequest.url
        val noStore = networkResponse.headers.asMap().filterKeys { it.equals("Cache-Control", true) }
            .values.flatten().flatMap { it.split(',') }
            .any { it.trim().substringBefore('=').trim().equals("no-store", true) }
        if (noStore && networkResponse.code in listOf(200, 304)) {
            disk.remove(key)
            return CacheStrategy.WriteResult.DISABLED
        }
        val stored = cacheResponse ?: networkRequest.extras[storedKey]
        if (networkResponse.code == 304 && stored != null) {
            // The cache can remove the file during the request. An entry with only new headers has an empty cover.
            (disk.openSnapshot(key) ?: return CacheStrategy.WriteResult.DISABLED).close()
            val headers = stored.headers.newBuilder()
            networkResponse.headers.asMap().forEach { (name, values) -> headers[name] = values }
            return CacheStrategy.WriteResult(networkResponse.copy(code = 200, headers = headers.build(), body = null))
        }
        if (networkResponse.code != 200) return CacheStrategy.WriteResult.DISABLED
        return CacheStrategy.WriteResult(networkResponse)
    }
}

/** Asks the host one time in the process for a newer file, after a cover older than 7 days came from the disk. */
private class StaleCoverInterceptor(private val disk: DiskCache, private val clock: () -> Long) : Interceptor {
    lateinit var loader: ImageLoader
    private val refreshed = ConcurrentHashMap.newKeySet<String>()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val result = chain.proceed()
        val request = chain.request
        if (result !is SuccessResult || result.dataSource != DataSource.DISK ||
            request.extras[refreshKey] == true || request.extras[cacheOnlyKey] == true) return result
        val address = request.data.toString()
        val stored = withContext(Dispatchers.IO) {
            disk.openSnapshot(address)?.use { snapshot ->
                runCatching { disk.fileSystem.read(snapshot.metadata) { CacheNetworkResponse.readFrom(this) } }.getOrNull()
            }
        }
        if (stored != null && clock() - stored.responseMillis >= STALE_MILLIS && refreshed.add(address)) {
            val headers = NetworkHeaders.Builder()
            when {
                stored.headers["ETag"] != null -> headers["If-None-Match"] = stored.headers["ETag"]!!
                stored.headers["Last-Modified"] != null -> headers["If-Modified-Since"] = stored.headers["Last-Modified"]!!
            }
            // The decode closes its snapshot before the refresh starts.
            fun enqueue() = loader.enqueue(request.newBuilder()
                .memoryCachePolicy(CachePolicy.WRITE_ONLY)
                .diskCachePolicy(CachePolicy.WRITE_ONLY)
                .httpHeaders(headers.build())
                .apply { extras[refreshKey] = true; extras[storedKey] = stored }
                .target(null)
                .listener(null)
                .build())
            val early = request.extras[earlyLoadKey]
            val check = if (early == null) enqueue() else early.startCheck(::enqueue)
            if (check == null) {
                refreshed.remove(address)
            } else {
                check.job.invokeOnCompletion { cause ->
                    if (cause is CancellationException) refreshed.remove(address)
                }
            }
        }
        return result
    }
}
