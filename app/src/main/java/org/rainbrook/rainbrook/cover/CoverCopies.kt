package org.rainbrook.rainbrook.cover

import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Size
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

private const val MISSING_MILLIS = 60 * 60 * 1000L
private const val CONNECTION_PAUSE_MILLIS = 5 * 60 * 1000L

internal class CoverCopies(private val clock: () -> Long) {
    enum class Result { Copy, Original }
    data class Variant(val address: String, val memoryCacheKeyExtras: Map<String, String>)

    private val missingUntil = mutableMapOf<String, Long>()
    private val failures = mutableMapOf<String, Long>()
    private val results = mutableMapOf<Variant, Result>()
    private val waitingViews = MutableStateFlow<Map<String, Int>>(emptyMap())
    private var connectionErrors = 0
    private var pausedUntil: Long? = null

    @Synchronized fun allows(address: String, previousFailures: Long? = null): Boolean {
        if (previousFailures != null && previousFailures != failureCount(address)) return false
        val now = clock()
        if (pausedUntil?.let { now < it } == true) return false
        if (missingUntil[address]?.let { now < it } == true) return false
        missingUntil.remove(address)
        return true
    }

    @Synchronized fun httpAnswer(address: String, status: Int) {
        connectionErrors = 0
        if (status == 404) missingUntil[address] = clock() + MISSING_MILLIS
        if (status !in 200..299 && status != 304) downloadFailed(address)
    }

    @Synchronized fun connectionError(address: String) {
        downloadFailed(address)
        connectionErrors = minOf(connectionErrors + 1, 3)
        if (connectionErrors == 3) pausedUntil = clock() + CONNECTION_PAUSE_MILLIS
    }

    @Synchronized fun failureCount(address: String): Long = failures[address] ?: 0L

    @Synchronized fun downloadFailed(address: String) {
        failures[address] = failureCount(address) + 1
    }

    @Synchronized fun lastResult(variant: Variant): Result? = results[variant]

    @Synchronized fun loaded(variant: Variant, result: Result) {
        results[variant] = result
    }

    suspend fun awaitView(address: String) {
        waitingViews.first { address in it }
    }

    suspend fun <T> withWaitingView(address: String, load: suspend () -> T): T {
        waitingViews.update { it + (address to (it.getOrDefault(address, 0) + 1)) }
        try {
            return load()
        } finally {
            waitingViews.update {
                val count = it.getValue(address)
                if (count == 1) it - address else it + (address to (count - 1))
            }
        }
    }
}

internal class CoverCopyInterceptor(
    private val copies: CoverCopies,
    private val imageCache: () -> String?,
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        if (request.extras[refreshKey] == true) return chain.proceed()
        val early = request.extras[earlyLoadKey] != null
        val input = request.extras[coverInputKey]
        if (input == null) {
            if (early) throw IOException("The cover has no copy address.")
            return chain.proceed()
        }
        val address = coverCopyAddress(input.cover, input.side, imageCache())
        if (address == null) {
            if (early) throw IOException("The cover has no copy address.")
            return chain.proceed()
        }
        val failureCount = copies.failureCount(address)
        val variant = CoverCopies.Variant(address, request.memoryCacheKeyExtras)
        val last = copies.lastResult(variant)
        if (!early && last == CoverCopies.Result.Original) {
            val memoryRequest = request.newBuilder()
                .diskCachePolicy(CachePolicy.DISABLED)
                .networkCachePolicy(CachePolicy.DISABLED)
                .apply { extras[cacheOnlyKey] = true }
                .build()
            val cached = chain.withRequest(memoryRequest).proceed()
            if (cached is SuccessResult) return cached
        }

        val side = coverCopySide(input.side)
        val copyRequest = request.newBuilder()
            .data(address)
            .memoryCacheKeyExtra("coverSide", side.toString())
            .apply {
                extras[copyDownloadKey] = true
                extras[copyFailureCountKey] = failureCount
            }
            .build()
        val copyChain = chain.withRequest(copyRequest).withSize(Size(side, side))
        suspend fun tryCopy(cacheOnly: Boolean): ImageResult {
            currentCoroutineContext().ensureActive()
            val attempt = if (cacheOnly) copyChain.withRequest(copyRequest.newBuilder()
                .networkCachePolicy(CachePolicy.DISABLED)
                .apply { extras[cacheOnlyKey] = true }
                .build()) else copyChain
            return attempt.proceed().also {
                if (it is SuccessResult) copies.loaded(variant, CoverCopies.Result.Copy)
            }
        }

        val result = when {
            !copies.allows(address) -> tryCopy(cacheOnly = true)
            early -> tryCopy(cacheOnly = false)
            else -> copies.withWaitingView(address) { tryCopy(cacheOnly = false) }
        }
        if (early || result is SuccessResult) return result

        currentCoroutineContext().ensureActive()
        val original = chain.proceed()
        if (original is SuccessResult) copies.loaded(variant, CoverCopies.Result.Original)
        return original
    }
}
