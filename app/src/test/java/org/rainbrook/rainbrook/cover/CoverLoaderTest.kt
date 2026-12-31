package org.rainbrook.rainbrook.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import androidx.media3.common.MediaMetadata
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.DrawableImage
import coil3.BitmapImage
import coil3.network.CacheNetworkResponse
import coil3.request.*
import coil3.size.ScaleDrawable
import coil3.toBitmap
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import okio.ByteString.Companion.encodeUtf8
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.rainbrook.rainbrook.page.*
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(coil3.annotation.InternalCoilApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CoverLoaderTest {
    private lateinit var server: CoverTestServer
    private lateinit var folder: File
    private lateinit var context: Context
    private val loaders = mutableListOf<ImageLoader>()
    private val requests get() = server.requests
    @Volatile private var now = 1_000_000L
    private lateinit var png: ByteArray
    private var respond: (HttpExchange) -> Unit
        get() = server.respond
        set(value) { server.respond = value }

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        folder = Files.createTempDirectory("covers-test").toFile()
        png = image(Color.RED)
        // The first decode loads the JNI classes of Robolectric. If two threads do this together, the process can abort.
        val first = File(folder, "first.png").apply { writeBytes(png) }
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(first)).recycle()
        first.delete()
        server = CoverTestServer { answer(it) }
    }

    @After fun cleanup() {
        loaders.forEach { it.shutdown() }
        server.close()
        folder.deleteRecursively()
    }

    private fun image(color: Int, side: Int = 1400): ByteArray = ByteArrayOutputStream().use { output ->
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        output.toByteArray()
    }

    private fun answer(exchange: HttpExchange, status: Int = 200, bytes: ByteArray = png, length: Long = bytes.size.toLong()) {
        exchange.responseHeaders.add("Content-Type", "image/png")
        exchange.sendResponseHeaders(status, if (status == 304) -1 else length)
        if (status != 304) exchange.responseBody.write(bytes)
    }

    private fun loader(disk: Long = 200_000_000, bytes: Long = 41_943_040): ImageLoader =
        createCoverLoader(context, folder, diskBytes = disk, clock = { now }, byteLimit = bytes, mainContext = Dispatchers.Default).also { loaders += it }

    private fun request(path: String = "/cover", side: Int = 192, use: CoverUse = CoverUse.Page) =
        coverRequest(context, server.cover(path), side, use)
            .newBuilder().allowHardware(false).build()

    private suspend fun load(loader: ImageLoader, path: String = "/cover", side: Int = 192): SuccessResult {
        val result = loader.execute(request(path, side))
        if (result is ErrorResult) throw AssertionError("The cover load returned an error.", result.throwable)
        return result as SuccessResult
    }

    private suspend fun waitFor(condition: () -> Boolean) = withTimeout(10_000) {
        while (!condition()) delay(10)
    }

    @Test fun diskSurvivesLoaderRestartAndDecodeUsesSelectedSide() = runBlocking {
        val first = loader()
        assertEquals(listOf(192, 192, 512, 512, 1024, 1024), listOf(1, 192, 193, 512, 513, 2000).map(::coverSide))
        val side = coverSide((48 * 2.625).toInt())
        val bitmap = load(first, side = side).image.toBitmap()
        assertEquals(192, bitmap.width)
        assertEquals(192, bitmap.height)
        first.shutdown()
        load(loader())
        assertEquals(1, requests.get())
    }

    @Test fun noStoreUsesOnlyMemoryAndDirectiveComparisonIgnoresCase() = runBlocking {
        respond = { it.responseHeaders.add("Cache-Control", "public, No-StOrE"); answer(it) }
        val first = loader()
        load(first)
        assertNull(first.diskCache!!.openSnapshot(request().data.toString()))
        assertEquals(coil3.decode.DataSource.MEMORY_CACHE, load(first).dataSource)
        first.shutdown()
        load(loader())
        assertEquals(2, requests.get())
    }

    @Test fun concurrentSizesShareOneDownload() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        respond = { entered.countDown(); release.await(10, TimeUnit.SECONDS); answer(it) }
        val loader = loader()
        val first = async(Dispatchers.Default) { load(loader) }
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        val second = async(Dispatchers.Default) { load(loader, side = 512) }
        delay(100)
        release.countDown()
        first.await(); second.await()
        assertEquals(1, requests.get())
    }

    @Test fun canceledLeaderDoesNotCancelWaitingView() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        respond = { entered.countDown(); release.await(10, TimeUnit.SECONDS); answer(it) }
        val loader = loader()
        val first = async(Dispatchers.Default) { load(loader) }
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        val second = async(Dispatchers.Default) { load(loader) }
        delay(100)
        first.cancelAndJoin()
        release.countDown()
        second.await()
        assertEquals(2, requests.get())
    }

    @Test fun failuresAreNotCached() = runBlocking {
        val loader = loader()
        for (status in listOf(404, 500)) {
            respond = { answer(it, status) }
            assertTrue(loader.execute(request("/$status")) is ErrorResult)
            assertNull(loader.diskCache!!.openSnapshot(request("/$status").data.toString()))
            respond = { answer(it) }
            load(loader, "/$status")
        }
        assertEquals(4, requests.get())
    }

    @Test fun diskEvictsLeastRecentlyUsedFile() = runBlocking {
        val loader = loader(disk = (png.size * 2.5).toLong())
        load(loader, "/one"); load(loader, "/two")
        loader.memoryCache!!.clear()
        load(loader, "/one")
        load(loader, "/three")
        waitFor { loader.diskCache!!.size <= loader.diskCache!!.maxSize }
        assertNull(loader.diskCache!!.openSnapshot(request("/two").data.toString()))
        loader.diskCache!!.openSnapshot(request("/one").data.toString())!!.close()
    }

    @Test fun staleCoverReturnsBeforeConditional304AndUpdatesTime() = runBlocking {
        val loader = loader()
        respond = { it.responseHeaders.add("ETag", "v1"); answer(it) }
        load(loader)
        now += 8L * 24 * 60 * 60 * 1000
        loader.memoryCache!!.clear()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        var conditional: String? = null
        respond = {
            conditional = it.requestHeaders.getFirst("If-None-Match")
            entered.countDown(); release.await(10, TimeUnit.SECONDS)
            it.responseHeaders.add("X-Refresh", "yes")
            answer(it, 304)
        }
        // The server holds its answer for 10 seconds, so a load that waits for it fails here.
        assertEquals(Color.RED, withTimeout(5_000) { load(loader) }.image.toBitmap().getPixel(0, 0))
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        assertEquals("v1", conditional)
        release.countDown()
        waitFor { stored(loader)?.responseMillis == now }
        assertEquals(200, stored(loader)!!.code)
        assertEquals("v1", stored(loader)!!.headers["ETag"])
        assertEquals("yes", stored(loader)!!.headers["X-Refresh"])
        loader.memoryCache!!.clear()
        load(loader)
        assertEquals(2, requests.get())
    }

    // This function reads the file and opens no snapshot. Coil does not write an entry while a snapshot of it is open.
    private fun stored(loader: ImageLoader): coil3.network.NetworkResponse? {
        val disk = loader.diskCache!!
        val metadata = disk.directory / "${request().data.toString().encodeUtf8().sha256().hex()}.0"
        // The loader can delete the entry between a check and the read, so the read itself tells if the entry exists.
        return try {
            disk.fileSystem.read(metadata) { CacheNetworkResponse.readFrom(this) }
        } catch (_: java.io.FileNotFoundException) {
            null
        }
    }

    @Test fun a304WithNoFileOrWithNoStoreLeavesNoEntry() = runBlocking {
        for (noStore in listOf(false, true)) {
            val path = "/gone$noStore"
            val address = request(path).data.toString()
            val loader = loader()
            respond = { it.responseHeaders.add("ETag", "v1"); answer(it) }
            load(loader, path)
            now += 8L * 24 * 60 * 60 * 1000
            loader.memoryCache!!.clear()
            val refreshed = CountDownLatch(1)
            respond = {
                if (noStore) it.responseHeaders.add("Cache-Control", "no-store") else loader.diskCache!!.remove(address)
                answer(it, 304); refreshed.countDown()
            }
            load(loader, path)
            assertTrue(refreshed.await(10, TimeUnit.SECONDS))
            delay(300)
            assertNull(loader.diskCache!!.openSnapshot(address))
            loader.memoryCache!!.clear()
            respond = { answer(it) }
            load(loader, path)
            loader.shutdown()
        }
    }

    @Test fun stale200ReplacesFileAnd500KeepsFile() = runBlocking {
        for (status in listOf(200, 500)) {
            val loader = loader()
            respond = { it.responseHeaders.add("Last-Modified", "Wed, 02 Dec 2026 12:00:00 GMT"); answer(it) }
            load(loader)
            val old = stored(loader)!!.responseMillis
            now += 8L * 24 * 60 * 60 * 1000
            loader.memoryCache!!.clear()
            val complete = CompletableDeferred<Unit>()
            respond = {
                assertEquals("Wed, 02 Dec 2026 12:00:00 GMT", it.requestHeaders.getFirst("If-Modified-Since"))
                answer(it, status, image(Color.BLUE)); complete.complete(Unit)
            }
            assertEquals(Color.RED, load(loader).image.toBitmap().getPixel(0, 0))
            withTimeout(10_000) { complete.await() }
            if (status == 200) waitFor { stored(loader)?.responseMillis == now } else delay(300)
            assertEquals(if (status == 200) now else old, stored(loader)!!.responseMillis)
            loader.memoryCache!!.clear()
            assertEquals(if (status == 200) Color.BLUE else Color.RED, load(loader).image.toBitmap().getPixel(0, 0))
            loader.shutdown()
            folder.deleteRecursively(); folder.mkdirs()
        }
    }

    @Test fun staleNoStoreRemovesOldFileAndKeepsNewMemoryCover() = runBlocking {
        val loader = loader()
        load(loader)
        now += 8L * 24 * 60 * 60 * 1000
        loader.memoryCache!!.clear()
        respond = { it.responseHeaders.add("Cache-Control", "no-store"); answer(it, bytes = image(Color.BLUE)) }
        load(loader)
        waitFor { stored(loader) == null }
        waitFor { requests.get() == 2 }
        // The refresh writes memory after it removes the disk file.
        withTimeout(10_000) {
            while (load(loader).image.toBitmap().getPixel(0, 0) != Color.BLUE) delay(10)
        }
        assertEquals(2, requests.get())
    }

    @Test fun pageLimitLeavesPlaybackFreeAndCancellationReleasesPermit() = runBlocking {
        val release = CountDownLatch(1)
        val paths = CopyOnWriteArrayList<String>()
        respond = {
            paths += it.requestURI.path
            it.responseHeaders.add("Content-Type", "image/png")
            it.sendResponseHeaders(200, png.size.toLong())
            it.responseBody.write(png, 0, 16)
            it.responseBody.flush()
            if (it.requestURI.path != "/playback") release.await(10, TimeUnit.SECONDS)
            it.responseBody.write(png, 16, png.size - 16)
        }
        val loader = loader()
        val active = (1..6).map { i -> async(Dispatchers.Default) { load(loader, "/$i") } }
        waitFor { paths.size == 6 }
        val waiting = async(Dispatchers.Default) { load(loader, "/waiting") }
        val next = async(Dispatchers.Default) { load(loader, "/next") }
        delay(200)
        assertEquals(6, paths.size)
        assertTrue(loader.execute(request("/playback", use = CoverUse.Playback)) is SuccessResult)
        waiting.cancelAndJoin()
        active.first().cancelAndJoin()
        waitFor { paths.contains("/next") }
        release.countDown()
        active.drop(1).awaitAll(); next.await()
        assertFalse(paths.contains("/waiting"))
    }

    @Test fun cancelingQueuedFinishDownloadDoesNotHoldPagePermit() = runBlocking {
        val release = CountDownLatch(1)
        val paths = CopyOnWriteArrayList<String>()
        respond = {
            paths += it.requestURI.path
            it.responseHeaders.add("Content-Type", "image/png")
            it.sendResponseHeaders(200, png.size.toLong())
            it.responseBody.write(png, 0, 16)
            it.responseBody.flush()
            release.await(10, TimeUnit.SECONDS)
            it.responseBody.write(png, 16, png.size - 16)
        }
        val loader = loader()
        val active = (1..6).map { i -> async(Dispatchers.Default) { load(loader, "/$i") } }
        waitFor { paths.size == 6 }

        val waitingRequest = request("/waiting").newBuilder().apply {
            extras[finishDownloadKey] = true
        }.build()
        val waiting = async(Dispatchers.Default) { loader.execute(waitingRequest) }
        delay(200)
        waiting.cancelAndJoin()

        val next = async(Dispatchers.Default) { load(loader, "/next") }
        active.first().cancelAndJoin()
        waitFor { paths.contains("/next") }
        release.countDown()
        active.drop(1).awaitAll()
        next.await()
        assertFalse(paths.contains("/waiting"))
    }

    @Test fun byteLimitRejectsFixedAndChunkedBodiesWithoutDiskEntry() = runBlocking {
        val loader = loader(bytes = 1024)
        for (length in listOf(2048L, 0L)) {
            respond = { answer(it, bytes = ByteArray(2048), length = length) }
            val req = request("/large$length")
            assertTrue(loader.execute(req) is ErrorResult)
            assertNull(loader.diskCache!!.openSnapshot(req.data.toString()))
        }
    }

    @Test fun privateSourcePassesPageQueueMetadataAndShownTrack() {
        val item = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = "track", title = "Title",
            artist = null, imageUrl = "https://example/cover", audioUrl = "https://example/audio", candidates = emptyList(),
            durationSecs = 10, isExplicit = false, versions = emptyList())
        val row = FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = 1u, title = "Title", titleIsFallback = false, artist = null, artistIsFallback = false,
            durationSecs = 10, imageUrl = null, pending = false, item = item, queueIndex = 0u, isExplicit = item.isExplicit)
        val state = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle, header = null,
            footer = null, release = null, rows = listOf(row), canPlay = true, isWithheld = false, explicitNote = null,
            hiddenCount = 0u, explicitUnknown = false)
            .screenState(CoverSource.PrivateFeed)
        val queue = state.queueFrom(row)!!
        val metadata = MediaMetadata.Builder().setTitle(item.title).setArtworkUri(item.imageUrl!!.toUri())
            .setExtras(coverExtras(queue.coverSource)).build()
        assertEquals(CoverSource.PrivateFeed, metadata.shownTrack().cover!!.source)
        assertEquals(CoverSource.PrivateFeed, MediaMetadata.EMPTY.coverSource())
        assertEquals(CoverSource.PrivateFeed, MediaMetadata.Builder().setExtras(android.os.Bundle().apply {
            putString("org.rainbrook.rainbrook.COVER_SOURCE", "Unknown")
        }).build().coverSource())
        assertEquals(CoverSource.Relay, MediaMetadata.Builder().setExtras(coverExtras(CoverSource.Relay)).build().coverSource())
    }

    @Test fun sessionFutureCancellationStopsBodyAndAllowsRetry() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        respond = {
            it.sendResponseHeaders(200, png.size.toLong())
            it.responseBody.write(png, 0, 16)
            it.responseBody.flush()
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            it.responseBody.write(png, 16, png.size - 16)
        }
        val loader = loader()
        val session = CoverBitmapLoader(context, loader)
        val future = session.loadBitmap(request().data.toString().toUri())
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        assertTrue(future.cancel(true))
        assertTrue(future.isCancelled)
        assertNull(stored(loader))
        respond = { answer(it) }
        load(loader)
        assertEquals(2, requests.get())
        release.countDown()
    }

    @Test fun sessionLoaderUsesSharedCacheAndReportsFailures() = runBlocking {
        val loader = loader()
        val session = CoverBitmapLoader(context, loader)
        val metadata = MediaMetadata.Builder().setArtworkUri(request().data.toString().toUri())
            .setExtras(coverExtras(CoverSource.Index)).build()
        assertTrue(session.supportsMimeType("image/png"))
        val embedded = MediaMetadata.Builder().setArtworkData(png, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
        assertEquals(1400, session.loadBitmapFromMetadata(embedded)!!.get(10, TimeUnit.SECONDS).width)
        assertEquals(0, requests.get())
        val bitmap = session.loadBitmapFromMetadata(metadata)!!.get(10, TimeUnit.SECONDS)
        assertEquals(512, bitmap.width)
        assertNotEquals(Bitmap.Config.HARDWARE, bitmap.config)
        load(loader)
        assertEquals(1, requests.get())
        respond = { answer(it, 500) }
        try {
            session.loadBitmap(request("/failed").data.toString().toUri()).get(10, TimeUnit.SECONDS)
            fail("The future returned a bitmap for status 500.")
        } catch (expected: java.util.concurrent.ExecutionException) {
            assertNotNull(expected.cause)
        }
    }

    @Test fun viewCancellationKeepsTheSameDownloadAndSkipsDecode() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        respond = {
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            answer(it)
        }
        val loader = loader()
        val request = request().newBuilder().apply { extras[finishDownloadKey] = true }.build()
        val view = launch(Dispatchers.Default) { loader.execute(request) }
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            view.cancel()
        } finally {
            release.countDown()
        }
        view.join()
        assertNotNull(stored(loader))
        assertTrue(loader.memoryCache!!.keys.isEmpty())
        assertEquals(1, requests.get())
    }

    @Test fun gifDecodesFromBytesAtEachSideAndSessionUsesFirstFrame() = runBlocking {
        respond = { answer(it, bytes = twoFrameCoverGif) }
        val loader = loader()
        for (side in listOf(192, 512, 1024)) {
            val drawable = (load(loader, "/art.png", side).image as DrawableImage).drawable
            assertTrue((drawable as ScaleDrawable).child is AnimatedImageDrawable)
        }
        val session = CoverBitmapLoader(context, loader)
        val bitmap = session.loadBitmap(server.cover("/art.png").url.toUri()).get(10, TimeUnit.SECONDS)
        assertEquals(Color.RED, bitmap.getPixel(0, 0))
        assertNotEquals(Bitmap.Config.HARDWARE, bitmap.config)
        val still = coverRequest(context, server.cover("/art.png"), 512, CoverUse.Page, animate = false)
        val result = loader.execute(still) as SuccessResult
        assertTrue(result.image is BitmapImage)
        assertEquals(1, requests.get())
    }
}

internal class CoverTestServer(
    @Volatile var respond: (HttpExchange) -> Unit,
) : AutoCloseable {
    val requests = AtomicInteger()
    private val workers = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = workers
        createContext("/") { exchange ->
            requests.incrementAndGet()
            try { respond(exchange) } finally { exchange.close() }
        }
        start()
    }

    fun cover(path: String = "/cover") = Cover("http://127.0.0.1:${server.address.port}$path", CoverSource.Index)

    override fun close() {
        server.stop(0)
        workers.shutdownNow()
    }
}

internal val twoFrameCoverGif: ByteArray = java.util.Base64.getDecoder().decode(
    "R0lGODlhCAAIAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAACAAIAAAIDwABCBxIsKDBgwgTKkwYEAAh" +
        "+QQBCgABACwAAAAACAAIAIEAAP8AAAAAAAAAAAAIDwABCBxIsKDBgwgTKkwYEAA7",
)
