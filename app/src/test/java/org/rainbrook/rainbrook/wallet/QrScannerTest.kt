package org.rainbrook.rainbrook.wallet

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class QrScannerTest {
    private fun uri(): String {
        val cases = JSONObject(File(System.getProperty("musicindex.nwcCases")!!).readText()).getJSONArray("uris")
        return (0 until cases.length()).map(cases::getJSONObject)
            .single { it.getString("name") == "one relay, uppercase key and secret" }.getString("uri")
    }

    @Test fun decodesTheLibCaseQrImage() {
        val uri = uri()
        val image = QRCodeWriter().encode(uri, BarcodeFormat.QR_CODE, 600, 600)
        val bytes = ByteArray(image.width * image.height) { index ->
            if (image[index % image.width, index / image.width]) 0 else 255.toByte()
        }
        assertEquals(uri, decodeQrLuminance(bytes, image.width, image.height))
    }

    @Test fun decodesPaddedRowsAndPixelStride() {
        val uri = uri()
        val image = QRCodeWriter().encode(uri, BarcodeFormat.QR_CODE, 600, 600)
        val rowStride = image.width * 2 + 16
        val bytes = ByteArray(rowStride * image.height) { 127 }
        for (y in 0 until image.height) for (x in 0 until image.width) {
            bytes[y * rowStride + x * 2] = if (image[x, y]) 0 else 255.toByte()
        }
        assertEquals(uri, decodeQrLuminance(bytes, image.width, image.height, rowStride, 2))
    }

    @Test fun blankFrameHasNoText() {
        assertNull(decodeQrLuminance(ByteArray(100 * 100) { 255.toByte() }, 100, 100))
    }
}
