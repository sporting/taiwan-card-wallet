package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object BarcodeHelper {

    private const val TAG = "BarcodeHelper"

    fun mapMlKitFormat(mlKitFormat: Int): BarcodeFormatOption = when (mlKitFormat) {
        Barcode.FORMAT_QR_CODE,
        Barcode.FORMAT_AZTEC,
        Barcode.FORMAT_DATA_MATRIX -> BarcodeFormatOption.QR_CODE
        Barcode.FORMAT_EAN_13 -> BarcodeFormatOption.EAN_13
        Barcode.FORMAT_CODE_39 -> BarcodeFormatOption.CODE_39
        else -> BarcodeFormatOption.CODE_128
    }

    fun generateBarcodeBitmap(
        content: String,
        formatOption: BarcodeFormatOption,
        widthPx: Int,
        heightPx: Int
    ): Bitmap? {
        if (content.isBlank() || formatOption == BarcodeFormatOption.NONE) return null

        val zxingFormat = when (formatOption) {
            BarcodeFormatOption.QR_CODE -> BarcodeFormat.QR_CODE
            BarcodeFormatOption.EAN_13 -> {
                if (content.length in 12..13 && content.all { it.isDigit() }) {
                    BarcodeFormat.EAN_13
                } else {
                    BarcodeFormat.CODE_128
                }
            }
            BarcodeFormatOption.CODE_39 -> BarcodeFormat.CODE_39
            BarcodeFormatOption.CODE_128 -> BarcodeFormat.CODE_128
            BarcodeFormatOption.NONE -> return null
        }

        return try {
            val quietZone = if (zxingFormat == BarcodeFormat.QR_CODE) 2 else 6
            val hints = mapOf(
                EncodeHintType.MARGIN to quietZone,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = try {
                MultiFormatWriter().encode(content, zxingFormat, widthPx, heightPx, hints)
            } catch (_: Exception) {
                // Fallback to CODE_128 or QR_CODE if characters aren't supported by selected 1D format
                val fallback = if (content.any { it.code > 127 }) BarcodeFormat.QR_CODE else BarcodeFormat.CODE_128
                MultiFormatWriter().encode(content, fallback, widthPx, heightPx, hints)
            }
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to render barcode for format=$formatOption", e)
            null
        }
    }

    suspend fun analyzeVoucherScreenshot(
        context: Context,
        imageUri: Uri
    ): Result<ParsedVoucherDraft> = withContext(Dispatchers.Default) {
        try {
            val image = InputImage.fromFilePath(context, imageUri)
            val barcodeScanner = BarcodeScanning.getClient()
            val textRecognizer = TextRecognition.getClient(
                ChineseTextRecognizerOptions.Builder().build()
            )

            val barcodes = try {
                barcodeScanner.process(image).await()
            } catch (e: Exception) {
                Log.w(TAG, "Barcode detection failed on screenshot", e)
                emptyList()
            } finally {
                barcodeScanner.close()
            }

            val recognizedText = try {
                textRecognizer.process(image).await().text
            } catch (e: Exception) {
                Log.w(TAG, "OCR failed on screenshot", e)
                ""
            } finally {
                textRecognizer.close()
            }

            // Sort top-to-bottom so 7-ELEVEN / FamilyMart dual-barcode screenshots map Bar 1 (top) and Bar 2 (bottom)
            val orderedDistinctBarcodes = barcodes
                .filter { !it.rawValue.isNullOrBlank() }
                .sortedWith(
                    compareBy<Barcode>(
                        { it.boundingBox?.top ?: Int.MAX_VALUE },
                        { it.boundingBox?.left ?: Int.MAX_VALUE }
                    )
                )
                .distinctBy { it.rawValue!!.trim() }

            val primaryBarcode = orderedDistinctBarcodes.getOrNull(0)
            val secondaryBarcode = orderedDistinctBarcodes.getOrNull(1)

            val detectedValue = primaryBarcode?.rawValue?.trim()
            val detectedFormat = primaryBarcode?.let { mapMlKitFormat(it.format) }
            val detectedSecondaryValue = secondaryBarcode?.rawValue?.trim()
            val detectedSecondaryFormat = secondaryBarcode?.let { mapMlKitFormat(it.format) }

            if (detectedValue.isNullOrBlank() && recognizedText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("這張截圖中未辨識到條碼或票券文字，請改用手動輸入或換一張較清晰的截圖。")
                )
            }

            val draft = VoucherTextParser.parseText(
                rawText = recognizedText,
                defaultPlatform = SourcePlatformOption.SCREENSHOT,
                detectedBarcode = detectedValue,
                detectedFormat = detectedFormat,
                detectedSecondaryBarcode = detectedSecondaryValue,
                detectedSecondaryFormat = detectedSecondaryFormat
            )
            Result.success(draft)
        } catch (e: Exception) {
            Log.e(TAG, "Screenshot analysis failed", e)
            Result.failure(e)
        }
    }
}
