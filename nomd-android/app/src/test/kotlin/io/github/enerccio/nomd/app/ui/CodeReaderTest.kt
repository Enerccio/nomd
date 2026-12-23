package io.github.enerccio.nomd.app.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeReaderTest {
    /** The luminance of a code as the camera sees it: dark bars on white. */
    private fun picture(text: String, format: BarcodeFormat, width: Int, height: Int): ByteArray {
        val code = MultiFormatWriter().encode(text, format, width, height)
        return ByteArray(width * height) { if (code[it % width, it / width]) 20 else 230.toByte() }
    }

    @Test
    fun readsTheBarcodesOfFoods() {
        val reader = CodeReader(false)
        assertEquals("4006381333931", reader.read(picture("4006381333931", BarcodeFormat.EAN_13, 640, 200), 640, 200))
        assertEquals("96385074", reader.read(picture("96385074", BarcodeFormat.EAN_8, 640, 200), 640, 200))
        assertNull(reader.read(ByteArray(640 * 200), 640, 200))
    }

    @Test
    fun readsThePairingCode() {
        val link = "nomd://pair?server=https%3A%2F%2Fnomd.example.com&code=abc"
        assertEquals(link, CodeReader(true).read(picture(link, BarcodeFormat.QR_CODE, 400, 400), 400, 400))
        assertNull(CodeReader(true).read(picture("4006381333931", BarcodeFormat.EAN_13, 640, 200), 640, 200))
    }
}
