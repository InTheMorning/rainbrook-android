package org.rainbrook.rainbrook.ui

import kotlin.math.ceil
import kotlin.math.floor
import uniffi.musicindex_ffi.MoodbarPart

internal fun moodColumns(
    parts: List<MoodbarPart>,
    stepsPerSecond: UInt,
    start: Double,
    end: Double,
    width: Int,
): IntArray {
    val columns = IntArray(width)
    val startStep = start * stepsPerSecond.toDouble()
    val stepWidth = (end * stepsPerSecond.toDouble() - startStep) / width
    if (parts.isEmpty() || !stepWidth.isFinite() || stepWidth <= 0) return columns

    val ordered = parts.sortedBy { it.firstStep }
    var firstPart = 0
    for (x in columns.indices) {
        val from = startStep + x * stepWidth
        val first = floor(if (stepWidth < 1) from + stepWidth / 2 else from).toLong()
        val limit = if (stepWidth < 1) first + 1 else ceil(startStep + (x + 1) * stepWidth).toLong()
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0L
        for (i in firstPart until ordered.size) {
            val part = ordered[i]
            val partStart = part.firstStep.toLong()
            val partEnd = partStart + part.rgb.size / 3
            if (partEnd <= first) {
                firstPart = i + 1
                continue
            }
            if (partStart >= limit) break
            val startByte = ((maxOf(first, partStart) - partStart) * 3).toInt()
            val endByte = ((minOf(limit, partEnd) - partStart) * 3).toInt()
            for (byte in startByte until endByte step 3) {
                red += part.rgb[byte].toInt() and 255
                green += part.rgb[byte + 1].toInt() and 255
                blue += part.rgb[byte + 2].toInt() and 255
                count++
            }
        }
        if (count > 0) {
            columns[x] = (255 shl 24) or ((red / count).toInt() shl 16) or
                ((green / count).toInt() shl 8) or (blue / count).toInt()
        }
    }
    return columns
}
