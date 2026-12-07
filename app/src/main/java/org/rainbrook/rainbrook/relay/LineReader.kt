package org.rainbrook.rainbrook.relay

import java.io.ByteArrayOutputStream
import java.io.InputStream

class LineReader(private val input: InputStream) {
    private val buffer = ByteArray(4096)
    private var position = 0
    private var limit = 0

    private var ended = false

    fun readLine(): String? {
        if (ended) return null
        val line = ByteArrayOutputStream()
        while (true) {
            if (position == limit) {
                limit = input.read(buffer)
                position = 0
                if (limit == -1) {
                    ended = true
                    return if (line.size() == 0) null else decode(line)
                }
                if (limit == 0) continue
            }
            val byte = buffer[position++].toInt() and 0xff
            if (byte == 10) return decode(line)
            line.write(byte)
        }
    }

    private fun decode(line: ByteArrayOutputStream): String {
        val bytes = line.toByteArray()
        val size = if (bytes.lastOrNull() == 13.toByte()) bytes.size - 1 else bytes.size
        return String(bytes, 0, size, Charsets.UTF_8)
    }
}
