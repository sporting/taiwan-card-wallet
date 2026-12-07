package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.Result as ZxingResult
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

data class DecodedBarcodeHit(
    val rawValue: String,
    val format: BarcodeFormatOption,
    val detectedSymbology: String,
    val topY: Int,
    val leftX: Int
)

private class GrayscaleCroppedLuminanceSource(
    private val fullLuminance: ByteArray,
    private val dataWidth: Int,
    private val dataHeight: Int,
    private val left: Int,
    private val top: Int,
    width: Int,
    height: Int
) : LuminanceSource(width, height) {

    override fun getRow(y: Int, row: ByteArray?): ByteArray {
        require(y in 0 until height) { "Requested row is outside the image: $y" }
        val w = width
        val out = if (row == null || row.size < w) ByteArray(w) else row
        val offset = (top + y) * dataWidth + left
        System.arraycopy(fullLuminance, offset, out, 0, w)
        return out
    }

    override fun getMatrix(): ByteArray {
        val w = width
        val h = height
        if (w == dataWidth && h == dataHeight && left == 0 && top == 0) {
            return fullLuminance
        }
        val matrix = ByteArray(w * h)
        var inputOffset = top * dataWidth + left
        for (y in 0 until h) {
            System.arraycopy(fullLuminance, inputOffset, matrix, y * w, w)
            inputOffset += dataWidth
        }
        return matrix
    }

    override fun isCropSupported(): Boolean = true

    override fun crop(left: Int, top: Int, width: Int, height: Int): LuminanceSource {
        return GrayscaleCroppedLuminanceSource(
            fullLuminance = fullLuminance,
            dataWidth = dataWidth,
            dataHeight = dataHeight,
            left = this.left + left,
            top = this.top + top,
            width = width,
            height = height
        )
    }
}

object BarcodeHelper {

    private const val TAG = "BarcodeHelper"

