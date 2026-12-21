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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import coil3.decode.DataSource
import coil3.request.SuccessResult
import com.sun.net.httpserver.HttpExchange
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverLoader
import org.rainbrook.rainbrook.cover.CoverTestServer
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.coverRequest
import org.rainbrook.rainbrook.cover.twoFrameCoverGif
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrackArtworkTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var server: CoverTestServer
    private val context get() = RuntimeEnvironment.getApplication()
    private val loader get() = CoverLoader.get(context)
    private val power get() = context.getSystemService(PowerManager::class.java)

    @Before fun startServer() {
        MotionSettings.resetForTest()
        server = CoverTestServer(::answer)
        setAnimatorScale(1f)
        setPowerSaveMode(false)
    }

    @After fun stopServer() {
        server.close()
    }

    @Test fun memoryCoverShowsInFirstComposition() {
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
        assertEquals(1, server.requests.get())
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
            compose.onAllNodesWithTag("track-artwork-image").fetchSemanticsNodes()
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
