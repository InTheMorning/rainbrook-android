package org.rainbrook.rainbrook.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.sun.net.httpserver.HttpExchange
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverLoader
import org.rainbrook.rainbrook.cover.CoverTestServer
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.coverInputKey
import org.rainbrook.rainbrook.cover.coverRequest
import org.rainbrook.rainbrook.cover.createCoverLoader
import org.rainbrook.rainbrook.cover.stillCoverWebp
import org.rainbrook.rainbrook.cover.twoFrameCoverGif
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.CoverSide
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.coverAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrackArtworkTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var server: CoverTestServer
    private lateinit var cache: CoverTestServer
    @Volatile private var imageCache: String? = null
    private val context get() = RuntimeEnvironment.getApplication()
    private val loader get() = CoverLoader.get(context)
    private val power get() = context.getSystemService(PowerManager::class.java)

    @Before fun startServer() {
        SystemSettings.resetForTest()
        server = CoverTestServer(::answer)
        cache = CoverTestServer { answer(it, stillCoverWebp) }
        CoverLoader.testLoader = createCoverLoader(context, temporary.newFolder(), imageCache = { imageCache })
        setAnimatorScale(1f)
        setPowerSaveMode(false)
    }

    @After fun stopServer() {
        CoverLoader.testLoader?.shutdown()
        CoverLoader.testLoader = null
        cache.close()
        server.close()
    }

    @Test fun memoryCoverShowsInFirstComposition() {
        imageCache = cache.cover("/art").url
        cache.respond = { it.sendResponseHeaders(404, -1) }
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        val png = ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
        bitmap.recycle()
        server.respond = { answer(it, png) }
        val cover = server.cover()
        val request = coverRequest(context, cover, 192, CoverUse.Page)
        val loaded = runBlocking { loader.execute(request) } as SuccessResult
        assertTrue(loaded.memoryCacheKey != null)
        var placeholderCompositions = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                TrackArtwork(cover, CoverUse.Page, side = 192) {
                    SideEffect { placeholderCompositions += 1 }
                }
            }
        }
        image().assertExists()
        placeholder().assertDoesNotExist()
        assertEquals(0, placeholderCompositions)
        assertEquals(1, cache.requests.get())
        assertEquals(1, server.requests.get())
    }

    @Test fun largeArtworkShowsTheCopyThenTheOriginal() = checkOriginalUpgrade(originalSucceeds = true)

    @Test fun largeArtworkKeepsTheCopyWhenTheOriginalFails() = checkOriginalUpgrade(originalSucceeds = false)

    @Test fun privateUpNextRowUsesOnlyTheOriginal() {
        imageCache = cache.cover("/art").url
        val item = QueueItem(group = MediumGroup.MUSIC, id = "id", feedGuid = "private:00000000-0000-0000-0000-000000000003",
            trackGuid = "track", title = "Title", artist = null, imageUrl = server.cover().url,
                audioUrl = server.cover("/audio.mp3").url, candidates = emptyList(), durationSeconds = null, isExplicit = false,
                versions = emptyList())
        compose.setContent { MaterialTheme { QueueItemRow(item) } }
        waitForAnimation(true)
        assertEquals(1, server.requests.get())
        assertEquals(0, cache.requests.get())
    }

    private fun checkOriginalUpgrade(originalSucceeds: Boolean) {
        imageCache = cache.cover("/art").url
        val cover = server.cover()
        val originalResult = AtomicReference<ImageResult>()
        val coverLoader = loader
        CoverLoader.testLoader = object : ImageLoader by coverLoader {
            override suspend fun execute(request: ImageRequest): ImageResult =
                coverLoader.execute(request).also {
                    if (request.extras[coverInputKey] == null) originalResult.set(it)
                }
        }
        val copyPath = AtomicReference<String>()
        cache.respond = {
            copyPath.set(it.requestURI.rawPath)
            answer(it, stillCoverWebp)
        }
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.respond = {
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            if (originalSucceeds) answer(it) else it.sendResponseHeaders(500, -1)
        }
        compose.setContent {
            MaterialTheme {
                TrackArtwork(cover, CoverUse.Playback, size = 48.dp, thenOriginal = true)
            }
        }
        try {
            compose.waitUntil(10_000) { entered.count == 0L }
            placeholder().assertDoesNotExist()
            assertEquals(Color.RED, centerPixel())
            assertEquals(URI(coverAddress(requireNotNull(imageCache), cover.url, CoverSide.PX512)).rawPath, copyPath.get())
            assertEquals(1, cache.requests.get())
        } finally {
            release.countDown()
        }
        compose.waitUntil(10_000) { originalResult.get() != null }
        if (originalSucceeds) {
            assertTrue(originalResult.get() is SuccessResult)
            waitForAnimation(true)
        } else {
            assertTrue(originalResult.get() is ErrorResult)
            assertEquals(Color.RED, centerPixel())
        }
        placeholder().assertDoesNotExist()
        assertEquals(1, server.requests.get())
    }

    private fun centerPixel(): Int {
        val bitmap = image().captureToImage().asAndroidBitmap()
        return bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
    }

    @Test fun removedViewFinishesItsDownloadWithoutCachingADecode() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.respond = {
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            answer(it)
        }
        val cover = server.cover()
        val visible = mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                if (visible.value) TrackArtwork(cover, CoverUse.Page, side = 192, animate = false)
            }
        }
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            placeholder().assertExists()
            compose.runOnIdle { visible.value = false }
            placeholder().assertDoesNotExist()
        } finally {
            release.countDown()
        }
        compose.waitUntil(10_000) { loader.diskCache!!.openSnapshot(cover.url)?.use { true } == true }
        val request = coverRequest(context, cover, 192, CoverUse.Page, animate = false)
        val loaded = runBlocking { loader.execute(request) } as SuccessResult
        assertEquals(DataSource.DISK, loaded.dataSource)
        assertEquals(1, server.requests.get())
    }

    @Test fun previousCoverStaysUntilTheReplacementArrives() {
        val cover = mutableStateOf(server.cover("/first"))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.respond = {
            if (it.requestURI.path == "/second") {
                entered.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
            answer(it)
        }
        compose.setContent {
            MaterialTheme { TrackArtwork(cover.value, CoverUse.Page, side = 192, animate = false) }
        }
        waitForAnimation(false)
        try {
            compose.runOnIdle { cover.value = server.cover("/second") }
            compose.waitForIdle()
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            image().assertExists()
            placeholder().assertDoesNotExist()
        } finally {
            release.countDown()
        }
        waitForAnimation(false)
        assertEquals(2, server.requests.get())
    }

    @Test fun gifAnimatesAtRowHeaderAndPlayerSides() {
        compose.setContent {
            MaterialTheme {
                Column {
                    TrackArtwork(server.cover(), CoverUse.Page, size = 48.dp, side = 192)
                    TrackArtwork(server.cover(), CoverUse.Page, size = 200.dp, side = 512)
                    TrackArtwork(server.cover(), CoverUse.Playback, size = 240.dp, side = 1024)
                }
            }
        }
        compose.waitUntil(10_000) {
            val images = compose.onAllNodesWithTag("track-artwork-image").fetchSemanticsNodes()
            images.size == 3 && images.all { it.config.getOrNull(TrackArtworkAnimated) == true }
        }
    }

    @Test fun animationSettingsChangeTheVisibleCover() {
        val animate = mutableStateOf(true)
        compose.setContent {
            MaterialTheme { TrackArtwork(server.cover(), CoverUse.Page, side = 192, animate = animate.value) }
        }
        waitForAnimation(true)
        compose.runOnIdle { setAnimatorScale(0f) }
        waitForAnimation(false)
        compose.runOnIdle { setAnimatorScale(1f) }
        waitForAnimation(true)
        compose.runOnIdle { setPowerSaveMode(true) }
        waitForAnimation(false)
        compose.runOnIdle { setPowerSaveMode(false) }
        waitForAnimation(true)
        compose.runOnIdle { animate.value = false }
        waitForAnimation(false)
        assertEquals(1, server.requests.get())
    }

    private fun image() = compose.onNodeWithTag("track-artwork-image")
    private fun placeholder() = compose.onNodeWithTag("track-artwork-placeholder", useUnmergedTree = true)

    private fun waitForAnimation(animated: Boolean) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("track-artwork-image", useUnmergedTree = true).fetchSemanticsNodes()
                .singleOrNull()?.config?.getOrNull(TrackArtworkAnimated) == animated
        }
    }

    private fun setAnimatorScale(scale: Float) {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        context.contentResolver.notifyChange(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), null,
        )
    }

    private fun setPowerSaveMode(enabled: Boolean) {
        shadowOf(power).setIsPowerSaveMode(enabled)
        context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
    }

    private fun answer(exchange: HttpExchange) = answer(exchange, twoFrameCoverGif)

    private fun answer(exchange: HttpExchange, bytes: ByteArray) {
        exchange.responseHeaders.set("Content-Type", "image/png")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.write(bytes)
    }
}