    private val zxingDecodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.CODE_128,
            BarcodeFormat.CODE_39,
            BarcodeFormat.CODE_93,
            BarcodeFormat.ITF,
            BarcodeFormat.CODABAR,
            BarcodeFormat.EAN_13,
            BarcodeFormat.EAN_8,
            BarcodeFormat.UPC_A,
            BarcodeFormat.UPC_E,
            BarcodeFormat.QR_CODE,
            BarcodeFormat.DATA_MATRIX,
            BarcodeFormat.AZTEC,
            BarcodeFormat.PDF_417
        )
    )

    private val zxingOneDHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.CODE_128,
            BarcodeFormat.CODE_39,
            BarcodeFormat.CODE_93,
            BarcodeFormat.ITF,
            BarcodeFormat.CODABAR,
            BarcodeFormat.EAN_13,
            BarcodeFormat.EAN_8,
            BarcodeFormat.UPC_A,
            BarcodeFormat.UPC_E
        )
    )

    fun mapMlKitFormat(mlKitFormat: Int): BarcodeFormatOption = when (mlKitFormat) {
        Barcode.FORMAT_QR_CODE,
        Barcode.FORMAT_AZTEC,
        Barcode.FORMAT_DATA_MATRIX -> BarcodeFormatOption.QR_CODE
        Barcode.FORMAT_EAN_13 -> BarcodeFormatOption.EAN_13
        Barcode.FORMAT_CODE_39 -> BarcodeFormatOption.CODE_39
        else -> BarcodeFormatOption.CODE_128
    }

    fun mapZxingFormat(zxingFormat: BarcodeFormat): BarcodeFormatOption = when (zxingFormat) {
        BarcodeFormat.QR_CODE,
        BarcodeFormat.AZTEC,
        BarcodeFormat.DATA_MATRIX -> BarcodeFormatOption.QR_CODE
        BarcodeFormat.EAN_13 -> BarcodeFormatOption.EAN_13
        BarcodeFormat.CODE_39 -> BarcodeFormatOption.CODE_39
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

    /**
     * Pure-pixel multi-barcode decoder using ZXing across:
     * 1. Automatic horizontal 1D barcode band detection (adaptive row edge-transition profiling),
     * 2. Tight horizontal strip sweep (guarantees tightly-stacked dual barcodes like 7-ELEVEN are decoded independently),
     * 3. Multi-barcode full/chunk 2D+1D sweep (for QR / DataMatrix / Aztec alongside 1D bars).
     */
    internal fun decodeBarcodesWithZxingFromPixels(
        pixels: IntArray,
        width: Int,
        height: Int
    ): List<DecodedBarcodeHit> {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return emptyList()

        val luminance = ByteArray(width * height)
        for (i in 0 until width * height) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val yVal = (r * 77 + g * 150 + b * 29) shr 8
            luminance[i] = yVal.toByte()
        }
        return decodeBarcodesWithZxingFromLuminance(luminance, width, height)
    }

    /**
     * Decodes multiple barcodes directly from a CameraX YUV_420_888 Y-plane buffer,
     * rotating into upright portrait/landscape orientation based on [rotationDegrees].
     */
    internal fun decodeBarcodesFromYPlane(
        yBytes: ByteArray,
        rowStride: Int,
        width: Int,
        height: Int,
        rotationDegrees: Int
    ): List<DecodedBarcodeHit> {
        if (width <= 0 || height <= 0 || rowStride < width) return emptyList()
        val rot = ((rotationDegrees % 360) + 360) % 360
        val outW: Int
        val outH: Int
        val upright: ByteArray

        when (rot) {
            90 -> {
                outW = height
                outH = width
                upright = ByteArray(outW * outH)
                for (y in 0 until height) {
                    val srcRow = y * rowStride
                    val dstX = height - 1 - y
                    for (x in 0 until width) {
                        val idx = srcRow + x
                        if (idx < yBytes.size) {
                            upright[x * outW + dstX] = yBytes[idx]
                        }
                    }
                }
            }
            180 -> {
                outW = width
                outH = height
                upright = ByteArray(outW * outH)
                for (y in 0 until height) {
                    val srcRow = y * rowStride
                    val dstRow = (height - 1 - y) * outW
                    for (x in 0 until width) {
                        val idx = srcRow + x
                        if (idx < yBytes.size) {
                            upright[dstRow + (width - 1 - x)] = yBytes[idx]
                        }
                    }
                }
            }
            270 -> {
                outW = height
                outH = width
                upright = ByteArray(outW * outH)
                for (y in 0 until height) {
                    val srcRow = y * rowStride
                    for (x in 0 until width) {
                        val idx = srcRow + x
                        if (idx < yBytes.size) {
                            upright[(width - 1 - x) * outW + y] = yBytes[idx]
                        }
                    }
                }
            }
            else -> {
                outW = width
                outH = height
                upright = ByteArray(outW * outH)
                for (y in 0 until height) {
                    val srcRow = y * rowStride
                    val dstRow = y * outW
                    val copyLen = min(width, yBytes.size - srcRow)
                    if (copyLen > 0) {
                        System.arraycopy(yBytes, srcRow, upright, dstRow, copyLen)
                    }
                }
            }
        }
        return decodeBarcodesWithZxingFromLuminance(upright, outW, outH)
    }

    internal fun decodeBarcodesWithZxingFromLuminance(
        luminance: ByteArray,
        width: Int,
        height: Int
    ): List<DecodedBarcodeHit> {
        if (width <= 0 || height <= 0 || luminance.size < width * height) return emptyList()

        val hitsByValue = LinkedHashMap<String, DecodedBarcodeHit>()
        fun recordHit(result: ZxingResult, offsetY: Int, offsetX: Int) {
            val raw = result.text?.trim().orEmpty()
            if (raw.isBlank()) return
            val pointY = result.resultPoints
                ?.mapNotNull { it?.y?.toInt() }
                ?.minOrNull()
                ?.let { offsetY + it }
                ?: offsetY
            val pointX = result.resultPoints
                ?.mapNotNull { it?.x?.toInt() }
                ?.minOrNull()
                ?.let { offsetX + it }
                ?: offsetX
            val candidate = DecodedBarcodeHit(
                rawValue = raw,
                format = mapZxingFormat(result.barcodeFormat),
                detectedSymbology = result.barcodeFormat.name,
                topY = pointY,
                leftX = pointX
            )
            val existing = hitsByValue[raw]
            if (existing == null || candidate.topY < existing.topY) {
                hitsByValue[raw] = candidate
            }
        }

        val reader = MultiFormatReader()

        fun decodeCrop(
            left: Int,
            top: Int,
            cropW: Int,
            cropH: Int,
            hints: Map<DecodeHintType, Any>
        ) {
            if (cropW < 32 || cropH < 8) return
            val source = GrayscaleCroppedLuminanceSource(
                fullLuminance = luminance,
                dataWidth = width,
                dataHeight = height,
                left = left,
                top = top,
                width = cropW,
                height = cropH
            )
            val globalResult = runCatching {
                reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), hints)
            }.getOrNull()
            if (globalResult != null) {
                recordHit(globalResult, top, left)
                return
            }
            val hybridResult = runCatching {
                reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
            }.getOrNull()
            if (hybridResult != null) {
                recordHit(hybridResult, top, left)
            }
        }

        // Pass 1: Detect contiguous 1D barcode bands using adaptive per-row contrast transition counts
        val rowTransitions = IntArray(height)
        for (y in 0 until height) {
            val rowOffset = y * width
            var minLum = 255
            var maxLum = 0
            var xSample = 0
            while (xSample < width) {
                val lum = luminance[rowOffset + xSample].toInt() and 0xFF
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
                xSample += 2
            }
            if (maxLum - minLum < 40) {
                rowTransitions[y] = 0
                continue
            }
            val threshold = (minLum + maxLum) / 2
            var transitions = 0
            var prevDark = (luminance[rowOffset].toInt() and 0xFF) < threshold
            for (x in 1 until width) {
                val lum = luminance[rowOffset + x].toInt() and 0xFF
                val isDark = lum < threshold
                if (isDark != prevDark) {
                    transitions++
                    prevDark = isDark
                }
            }
            rowTransitions[y] = transitions
        }

        val detectedBands = mutableListOf<IntRange>()
        var bandStart = -1
        for (y in 0 until height) {
            val isBarRow = rowTransitions[y] >= 22
            if (isBarRow && bandStart == -1) {
                bandStart = y
            } else if (!isBarRow && bandStart != -1) {
                if (y - bandStart >= 12) {
                    detectedBands.add(bandStart until y)
                }
                bandStart = -1
            }
        }
        if (bandStart != -1 && height - bandStart >= 12) {
            detectedBands.add(bandStart until height)
        }

        for (band in detectedBands) {
            val bandHeight = band.last - band.first + 1
            val trim = (bandHeight * 0.15f).toInt().coerceAtMost(bandHeight / 4)
            val coreTop = (band.first + trim).coerceIn(0, height - 8)
            val coreBottom = (band.last - trim).coerceIn(coreTop + 8, height)
            decodeCrop(0, coreTop, width, coreBottom - coreTop, zxingOneDHints)

            val padTop = max(0, band.first - 6)
            val padBottom = min(height, band.last + 6)
            decodeCrop(0, padTop, width, padBottom - padTop, zxingOneDHints)
        }

        // Pass 2: Tight sliding horizontal strip sweep for any missed 1D bars
        val stripHeight = max(24, min(48, height / 36))
        val stripStep = max(16, stripHeight * 2 / 3)
        var y = 0
        while (y + stripHeight <= height) {
            val midRow = y + stripHeight / 2
            if (rowTransitions[midRow] >= 16) {
                decodeCrop(0, y, width, stripHeight, zxingOneDHints)
            }
            y += stripStep
        }

        // Pass 3: GenericMultipleBarcodeReader on 3 overlapping vertical regions (for QR / DataMatrix / Aztec)
        val multiReader = GenericMultipleBarcodeReader(MultiFormatReader())
        val chunkH = max(height / 2, 1)
        val chunkStarts = listOf(0, height / 4, max(0, height - chunkH)).distinct()
        for (startY in chunkStarts) {
            val h = min(chunkH, height - startY)
            if (h < 64) continue
            val source = GrayscaleCroppedLuminanceSource(
                fullLuminance = luminance,
                dataWidth = width,
                dataHeight = height,
                left = 0,
                top = startY,
                width = width,
                height = h
            )
            runCatching {
                multiReader.decodeMultiple(BinaryBitmap(HybridBinarizer(source)), zxingDecodeHints)
            }.getOrNull()?.forEach { res ->
                recordHit(res, startY, 0)
            }
        }

        return hitsByValue.values.sortedWith(compareBy({ it.topY }, { it.leftX }))
    }

    private fun decodeScreenshotBitmap(context: Context, imageUri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, imageUri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > 2600) {
                        val scale = 2600f / maxDim
                        decoder.setTargetSize(
                            max(1, (info.size.width * scale).toInt()),
                            max(1, (info.size.height * scale).toInt())
                        )
                    }
                }
            } else {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(imageUri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
                var sampleSize = 1
                while (maxDim / sampleSize > 2600) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(imageUri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode screenshot bitmap", e)
            null
        }
    }

    private suspend fun scanBitmapWithMlKit(
        scanner: BarcodeScanner,
        bitmap: Bitmap,
        offsetY: Int = 0,
        offsetX: Int = 0
    ): List<Pair<DecodedBarcodeHit, Rect?>> {
        val barcodes = try {
            scanner.process(InputImage.fromBitmap(bitmap, 0)).await()
        } catch (e: Exception) {
            Log.w(TAG, "ML Kit scan failed on bitmap crop", e)
            emptyList()
        }
        return barcodes.mapNotNull { barcode ->
            val raw = barcode.rawValue?.trim().orEmpty()
            if (raw.isBlank()) return@mapNotNull null
            val box = barcode.boundingBox?.let {
                Rect(
                    it.left + offsetX,
                    it.top + offsetY,
                    it.right + offsetX,
                    it.bottom + offsetY
                )
            }
            val hit = DecodedBarcodeHit(
                rawValue = raw,
                format = mapMlKitFormat(barcode.format),
                detectedSymbology = "MLKIT_${barcode.format}",
                topY = box?.top ?: offsetY,
                leftX = box?.left ?: offsetX
            )
            hit to box
        }
    }

    private fun cropWithQuietZone(source: Bitmap, top: Int, bottom: Int): Bitmap? {
        val safeTop = top.coerceIn(0, source.height - 1)
        val safeBottom = bottom.coerceIn(safeTop + 1, source.height)
        val cropH = safeBottom - safeTop
        if (cropH < 16 || source.width < 32) return null
        val pad = 24
        val padded = Bitmap.createBitmap(source.width + pad * 2, cropH + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(padded)
        canvas.drawColor(Color.WHITE)
        val srcRect = Rect(0, safeTop, source.width, safeBottom)
        val dstRect = Rect(pad, pad, pad + source.width, pad + cropH)
        canvas.drawBitmap(source, srcRect, dstRect, null)
        return padded
    }

    suspend fun analyzeVoucherScreenshot(
        context: Context,
        imageUri: Uri
    ): Result<ParsedVoucherDraft> = withContext(Dispatchers.Default) {
        val bitmap = decodeScreenshotBitmap(context, imageUri)
        if (bitmap != null) {
            return@withContext analyzeVoucherBitmap(
                bitmap = bitmap,
                sourcePlatform = SourcePlatformOption.SCREENSHOT,
                recycleBitmap = true
            )
        }

        // Fallback if ImageDecoder/BitmapFactory could not decode bitmap directly
        val inputImage = InputImage.fromFilePath(context, imageUri)
        val scannerOptions = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val barcodeScanner = BarcodeScanning.getClient(scannerOptions)
        val textRecognizer = TextRecognition.getClient(
            ChineseTextRecognizerOptions.Builder().build()
        )
        try {
            val barcodes = runCatching { barcodeScanner.process(inputImage).await() }
                .getOrDefault(emptyList())
            val ordered = barcodes.mapNotNull { b ->
                val raw = b.rawValue?.trim().orEmpty()
                if (raw.isBlank()) null
                else DecodedBarcodeHit(
                    rawValue = raw,
                    format = mapMlKitFormat(b.format),
                    detectedSymbology = "MLKIT_${b.format}",
                    topY = b.boundingBox?.top ?: Int.MAX_VALUE,
                    leftX = b.boundingBox?.left ?: Int.MAX_VALUE
                )
            }.distinctBy { it.rawValue }.sortedWith(compareBy({ it.topY }, { it.leftX }))

            val recognizedText = runCatching { textRecognizer.process(inputImage).await().text }
                .getOrDefault("")

            if (ordered.isEmpty() && recognizedText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("這張圖片中未辨識到條碼或票券文字，請改用手動輸入或換一張較清晰的圖片。")
                )
            }

            Result.success(
                VoucherTextParser.parseText(
                    rawText = recognizedText,
                    defaultPlatform = SourcePlatformOption.SCREENSHOT,
                    detectedBarcode = ordered.getOrNull(0)?.rawValue,
                    detectedFormat = ordered.getOrNull(0)?.format,
                    detectedSecondaryBarcode = ordered.getOrNull(1)?.rawValue,
                    detectedSecondaryFormat = ordered.getOrNull(1)?.format
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Screenshot analysis fallback failed", e)
            Result.failure(e)
        } finally {
            barcodeScanner.close()
            textRecognizer.close()
        }
    }

    /**
     * Runs the full 3-stage dual-barcode + Chinese OCR pipeline on an in-memory Bitmap
     * (used by both screenshot import and live screen-capture widget).
     */
    suspend fun analyzeVoucherBitmap(
        bitmap: Bitmap,
        sourcePlatform: SourcePlatformOption = SourcePlatformOption.SCREENSHOT,
        recycleBitmap: Boolean = true
    ): Result<ParsedVoucherDraft> = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val scannerOptions = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val barcodeScanner = BarcodeScanning.getClient(scannerOptions)
        val textRecognizer = TextRecognition.getClient(
            ChineseTextRecognizerOptions.Builder().build()
        )

        try {
            val allHits = LinkedHashMap<String, DecodedBarcodeHit>()
            val detectedBoxes = mutableListOf<Rect>()

            fun mergeHits(hits: List<DecodedBarcodeHit>) {
                for (hit in hits) {
                    val existing = allHits[hit.rawValue]
                    if (existing == null || hit.topY < existing.topY) {
                        allHits[hit.rawValue] = hit
                    }
                }
            }

            // Stage 1: Full-image ML Kit scan
            val fullMlHits = scanBitmapWithMlKit(barcodeScanner, bitmap)
            mergeHits(fullMlHits.map { it.first })
            fullMlHits.mapNotNullTo(detectedBoxes) { it.second }

            // Stage 2: If < 2 barcodes found on bitmap, mask out detected barcode(s) and scan cropped bands above & below
            if (allHits.size < 2) {
                if (detectedBoxes.isNotEmpty()) {
                    val masked = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                    val canvas = Canvas(masked)
                    val whitePaint = Paint().apply { color = Color.WHITE }
                    for (box in detectedBoxes) {
                        val pad = max(8, box.height() / 10)
                        canvas.drawRect(
                            (box.left - pad).toFloat(),
                            (box.top - pad).toFloat(),
                            (box.right + pad).toFloat(),
                            (box.bottom + pad).toFloat(),
                            whitePaint
                        )
                    }
                    val maskedHits = scanBitmapWithMlKit(barcodeScanner, masked)
                    mergeHits(maskedHits.map { it.first })
                    masked.recycle()

                    if (allHits.size < 2) {
                        val anchor = detectedBoxes.first()
                        val anchorH = max(anchor.height(), 60)
                        val roiRanges = listOf(
                            anchor.bottom to min(bitmap.height, anchor.bottom + anchorH * 4),
                            (anchor.bottom + anchorH / 3) to min(bitmap.height, anchor.bottom + anchorH * 3),
                            max(0, anchor.top - anchorH * 4) to anchor.top
                        )
                        for ((roiTop, roiBottom) in roiRanges) {
                            if (allHits.size >= 2) break
                            val crop = cropWithQuietZone(bitmap, roiTop, roiBottom) ?: continue
                            val cropHits = scanBitmapWithMlKit(
                                scanner = barcodeScanner,
                                bitmap = crop,
                                offsetY = max(0, roiTop - 24),
                                offsetX = -24
                            )
                            mergeHits(cropHits.map { it.first })
                            crop.recycle()
                        }
                    }
                }

                // Stage 3: Pure-pixel ZXing multi-band + tight horizontal strip sweep
                if (allHits.size < 2) {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    val zxingHits = decodeBarcodesWithZxingFromPixels(pixels, bitmap.width, bitmap.height)
                    mergeHits(zxingHits)
                }
            }

            val recognizedText = try {
                textRecognizer.process(inputImage).await().text
            } catch (e: Exception) {
                Log.w(TAG, "OCR failed on bitmap", e)
                ""
            }

            val orderedDistinctBarcodes = allHits.values
                .sortedWith(compareBy<DecodedBarcodeHit>({ it.topY }, { it.leftX }))

            val primaryBarcode = orderedDistinctBarcodes.getOrNull(0)
            val secondaryBarcode = orderedDistinctBarcodes.getOrNull(1)

            val detectedValue = primaryBarcode?.rawValue
            val detectedFormat = primaryBarcode?.format
            val detectedSecondaryValue = secondaryBarcode?.rawValue
            val detectedSecondaryFormat = secondaryBarcode?.format

            if (detectedValue.isNullOrBlank() && recognizedText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("畫面上未辨識到條碼或票券文字，請確認條碼清晰顯示後再試。")
                )
            }

            val draft = VoucherTextParser.parseText(
                rawText = recognizedText,
                defaultPlatform = sourcePlatform,
                detectedBarcode = detectedValue,
                detectedFormat = detectedFormat,
                detectedSecondaryBarcode = detectedSecondaryValue,
                detectedSecondaryFormat = detectedSecondaryFormat
            )
            Result.success(draft)
        } catch (e: Exception) {
            Log.e(TAG, "Bitmap voucher analysis failed", e)
            Result.failure(e)
        } finally {
            barcodeScanner.close()
            textRecognizer.close()
            if (recycleBitmap && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}
