package org.rainbrook.rainbrook.ui

import android.content.Intent
import android.net.ConnectivityManager
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.request.Disposable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.sun.net.httpserver.HttpExchange
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.CoverSide
import uniffi.musicindex_ffi.coverAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class EarlyCoversTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var original: CoverTestServer
    private lateinit var cache: CoverTestServer
    private lateinit var loader: ImageLoader
    private val paths = CopyOnWriteArrayList<String>()
    private val release = CountDownLatch(1)
    @Volatile private var base: String? = null

    @Before fun setUp() {
        SystemSettings.resetForTest()
        setDataSaver(ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED)
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        original = CoverTestServer(::answer)
        cache = CoverTestServer {
            paths += it.requestURI.rawPath
            answer(it)
        }
        base = cache.cover("/art").url
        loader = createCoverLoader(context, temporary.newFolder(), imageCache = { base }, copyTimeoutMillis = 1_000)
        CoverLoader.testLoader = loader
    }

    @After fun tearDown() {
        release.countDown()
        CoverLoader.testLoader = null
        loader.shutdown()
        cache.close()
        original.close()
    }

    @Test fun theWindowHasAtMostTenRowsInScrollOrder() {
        assertEquals((0..9).toList(), earlyRows(null, 25, false, true))
        assertEquals(listOf(0, 1), earlyRows(null, 2, true, true))
        assertEquals(emptyList<Int>(), earlyRows(null, 25, false, false))
        assertEquals((8..17).toList(), earlyRows(4..7, 25, false, false))
        assertEquals((19 downTo 10).toList(), earlyRows(20..22, 25, true, false))
        assertEquals(listOf(0), earlyRows(1..3, 25, true, false))
        assertEquals(listOf(24), earlyRows(20..23, 25, false, false))
        assertEquals(emptyList<Int>(), earlyRows(0..4, 5, true, true))
        assertEquals(emptyList<Int>(), earlyRows(0..4, 5, false, true))
    }

    @Test fun theDirectionComesFromTheVisibleRows() {
        val direction = EarlyDirection()
        fun backward(visible: IntRange?) = direction.apply { update(visible) }.backward
        assertFalse(backward(20..24))
        assertTrue(backward(5..9))
        assertTrue(backward(5..9))
        assertFalse(backward(40..44))
        assertTrue(backward(39..43))
        direction.rowsChanged()
        assertTrue(backward(60..64))
        assertFalse(backward(61..65))
    }

    @Test fun theSameKeyTwoTimesKeepsTheFirstRow() {
        val rows = listOf("a", "b", "a", "c").map { earlyCoverRow(it) { null } }
        assertEquals(mapOf<Any, Int>("a" to 0, "b" to 1, "c" to 3), earlyRowIndexes(rows))
    }

    @Test fun onlyAConnectionErrorOfAVisibleRowCountsForThePause() = runBlocking {
        cache.respond = { release.await(10, TimeUnit.SECONDS) }
        repeat(3) { loader.execute(earlyRequest(original.cover("/early-$it"))) }
        assertEquals(3, cache.requests.get())
        repeat(3) { index ->
            loader.execute(earlyRequest(original.cover("/shown-$index")).also { it.extras[earlyLoadKey]!!.rowVisible = true })
        }
        assertEquals(6, cache.requests.get())
        assertTrue(loader.execute(earlyRequest(original.cover("/paused"))) is ErrorResult)
        assertEquals(6, cache.requests.get())
    }

    @Test fun aRowOfTilesLoadsTheTwoCopiesOfTheTileSide() {
        val recording = RecordingLoader(loader)
        val covers = List(2) { original.cover("/tile-$it") }
        val row = EarlyRow("tiles") { covers.map { SizedCover(it, 156.dp) } }
        // A phone of 360 dp has tiles of 156 dp, and 3 pixels for each dp.
        val keys = row.covers.map { EarlyCoverLoads.Key(it.cover!!, coverSide((it.size.value * 3).toInt())) }
        EarlyCoverLoads(context, recording).update(emptySet(), keys.toSet(), animate = false)
        assertEquals(covers, recording.requests.map { it.cover })
        assertEquals(listOf(512, 512), recording.sides)
    }

    @Test fun aRowUsesTheEarlyCopyInItsFirstComposition() {
        val cover = original.cover()
        val loaded = runBlocking { loader.execute(earlyRequest(cover, side = 512)) } as SuccessResult
        assertEquals(listOf(copyPath(cover, CoverSide.PX512)), paths)
        val row = runBlocking { loader.execute(coverRequest(context, cover, 512, CoverUse.Page)) } as SuccessResult
        assertEquals(loaded.memoryCacheKey, row.memoryCacheKey)
        assertEquals(DataSource.MEMORY_CACHE, row.dataSource)

        var placeholderCompositions = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                TrackArtwork(cover, CoverUse.Page, size = 48.dp, side = 512) {
                    SideEffect { placeholderCompositions++ }
                }
            }
        }
        compose.onNodeWithTag("track-artwork-image").assertExists()
        compose.onNodeWithTag("track-artwork-placeholder", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(0, placeholderCompositions)
        assertEquals(1, cache.requests.get())
        assertEquals(0, original.requests.get())
    }

    @Test fun anEarlyFailureLeavesTheOriginalForTheRow() = runBlocking {
        val missing = original.cover("/missing")
        cache.respond = { it.sendResponseHeaders(404, -1) }
        assertTrue(loader.execute(earlyRequest(missing)) is ErrorResult)
        assertTrue(loader.execute(earlyRequest(missing)) is ErrorResult)
        assertEquals(1, cache.requests.get())
        assertEquals(0, original.requests.get())
        val row = loader.execute(coverRequest(context, missing, 192, CoverUse.Page)) as SuccessResult
        assertEquals(missing.url, row.request.data)
        assertEquals(1, original.requests.get())
        assertEquals(1, cache.requests.get())
        assertTrue(loader.execute(earlyRequest(missing)) is ErrorResult)
    }

    @Test fun anHttpErrorAConnectionErrorAndATimeoutDoNotLoadTheOriginal() = runBlocking {
        cache.respond = { it.sendResponseHeaders(503, -1) }
        assertTrue(loader.execute(earlyRequest(original.cover("/error"))) is ErrorResult)
        cache.respond = { release.await(10, TimeUnit.SECONDS) }
        assertTrue(withTimeout(5_000) {
            loader.execute(earlyRequest(original.cover("/timeout")))
        } is ErrorResult)
        cache.close()
        assertTrue(loader.execute(earlyRequest(original.cover("/connection"))) is ErrorResult)
        assertEquals(2, cache.requests.get())
        assertEquals(0, original.requests.get())
    }

    @Test fun anEarlyLoadOfAnOldDiskCopyRefreshesTheCopy() = runBlocking {
        loader.shutdown()
        var now = System.currentTimeMillis()
        val folder = temporary.newFolder()
        fun newLoader() = createCoverLoader(context, folder, clock = { now }, mainContext = Dispatchers.Default,
            imageCache = { base })
        loader = newLoader()
        assertTrue(loader.execute(earlyRequest(original.cover())) is SuccessResult)
        loader.shutdown()
        now += TimeUnit.DAYS.toMillis(8)
        loader = newLoader()
        val old = loader.execute(earlyRequest(original.cover())) as SuccessResult
        assertEquals(DataSource.DISK, old.dataSource)
        withTimeout(5_000) { while (cache.requests.get() < 2) delay(10) }
        assertEquals(List(2) { copyPath(original.cover()) }, paths)
        assertEquals(0, original.requests.get())
    }

    @Test fun missingCopyAddressesDoNotLoadAnyCover() = runBlocking {
        for (source in listOf(CoverSource.PrivateFeed, CoverSource.Relay)) {
            assertTrue(loader.execute(earlyRequest(original.cover().copy(source = source))) is ErrorResult)
        }
        base = null
        assertTrue(loader.execute(earlyRequest(original.cover())) is ErrorResult)
        assertEquals(0, cache.requests.get())
        assertEquals(0, original.requests.get())
    }

    @Test fun aVisibleRowGetsTheNextPermitAndEachGroupKeepsItsOrder() = runTest {
        val permits = CoverPermits()
        val gates = List(6) { CompletableDeferred<Unit>() }
        val running = gates.map { gate ->
            launch(start = CoroutineStart.UNDISPATCHED) { permits.withPermit(null) { gate.await() } }
        }
        val entered = mutableListOf<String>()
        val waiting = listOf("early 1", "early 2", "visible 1", "visible 2").map { name ->
            launch(start = CoroutineStart.UNDISPATCHED) {
                permits.withPermit(EarlyLoad().takeIf { name.startsWith("early") }) { entered += name }
            }
        }
        assertTrue(entered.isEmpty())
        gates.first().complete(Unit)
        waiting.forEach { it.join() }
        assertEquals(listOf("visible 1", "visible 2", "early 1", "early 2"), entered)
        running.forEach { it.cancelAndJoin() }
    }

    @Test fun aCancelledWaiterReturnsThePermitAfterItIsGranted() = runTest {
        val permits = CoverPermits()
        val running = List(6) {
            launch(UnconfinedTestDispatcher(testScheduler)) { permits.withPermit(null) { awaitCancellation() } }
        }
        val removed = launch(start = CoroutineStart.UNDISPATCHED) {
            permits.withPermit(null) { fail("A cancelled waiter started.") }
        }
        removed.cancel()
        val load = EarlyLoad()
        val cancelled = launch(start = CoroutineStart.UNDISPATCHED) {
            permits.withPermit(load) { fail("A cancelled waiter started.") }
        }
        val next = EarlyLoad()
        val waiting = launch(start = CoroutineStart.UNDISPATCHED) { permits.withPermit(next) {} }

        running.first().cancel()
        cancelled.cancel()
        runCurrent()
        waiting.join()
        assertFalse(load.started)
        assertTrue(next.started)
        running.forEach { it.cancelAndJoin() }
    }

    @Test fun theWindowCancelsRunningAndWaitingLoadsAndLetsAVisibleRowStart() {
        loader.shutdown()
        loader = createCoverLoader(context, temporary.newFolder(), imageCache = { base }, copyTimeoutMillis = 15_000)
        val entered = CountDownLatch(6)
        cache.respond = {
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            answer(it)
        }
        val recording = RecordingLoader(loader, execute = true)
        val loads = EarlyCoverLoads(context, recording)
        val covers = List(8) { EarlyCoverLoads.Key(original.cover("/cover-$it"), 192) }
        loads.update(emptySet(), covers.toSet(), animate = true)
        compose.waitUntil(5_000) { entered.count == 0L }
        assertEquals(6, cache.requests.get())
        val (active, waiting) = recording.requests.partition { it.load.started }
        assertEquals(6, active.size)
        assertEquals(2, waiting.size)
        val visible = covers.first { it.cover == waiting.last().cover }
        loads.update(setOf(visible), emptySet(), animate = true)
        compose.waitUntil(5_000) { recording.requests.all { it.disposable.job.isCancelled } }
        release.countDown()
        val row = runBlocking {
            loader.execute(coverRequest(context, visible.cover, visible.side, CoverUse.Page))
        } as SuccessResult
        assertEquals(copyPath(visible.cover), URI(row.request.data.toString()).rawPath)
        assertEquals(7, cache.requests.get())
        assertEquals(0, original.requests.get())
    }

    @Test fun aNewlyVisibleRowPassesTheOtherWaitingEarlyLoads() = runBlocking(Dispatchers.Default) {
        loader.shutdown()
        loader = createCoverLoader(context, temporary.newFolder(), mainContext = Dispatchers.Unconfined,
            imageCache = { base }, copyTimeoutMillis = 15_000)
        val requests = List(8) { EarlyCoverLoads.Key(original.cover("/priority-$it"), 192) }
        val activePaths = requests.take(6).map { copyPath(it.cover) }
        val first = CountDownLatch(1)
        val entered = CountDownLatch(6)
        cache.respond = {
            val path = it.requestURI.rawPath
            paths += path
            if (path in activePaths) {
                entered.countDown()
                (if (path == activePaths.first()) first else release).await(10, TimeUnit.SECONDS)
            }
            answer(it)
        }
        val recording = RecordingLoader(loader, execute = true, immediateFetch = true)
        val loads = EarlyCoverLoads(context, recording)
        try {
            loads.update(emptySet(), requests.toSet(), animate = true)
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val visible = requests.last()
            val queuedPeer = recording.requests[6]
            val queuedCover = recording.requests.last()
            assertFalse(queuedPeer.load.started)
            assertFalse(queuedCover.load.started)
            loads.update(setOf(visible), requests.dropLast(1).toSet(), animate = true)
            assertTrue(queuedCover.disposable.job.isCancelled)

            val row = loader.enqueue(coverRequest(context, visible.cover, visible.side, CoverUse.Page).newBuilder()
                .fetcherCoroutineContext(Dispatchers.Unconfined)
                .build())
            first.countDown()
            assertTrue(withTimeout(5_000) { row.job.await() } is SuccessResult)
            assertEquals(copyPath(visible.cover), paths[6])
        } finally {
            first.countDown()
            loads.clear()
        }
    }

    @Test fun aVisibleLoadWithAPermitContinues() {
        val recording = RecordingLoader(loader)
        val loads = EarlyCoverLoads(context, recording)
        val cover = EarlyCoverLoads.Key(original.cover(), 192)
        loads.update(emptySet(), setOf(cover), animate = false)
        val request = recording.requests.single()
        request.load.started = true
        loads.update(setOf(cover), emptySet(), animate = false)
        assertTrue(request.load.rowVisible)
        loads.clear()
        assertFalse(request.disposable.isDisposed)
    }

    @Test fun dataSaverCancelsAndRestartsTheWindow() {
        val recording = RecordingLoader(loader)
        CoverLoader.testLoader = recording
        setDataSaver(ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED)
        compose.setContent {
            val state = rememberLazyListState()
            val rows = remember { listOf(earlyCoverRow("row") { original.cover() }) }
            LazyColumn(Modifier.height(40.dp), state = state) {
                item(key = "heading") { Box(Modifier.height(40.dp)) }
                item(key = "row") { Box(Modifier.height(40.dp)) }
            }
            EarlyCovers(state, rows)
        }
        compose.waitForIdle()
        assertTrue(recording.requests.isEmpty())
        compose.runOnIdle { setDataSaver(ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED) }
        compose.waitUntil(5_000) { recording.requests.size == 1 }
        compose.runOnIdle { setDataSaver(ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) }
        compose.waitUntil(5_000) { recording.requests.single().disposable.isDisposed }
        compose.runOnIdle { setDataSaver(ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED) }
        compose.waitUntil(5_000) { recording.requests.size == 2 }
    }

    @Test fun theLazyListTracksBothDirectionsAndOmitsHeadings() {
        val recording = RecordingLoader(loader)
        CoverLoader.testLoader = recording
        val evaluated = mutableSetOf<Int>()
        lateinit var scrollRows: (Int) -> Unit
        compose.setContent {
            val state = rememberLazyListState()
            val rows = remember {
                (0 until 28).map { index ->
                    earlyCoverRow(index) {
                        assertTrue(evaluated.add(index))
                        original.cover("/row-$index")
                    }
                }
            }
            val scope = rememberCoroutineScope()
            val rowHeight = with(LocalDensity.current) { 40.dp.roundToPx() }
            scrollRows = { rows -> scope.launch { state.scrollBy((rows * rowHeight).toFloat()) } }
            LazyColumn(Modifier.height(40.dp), state = state) {
                items(12, key = { it }) { Box(Modifier.height(40.dp)) }
                item(key = "heading") { Box(Modifier.height(40.dp)) }
                items(16, key = { it + 12 }) { Box(Modifier.height(40.dp)) }
            }
            EarlyCovers(state, rows)
        }
        fun activeRows() = recording.requests.filter { !it.disposable.isDisposed }.map { it.cover.url.substringAfterLast('-').toInt() }
        compose.waitUntil(5_000) { activeRows() == (1..10).toList() }
        compose.runOnIdle { scrollRows(14) }
        compose.waitUntil(5_000) { activeRows() == (14..23).toList() }
        compose.runOnIdle { scrollRows(-1) }
        compose.waitUntil(5_000) { activeRows() == (11 downTo 2).toList() }
        compose.runOnIdle { assertFalse(27 in evaluated) }
    }

    private fun setDataSaver(status: Int) {
        shadowOf(context.getSystemService(ConnectivityManager::class.java)).setRestrictBackgroundStatus(status)
        context.sendBroadcast(Intent(ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun earlyRequest(cover: Cover, side: Int = 192) =
        coverRequest(context, cover, side, CoverUse.Page).newBuilder()
            .apply { extras[earlyLoadKey] = EarlyLoad() }
            .build()

    private fun copyPath(cover: Cover, side: CoverSide = CoverSide.PX192) =
        URI(coverAddress(requireNotNull(base), cover.url, side)).rawPath

    private fun answer(exchange: HttpExchange) {
        exchange.responseHeaders.set("Content-Type", "image/webp")
        exchange.sendResponseHeaders(200, stillCoverWebp.size.toLong())
        exchange.responseBody.write(stillCoverWebp)
    }

    private class RecordingLoader(
        private val loader: ImageLoader,
        private val execute: Boolean = false,
        private val immediateFetch: Boolean = false,
    ) : ImageLoader by loader {
        data class Request(val cover: Cover, val load: EarlyLoad, val disposable: Disposable)

        val requests = CopyOnWriteArrayList<Request>()
        val sides = CopyOnWriteArrayList<Int>()

        override fun enqueue(request: ImageRequest): Disposable {
            val scheduled = if (immediateFetch) request.newBuilder()
                .fetcherCoroutineContext(Dispatchers.Unconfined)
                .build() else request
            val disposable = if (execute) loader.enqueue(scheduled) else object : Disposable {
                override val job = CompletableDeferred<ImageResult>()
                override val isDisposed get() = job.isCancelled
                override fun dispose() { job.cancel() }
            }
            sides += request.extras[coverInputKey]!!.side
            requests += Request(request.extras[coverInputKey]!!.cover, request.extras[earlyLoadKey]!!, disposable)
            return disposable
        }
    }
}
