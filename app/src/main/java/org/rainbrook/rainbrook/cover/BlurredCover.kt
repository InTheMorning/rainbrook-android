package org.rainbrook.rainbrook.cover

import android.graphics.Bitmap
import androidx.core.graphics.scale
import coil3.size.Size
import coil3.transform.Transformation

private const val SIDE = 48
private const val RADIUS = 4
private const val PASSES = 3

/**
 * A small blurred copy of a cover. The view makes it larger, and that also makes it smooth. `Modifier.blur` needs
 * Android 12, and this app supports Android 8.
 */
internal object BlurredCover : Transformation() {
    override val cacheKey = "blurred-cover-$SIDE-$RADIUS-$PASSES"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val factor = SIDE.toFloat() / minOf(input.width, input.height)
        val width = (input.width * factor).toInt().coerceAtLeast(1)
        val height = (input.height * factor).toInt().coerceAtLeast(1)
        val small = input.scale(width, height)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        repeat(PASSES) {
            blurLines(pixels, count = height, length = width, line = width, step = 1)
            blurLines(pixels, count = width, length = height, line = 1, step = width)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}

/** Gives each pixel the average of its neighbors on its line. The edge pixel repeats outside the line. */
internal fun blurLines(pixels: IntArray, count: Int, length: Int, line: Int, step: Int) {
    val source = IntArray(length)
    for (index in 0 until count) {
        val start = index * line
        for (i in 0 until length) source[i] = pixels[start + i * step]
        for (i in 0 until length) {
            var result = 0
            for (shift in intArrayOf(24, 16, 8, 0)) {
                var sum = 0
                for (near in i - RADIUS..i + RADIUS) sum += source[near.coerceIn(0, length - 1)] ushr shift and 0xFF
                result = result or (sum / (2 * RADIUS + 1) shl shift)
            }
            pixels[start + i * step] = result
        }
    }
}
