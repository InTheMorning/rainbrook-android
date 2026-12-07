package org.rainbrook.rainbrook.relay

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LineReaderTest {
    @Test fun preservesLineBoundaries() {
        val reader = LineReader(ByteArrayInputStream("a\nb\r\na\r\r\n\nlast\r".toByteArray()))
        assertEquals(listOf("a", "b", "a\r", "", "last"), List(5) { reader.readLine() })
        assertNull(reader.readLine())
    }

    @Test fun decodesWholeLinesAcrossBufferEdges() {
        val text = "a".repeat(4095) + "€"
        val reader = LineReader(ByteArrayInputStream((text + "\n").toByteArray()))
        assertEquals(text, reader.readLine())
        assertNull(reader.readLine())
    }

    @Test fun replacesBadUtf8() {
        val reader = LineReader(ByteArrayInputStream(byteArrayOf(0xc3.toByte(), 0x28, 10)))
        assertEquals("\uFFFD(", reader.readLine())
        assertNull(reader.readLine())
    }

    @Test fun emptyInputHasNoLine() {
        val reader = LineReader(ByteArrayInputStream(byteArrayOf()))
        assertNull(reader.readLine())
        assertNull(reader.readLine())
    }
}
