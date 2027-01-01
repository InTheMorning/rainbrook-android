package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverLoader
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.createCoverLoader
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.rowLines
import uniffi.musicindex_ffi.RowDotColor

/**
 * ADR 0013 R-NAV-13 item 4: a wide cover and a tall cover do not change the width of a tile. Each tile has the width
 * of its column, and its cover is a square of that width.
 */
@RunWith(RobolectricTestRunner::class)
// The window has the size of the measure in nodes(). A layout of the window itself then gives the same columns.
@Config(sdk = [35], qualifiers = "w480dp-h1200dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryTileLayoutTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var server: HttpServer
    private val workers = Executors.newCachedThreadPool()

    @Before fun setup() {
        CoverLoader.testLoader = createCoverLoader(RuntimeEnvironment.getApplication(), temporary.newFolder())
        val wide = png(1600, 400)
        val tall = png(300, 1500)
        // The native runtime of Robolectric initializes its JNI class table without a lock. When two threads decode
        // the first images at the same time, the JVM can abort with "JniConstants: Class not found". Decode one image
        // on this thread before the loader decodes the two covers in parallel.
        decodeOnThisThread(tall)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = workers
        server.createContext("/") { exchange ->
            val bytes = if (exchange.requestURI.path == "/wide.png") wide else tall
            exchange.responseHeaders.add("Content-Type", "image/png")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.write(bytes)
            exchange.close()
        }
        server.start()
    }

    @After fun cleanup() {
        CoverLoader.testLoader?.shutdown()
        CoverLoader.testLoader = null
        server.stop(0)
        workers.shutdownNow()
    }

    private fun exampleLines(type: String) = rowLines(RowList.LibraryReleases,
        RowItem(RowItemKind.RELEASE, typeWord = type, credit = "Artist"), "en")

    @Test fun wideAndTallCoversKeepTheColumnWidthAndASquare() {
        val base = "http://127.0.0.1:${server.address.port}"
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                MaterialTheme {
                    LibraryTileRow(listOf(
                        { LibraryTile("A wide cover with a long title that wraps", exampleLines("Album"), Cover("$base/wide.png", CoverSource.Index),
                            RowDotColor.FEED, {}) },
                        { LibraryTile("Tall", exampleLines("Single"), Cover("$base/tall.png", CoverSource.Index),
                            RowDotColor.FEED, {}) },
                    ))
                }
            }
        }
        try {
            // The width is 480 px at a density of 1: 16 dp at each side and 16 dp between the two columns.
            val column = (480f - 16f - 16f - TILE_SPACING.value) / 2
            var nodes = nodes(activity)
            val deadline = System.currentTimeMillis() + 10_000
            while (nodes.any { it.tag == "library-tile-placeholder" } && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
                nodes = nodes(activity)
            }
            assertEquals("Each cover loads", 0, nodes.count { it.tag == "library-tile-placeholder" })
            val tiles = nodes.filter { it.tag == "library-tile" }.sortedBy { it.boundsInWindow.left }
            val covers = nodes.filter { it.tag == "library-tile-cover" }.sortedBy { it.boundsInWindow.left }
            assertEquals(2, tiles.size)
            assertEquals(2, covers.size)
            assertEquals(16f, tiles[0].boundsInWindow.left, .01f)
            assertEquals(tiles[0].boundsInWindow.right + TILE_SPACING.value, tiles[1].boundsInWindow.left, .01f)
            tiles.zip(covers).forEach { (tile, cover) ->
                assertEquals(column, tile.boundsInWindow.width, .01f)
                assertEquals(column, cover.boundsInWindow.width, .01f)
                assertEquals(column, cover.boundsInWindow.height, .01f)
                assertEquals(tile.boundsInWindow.left, cover.boundsInWindow.left, .01f)
            }
        } finally {
            controller.closeComposeActivity()
        }
    }

    private val SemanticsNode.tag: String?
        get() = config.getOrElseNullable(SemanticsProperties.TestTag) { null }

    private fun nodes(activity: ComponentActivity): List<SemanticsNode> {
        val root = activity.window.decorView
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 480, 1200)
        shadowOf(Looper.getMainLooper()).idle()
        val compose = descendants(root).first { it.javaClass.simpleName == "AndroidComposeView" }
        val owner = compose.javaClass.getMethod("getSemanticsOwner").invoke(compose) as SemanticsOwner
        return owner.getAllSemanticsNodes(mergingEnabled = false)
    }

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().use { output ->
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        output.toByteArray()
    }

    private fun decodeOnThisThread(bytes: ByteArray) {
        val file = File.createTempFile("cover", ".png", RuntimeEnvironment.getApplication().cacheDir)
        try {
            file.writeBytes(bytes)
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)).recycle()
        } finally {
            file.delete()
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
