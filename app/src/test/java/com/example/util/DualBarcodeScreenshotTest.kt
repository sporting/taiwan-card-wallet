package com.example.util

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class DualBarcodeScreenshotTest {

    @Test
    fun decodesBothStackedBarcodesSynthetically() {
        val width = 800
        val height = 900
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }

        fun drawBarcode(text: String, format: BarcodeFormat, topY: Int, barHeight: Int) {
            val hints = mapOf(EncodeHintType.MARGIN to 8)
            val matrix = MultiFormatWriter().encode(text, format, 640, barHeight, hints)
            val startX = (width - matrix.width) / 2
            for (y in 0 until matrix.height) {
                val dstRow = (topY + y) * width
                for (x in 0 until matrix.width) {
                    if (matrix.get(x, y)) {
                        pixels[dstRow + startX + x] = 0xFF000000.toInt()
                    }
                }
            }
        }

        drawBarcode("7100018400550392", BarcodeFormat.CODE_128, topY = 260, barHeight = 110)
        drawBarcode("ESDT69QI", BarcodeFormat.CODE_128, topY = 460, barHeight = 80)

        val hits = BarcodeHelper.decodeBarcodesWithZxingFromPixels(pixels, width, height)
        assertEquals(2, hits.size)
        assertEquals("7100018400550392", hits[0].rawValue)
        assertEquals("ESDT69QI", hits[1].rawValue)
    }

    @Test
    fun decodesBothBarcodesFromRealSevenElevenScreenshotAndRotatedCameraPlane() {
        val candidates = listOf(
            File("public/assets/aistudio/Screenshot_20261204_233105_ebb3a8fb.jpg"),
            File("../public/assets/aistudio/Screenshot_20261204_233105_ebb3a8fb.jpg")
        )
        val imageFile = candidates.firstOrNull { it.exists() }
        assumeTrue("Sample screenshot not present in this environment", imageFile != null)

        val buffered = ImageIO.read(imageFile!!)
        val w = buffered.width
        val h = buffered.height
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)

        val hits = BarcodeHelper.decodeBarcodesWithZxingFromPixels(pixels, w, h)
        assertTrue("Expected at least 2 distinct barcodes, got ${hits.size}: $hits", hits.size >= 2)
        assertEquals("7100018400550392", hits[0].rawValue)
        assertEquals("ESDT69QI", hits[1].rawValue)

        // Also simulate a 90-degree rotated CameraX Y-plane from the exact same image
        val landscapeW = h
        val landscapeH = w
        val rotatedY = ByteArray(landscapeW * landscapeH)
        for (uy in 0 until h) {
            for (ux in 0 until w) {
                val p = pixels[uy * w + ux]
                val lum = (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
                // Inverse of 90-degree CW rotation (src(x, y) -> dst(dstX = srcH - 1 - y, dstY = x))
                val srcX = uy
                val srcY = landscapeH - 1 - ux
                rotatedY[srcY * landscapeW + srcX] = lum.toByte()
            }
        }
        val camHits = BarcodeHelper.decodeBarcodesFromYPlane(
            yBytes = rotatedY,
            rowStride = landscapeW,
            width = landscapeW,
            height = landscapeH,
            rotationDegrees = 90
        )
        assertTrue("Expected camera Y-plane to decode 2 barcodes, got ${camHits.size}: $camHits", camHits.size >= 2)
        assertEquals("7100018400550392", camHits[0].rawValue)
        assertEquals("ESDT69QI", camHits[1].rawValue)
    }
}
