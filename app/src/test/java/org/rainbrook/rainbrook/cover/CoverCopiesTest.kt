package org.rainbrook.rainbrook.cover

import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import androidx.media3.common.MediaMetadata
import coil3.BitmapImage
import coil3.DrawableImage
import coil3.Extras
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.network.NetworkRequest
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.ScaleDrawable
import com.sun.net.httpserver.HttpExchange
import java.io.File
import java.net.URI
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.player.queueMediaItem
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.CoverSide
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.coverAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CoverCopiesTest {
    @get:Rule val temporary = TemporaryFolder()
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var originals: CoverTestServer
    private lateinit var cache: CoverTestServer
    private lateinit var folder: File
    private lateinit var loader: ImageLoader
    private val paths = CopyOnWriteArrayList<String>()
    private val release = CountDownLatch(1)
    @Volatile private var base: String? = null
    @Volatile private var now = 1_000_000L

    @Before fun setup() {
        val first = temporary.newFile("first.webp").apply { writeBytes(stillCoverWebp) }
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(first)).recycle()
        originals = CoverTestServer { answer(it) }
        cache = CoverTestServer { exchange ->
            paths += exchange.requestURI.rawPath
            answer(exchange)
        }
        base = cache.cover("/art").url
        folder = temporary.newFolder()
        loader = newLoader()
    }

    @After fun cleanup() {
        release.countDown()
        loader.shutdown()
        cache.close()
        originals.close()
    }

    @Test fun indexCoverLoadsOnlyTheCopyAtTheBindingAddress() = runBlocking {
        val cover = originals.cover()
        val result = success(request(cover, side = 1024))
        val address = expected(cover, CoverSide.PX512)
        assertEquals(address, result.request.data)
        assertEquals("512", result.memoryCacheKey?.extras?.get("coverSide"))
        assertEquals(listOf(URI(address).rawPath), paths)
        assertEquals(0, originals.requests.get())
        assertEquals(DataSource.MEMORY_CACHE, success(request(cover, side = 512)).dataSource)
        assertEquals(1, cache.requests.get())
    }

    @Test fun privateAndRelayCoversBypassTheImageCacheInViewsAndSystemControls() = runBlocking {
        val session = CoverBitmapLoader(context, loader)
        for (source in listOf(CoverSource.PrivateFeed, CoverSource.Relay)) {
            val cover = originals.cover("/view-$source").copy(source = source)
            assertEquals(cover.url, success(request(cover)).request.data)
            val metadata = MediaMetadata.Builder()
                .setArtworkUri(android.net.Uri.parse(originals.cover("/session-$source").url))
                .setExtras(coverExtras(source))
                .build()
            val bitmap = session.loadBitmapFromMetadata(metadata)!!.get(10, TimeUnit.SECONDS)
            assertEquals(Color.RED, bitmap.getPixel(0, 0))
        }
        val private = originals.cover("/queue-private")
        val metadata = queueMediaItem(queueItem("private:00000000-0000-0000-0000-000000000003", private.url)).mediaMetadata
        assertEquals(CoverSource.PrivateFeed, metadata.coverSource())
        session.loadBitmapFromMetadata(metadata)!!.get(10, TimeUnit.SECONDS)
        assertEquals(0, cache.requests.get())
        assertEquals(5, originals.requests.get())
    }

    @Test fun copySideUsesTheSmallestAvailableSize() {
        val cover = originals.cover()
        for (side in listOf(1, 192, 193, 512, 513, 2000)) {
            val size = if (side <= 192) CoverSide.PX192 else CoverSide.PX512
            assertEquals(expected(cover, size), coverCopyAddress(cover, side, base))
        }
    }

    @Test fun absentAndInvalidImageCacheAddressesGiveNoCopyAddress() {
        val cover = originals.cover()
        for (imageCache in listOf(null, "", "invalid")) {
            assertNull(coverCopyAddress(cover, 192, imageCache))
        }
    }

    @Test fun a404SuppressesTheCopyForOneHour() = runBlocking {
        val cover = originals.cover()
        cache.respond = { answer(it, 404) }
        assertEquals(cover.url, success(request(cover)).request.data)
        assertEquals(1, originals.requests.get())
        now += 3_599_999L
        loader.memoryCache!!.clear()
        assertEquals(cover.url, success(request(cover)).request.data)
        assertEquals(1, cache.requests.get())
        now++
        loader.memoryCache!!.clear()
        cache.respond = { answer(it) }
        assertEquals(expected(cover), success(request(cover)).request.data)
        assertEquals(2, cache.requests.get())
    }

    @Test fun a404SuppressesTheCopyWhenTheViewCancelsBeforeResuming() = runBlocking {
        cache.respond = { answer(it, 404) }
        val address = expected(originals.cover())
        val copies = CoverCopies { now }
        val client = CoverNetworkClient(OkHttpClient(), { now }, 1_000, copies, 5_000)
        val request = NetworkRequest(address, extras = Extras.Builder()
            .apply { this[copyDownloadKey] = true }
            .build())
        val answerQueued = CountDownLatch(1)
        val resumeAnswer = CountDownLatch(1)
        val dispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                Dispatchers.Default.dispatch(context) {
                    answerQueued.countDown()
                    resumeAnswer.await(10, TimeUnit.SECONDS)
                    block.run()
                }
            }
        }
        val view = launch(dispatcher, start = CoroutineStart.UNDISPATCHED) {
            client.executeRequest(request) { fail("The canceled view received the answer.") }
        }
        try {
            assertTrue(answerQueued.await(10, TimeUnit.SECONDS))
            view.cancel()
        } finally {
            resumeAnswer.countDown()
        }
        view.join()
        assertFalse(copies.allows(address))
    }

    @Test fun twoViewsOfOneCopyWaitForOneHeaderTimeout() = runBlocking(Dispatchers.IO) {
        loader.shutdown()
        loader.diskCache!!.shutdown()
        loader = newLoader(timeoutMillis = 1_000)
        val entered = CountDownLatch(1)
        cache.respond = {
            entered.countDown()
            release.await(20, TimeUnit.SECONDS)
        }
        val cover = originals.cover()
        val request = request(cover).newBuilder().fetcherCoroutineContext(Dispatchers.IO).build()
        val first = async(start = CoroutineStart.UNDISPATCHED) { success(request) }
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        val second = async(start = CoroutineStart.UNDISPATCHED) { success(request) }
        assertEquals(cover.url, first.await().request.data)
        assertEquals(cover.url, second.await().request.data)
        assertEquals(1, cache.requests.get())

        loader.memoryCache!!.clear()
        cache.respond = { answer(it) }
        assertEquals(expected(cover), success(request).request.data)
        assertEquals(2, cache.requests.get())
    }

    @Test fun theStillAndLargerViewsKeepSeparateResultsForTheSameCopyAddress() = runBlocking {
        for ((path, side, animate) in listOf(Triple("/still", 512, false), Triple("/larger", 1024, true))) {
            val cover = originals.cover(path)
            val animatedView = request(cover, side = 512)
            cache.respond = { answer(it, 503) }
            val original = success(animatedView)
            assertEquals(cover.url, original.request.data)
            assertNotNull(original.memoryCacheKey)

            cache.respond = { answer(it) }
            val otherView = coverRequest(context, cover, side, CoverUse.Page, animate)
            assertEquals(expected(cover, CoverSide.PX512), success(otherView).request.data)

            val again = success(animatedView)
            assertEquals(cover.url, again.request.data)
            assertEquals(DataSource.MEMORY_CACHE, again.dataSource)
        }
    }

    @Test fun theCopyCallTimeoutCoversHeadersAndBodyWhenDownloadsFinishInTheBackground() = runBlocking {
        for (finishDownload in listOf(false, true)) {
            for (headers in listOf(false, true)) {
                cache.respond = { exchange ->
                    if (headers) {
                        exchange.sendResponseHeaders(200, stillCoverWebp.size.toLong())
                        exchange.responseBody.write(stillCoverWebp, 0, 1)
                        exchange.responseBody.flush()
                    }
                    release.await(20, TimeUnit.SECONDS)
                }
                val cover = originals.cover("/timeout-$finishDownload-$headers")
                val request = request(cover).newBuilder()
                    .apply { extras[finishDownloadKey] = finishDownload }
                    .build()
                assertEquals(cover.url, withTimeout(5_000) { success(request) }.request.data)
            }
        }
        assertEquals(4, cache.requests.get())
        assertEquals(4, originals.requests.get())
    }

    @Test fun threeConnectionErrorsPauseCopiesForFiveMinutes() = runBlocking {
        cache.respond = { release.await(20, TimeUnit.SECONDS) }
        repeat(3) { assertOriginal("/timeout-$it") }
        cache.respond = { answer(it) }
        assertOriginal("/paused")
        now += 299_999L
        assertOriginal("/still-paused")
        assertEquals(3, cache.requests.get())
        assertEquals(5, originals.requests.get())
        now++
        val cover = originals.cover("/resumed")
        assertEquals(expected(cover), success(request(cover)).request.data)
        assertEquals(4, cache.requests.get())
    }

    @Test fun anHttpErrorAndSlowBodiesDoNotContinueASequenceOfConnectionErrors() = runBlocking {
        cache.respond = { release.await(20, TimeUnit.SECONDS) }
        repeat(2) { assertOriginal("/timeout-before-$it") }
        cache.respond = { answer(it, 503) }
        assertOriginal("/http-answer")
        cache.respond = { release.await(20, TimeUnit.SECONDS) }
        repeat(2) { assertOriginal("/timeout-after-$it") }
        cache.respond = {
            it.sendResponseHeaders(200, stillCoverWebp.size.toLong())
            it.responseBody.write(stillCoverWebp, 0, 1)
            it.responseBody.flush()
            release.await(20, TimeUnit.SECONDS)
        }
        repeat(3) { assertOriginal("/slow-body-$it") }
        cache.respond = { answer(it) }
        val cover = originals.cover("/after-slow-bodies")
        assertEquals(expected(cover), success(request(cover)).request.data)
        assertEquals(9, cache.requests.get())
    }

    @Test fun aCanceledViewDoesNotLoadTheOriginalOrCountAsAConnectionError() = runBlocking {
        for (finishDownload in listOf(false, true)) {
            repeat(3) { index ->
                val entered = CountDownLatch(1)
                cache.respond = {
                    entered.countDown()
                    release.await(20, TimeUnit.SECONDS)
                }
                val request = request(originals.cover("/cancel-$finishDownload-$index")).newBuilder()
                    .apply { extras[finishDownloadKey] = finishDownload }
                    .build()
                val view = launch(Dispatchers.Default) { loader.execute(request) }
                assertTrue(entered.await(10, TimeUnit.SECONDS))
                view.cancelAndJoin()
            }
        }
        assertEquals(0, originals.requests.get())
        cache.respond = { answer(it) }
        val cover = originals.cover("/after-cancel")
        assertEquals(expected(cover), success(request(cover)).request.data)
    }

    @Test fun aChangeOfImageCacheAppliesToTheNextRequest() = runBlocking {
        base = null
        assertOriginal("/no-cache")
        assertEquals(0, cache.requests.get())
        base = cache.cover("/new").url
        val cover = originals.cover("/no-cache")
        assertEquals(expected(cover), success(request(cover)).request.data)
        assertEquals(1, cache.requests.get())
        assertEquals(1, originals.requests.get())
    }

    @Test fun stillAndAnimatedWebpUseTheExistingDecoders() = runBlocking {
        assertTrue(success(request(originals.cover("/still"))).image is BitmapImage)
        cache.respond = { answer(it, bytes = animatedCoverWebp) }
        val cover = originals.cover("/animated")
        val drawable = (success(request(cover)).image as DrawableImage).drawable as ScaleDrawable
        assertTrue(drawable.child is AnimatedImageDrawable)
        val still = success(coverRequest(context, cover, 192, CoverUse.Page, animate = false)).image as BitmapImage
        assertEquals(Color.RED, still.bitmap.getPixel(0, 0))
        assertEquals(2, cache.requests.get())
        assertEquals(0, originals.requests.get())
    }

    @Test fun rawIndexTextReachesTheBindingThroughArtworkAndQueueMetadata() = runBlocking {
        val covers = listOf("/trailing ", "/space in path", "/café").map(originals::cover)
        for (cover in covers) {
            val own = EntityArtworkInput.publisherArtist(cover.url, null).resolve() as EntityCoverArt.Image
            val candidate = EntityArtworkInput.namedArtist(listOf(cover.url)).resolve() as EntityCoverArt.Image
            val queued = queueMediaItem(queueItem("feed", cover.url)).mediaMetadata.shownTrack().cover
            for (through in listOf(own.cover, candidate.cover, queued)) {
                assertEquals(cover, through)
                val request = request(requireNotNull(through))
                assertEquals(cover.url.trim(), request.data)
                assertEquals(expected(cover), success(request).request.data)
            }
        }
        assertEquals(covers.map { URI(expected(it)).rawPath }, paths)
        assertEquals(0, originals.requests.get())
    }

    @Test fun aCopyInTheDiskCacheShowsWithBothServersStopped() = runBlocking {
        val cover = originals.cover("/cached")
        assertEquals(expected(cover), success(request(cover)).request.data)
        cache.respond = { release.await(20, TimeUnit.SECONDS) }
        repeat(3) { assertOriginal("/pause-$it") }
        cache.close()
        originals.close()
        loader.memoryCache!!.clear()
        val result = success(request(cover))
        assertEquals(expected(cover), result.request.data)
        assertEquals(DataSource.DISK, result.dataSource)
        assertEquals(4, cache.requests.get())
        assertEquals(3, originals.requests.get())
    }

    @Test fun aNewLoaderShowsTheDiskCopyDuringAPauseWithNoRequest() = runBlocking {
        val cover = originals.cover("/cached")
        assertEquals(expected(cover), success(request(cover)).request.data)
        loader.shutdown()
        loader.diskCache!!.shutdown()
        loader = newLoader()

        cache.respond = { release.await(20, TimeUnit.SECONDS) }
        repeat(3) { assertOriginal("/pause-$it") }

        val result = success(request(cover))
        assertEquals(expected(cover), result.request.data)
        assertEquals(DataSource.DISK, result.dataSource)
        assertEquals(true, result.request.extras[cacheOnlyKey])
        assertEquals(4, cache.requests.get())
        assertEquals(3, originals.requests.get())
    }

    private fun newLoader(timeoutMillis: Long = 350) = createCoverLoader(context, folder, clock = { now },
        mainContext = Dispatchers.Default, imageCache = { base }, copyTimeoutMillis = timeoutMillis)

    private fun expected(cover: Cover, side: CoverSide = CoverSide.PX192) =
        coverAddress(requireNotNull(base), cover.url, side)

    private fun request(cover: Cover, side: Int = 192) = coverRequest(context, cover, side, CoverUse.Page)

    private suspend fun success(request: ImageRequest): SuccessResult = when (val result = loader.execute(request)) {
        is SuccessResult -> result
        is coil3.request.ErrorResult -> throw AssertionError("The cover did not load.", result.throwable)
    }

    private suspend fun assertOriginal(path: String) {
        val cover = originals.cover(path)
        assertEquals(cover.url, success(request(cover)).request.data)
    }

    private fun answer(exchange: HttpExchange, status: Int = 200, bytes: ByteArray = stillCoverWebp) {
        if (status == 200) {
            exchange.responseHeaders.set("Content-Type", "image/webp")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.write(bytes)
        } else {
            exchange.sendResponseHeaders(status, -1)
        }
    }

    private fun queueItem(feedGuid: String, cover: String) = QueueItem(
        group = MediumGroup.MUSIC, id = "id", feedGuid = feedGuid, trackGuid = "track", title = "Title", artist = null, imageUrl = cover,
        audioUrl = originals.cover("/audio.mp3").url, candidates = emptyList(), durationSeconds = null,
        isExplicit = false,
        versions = emptyList(),
    )
}

internal val stillCoverWebp: ByteArray = Base64.getDecoder().decode(
    "UklGRhwAAABXRUJQVlA4TA8AAAAvB8ABAAcQ/Y/+ByKi/wEA",
)

private val animatedCoverWebp: ByteArray = Base64.getDecoder().decode(
    "UklGRoQAAABXRUJQVlA4WAoAAAACAAAABwAABwAAQU5JTQYAAAAAAAAAAABBTk1GKAAAAAAAAAAAAAcAAAcAAGQAAAJWUDhMDwAAAC8HwAEABxD9" +
        "j/4HIqL/AQBBTk1GKAAAAAAAAAAAAAcAAAcAAGQAAABWUDhMDwAAAC8HwAEABxDR//4HIqL/AQA=",
)
