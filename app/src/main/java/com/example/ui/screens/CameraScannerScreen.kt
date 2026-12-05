package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.BarcodeFormatOption
import com.example.ui.theme.MonoFontFamily
import com.example.util.BarcodeHelper
import com.example.util.DecodedBarcodeHit
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class ScannedBarcodeResult(
    val primaryValue: String,
    val primaryFormat: BarcodeFormatOption,
    val secondaryValue: String = "",
    val secondaryFormat: BarcodeFormatOption = BarcodeFormatOption.CODE_128
)

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraScannerScreen(
    singleFieldLabel: String? = null,
    onBack: () -> Unit,
    onBarcodesDetected: (ScannedBarcodeResult) -> Unit,
    onPickScreenshotInstead: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isSingleFieldMode = singleFieldLabel != null

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    // For dual-barcode scanning (simultaneous capture or sequential 1 -> 2)
    var firstCaptured by remember { mutableStateOf<Pair<String, BarcodeFormatOption>?>(null) }
    var awaitingSecondScan by remember { mutableStateOf(false) }
    var autoSearchingSecond by remember { mutableStateOf(false) }

    val isPaused = remember { AtomicBoolean(false) }
    val firstValueRef = remember { AtomicReference<String?>(null) }
    val firstFormatRef = remember { AtomicReference<BarcodeFormatOption?>(null) }
    val firstTopYRef = remember { AtomicLong(Long.MAX_VALUE) }
    val firstSeenAtMsRef = remember { AtomicLong(0L) }
    val lastZxingRunAtMs = remember { AtomicLong(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1412))
    ) {
        if (hasCameraPermission) {
            val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
            val barcodeScanner = remember {
                val options = BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                    .build()
                BarcodeScanning.getClient(options)
            }

            DisposableEffect(Unit) {
                onDispose {
                    barcodeScanner.close()
                    analysisExecutor.shutdown()
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val resolutionSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(1280, 720),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                if (mediaImage != null && !isPaused.get()) {
                                    val rotation = imageProxy.imageInfo.rotationDegrees
                                    val yPlane = imageProxy.planes.firstOrNull()
                                    val yRowStride = yPlane?.rowStride ?: 0
                                    val imgWidth = imageProxy.width
                                    val imgHeight = imageProxy.height
                                    // Copy Y-plane bytes only periodically for ZXing multi-band fallback
                                    val nowMs = System.currentTimeMillis()
                                    val shouldExtractY = !isSingleFieldMode &&
                                        yPlane != null &&
                                        (nowMs - lastZxingRunAtMs.get() >= 250L)
                                    val yCopy: ByteArray? = if (shouldExtractY && yPlane != null) {
                                        val buf = yPlane.buffer
                                        val bytes = ByteArray(buf.remaining())
                                        buf.get(bytes)
                                        buf.rewind()
                                        bytes
                                    } else {
                                        null
                                    }

                                    val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                                    barcodeScanner.process(inputImage)
                                        .addOnSuccessListener { barcodes ->
                                            val merged = LinkedHashMap<String, DecodedBarcodeHit>()
                                            barcodes.forEach { b ->
                                                val raw = b.rawValue?.trim().orEmpty()
                                                if (raw.isNotBlank()) {
                                                    merged[raw] = DecodedBarcodeHit(
                                                        rawValue = raw,
                                                        format = BarcodeHelper.mapMlKitFormat(b.format),
                                                        detectedSymbology = "MLKIT_${b.format}",
                                                        topY = b.boundingBox?.top ?: Int.MAX_VALUE,
                                                        leftX = b.boundingBox?.left ?: Int.MAX_VALUE
                                                    )
                                                }
                                            }

                                            // If ML Kit found < 2 barcodes, run fast ZXing multi-band scan on the upright Y-plane
                                            if (!isSingleFieldMode && merged.size < 2 && yCopy != null) {
                                                lastZxingRunAtMs.set(System.currentTimeMillis())
                                                val zxingHits = BarcodeHelper.decodeBarcodesFromYPlane(
                                                    yBytes = yCopy,
                                                    rowStride = yRowStride,
                                                    width = imgWidth,
                                                    height = imgHeight,
                                                    rotationDegrees = rotation
                                                )
                                                zxingHits.forEach { hit ->
                                                    if (!merged.containsKey(hit.rawValue)) {
                                                        merged[hit.rawValue] = hit
                                                    }
                                                }
                                            }

                                            val distinct = merged.values.sortedWith(
                                                compareBy<DecodedBarcodeHit>({ it.topY }, { it.leftX })
                                            )
                                            if (distinct.isEmpty()) return@addOnSuccessListener

                                            val existingFirst = firstValueRef.get()
                                            if (isSingleFieldMode) {
                                                val match = distinct.first()
                                                if (isPaused.compareAndSet(false, true)) {
                                                    previewView.post {
                                                        onBarcodesDetected(
                                                            ScannedBarcodeResult(
                                                                primaryValue = match.rawValue,
                                                                primaryFormat = match.format
                                                            )
                                                        )
                                                    }
                                                }
                                            } else if (distinct.size >= 2 && existingFirst == null) {
                                                // Both barcodes decoded simultaneously in one frame!
                                                if (isPaused.compareAndSet(false, true)) {
                                                    val b1 = distinct[0]
                                                    val b2 = distinct[1]
                                                    val result = ScannedBarcodeResult(
                                                        primaryValue = b1.rawValue,
                                                        primaryFormat = b1.format,
                                                        secondaryValue = b2.rawValue,
                                                        secondaryFormat = b2.format
                                                    )
                                                    previewView.post {
                                                        onBarcodesDetected(result)
                                                    }
                                                }
                                            } else if (existingFirst == null) {
                                                // Saw 1 barcode: start brief 500ms grace window to catch barcode #2 automatically
                                                val b1 = distinct[0]
                                                if (firstValueRef.compareAndSet(null, b1.rawValue)) {
                                                    firstFormatRef.set(b1.format)
                                                    firstTopYRef.set(b1.topY.toLong())
                                                    firstSeenAtMsRef.set(System.currentTimeMillis())
                                                    previewView.post {
                                                        autoSearchingSecond = true
                                                    }
                                                }
                                            } else {
                                                // Check if a second distinct barcode appeared!
                                                val secondMatch = distinct.firstOrNull {
                                                    it.rawValue != existingFirst
                                                }
                                                if (secondMatch != null && isPaused.compareAndSet(false, true)) {
                                                    val fmt1 = firstFormatRef.get() ?: BarcodeFormatOption.CODE_128
                                                    val top1 = firstTopYRef.get()
                                                    // Preserve top-to-bottom ordering if both are from the same scene
                                                    val orderedResult = if (
                                                        top1 < Long.MAX_VALUE &&
                                                        secondMatch.topY < top1 &&
                                                        firstCaptured == null
                                                    ) {
                                                        ScannedBarcodeResult(
                                                            primaryValue = secondMatch.rawValue,
                                                            primaryFormat = secondMatch.format,
                                                            secondaryValue = existingFirst,
                                                            secondaryFormat = fmt1
                                                        )
                                                    } else {
                                                        ScannedBarcodeResult(
                                                            primaryValue = existingFirst,
                                                            primaryFormat = fmt1,
                                                            secondaryValue = secondMatch.rawValue,
                                                            secondaryFormat = secondMatch.format
                                                        )
                                                    }
                                                    previewView.post {
                                                        autoSearchingSecond = false
                                                        onBarcodesDetected(orderedResult)
                                                    }
                                                } else if (
                                                    firstCaptured == null &&
                                                    System.currentTimeMillis() - firstSeenAtMsRef.get() >= 550L
                                                ) {
                                                    // Grace window elapsed with only 1 barcode visible -> show manual step 2 controls
                                                    if (isPaused.compareAndSet(false, true)) {
                                                        val fmt1 = firstFormatRef.get() ?: BarcodeFormatOption.CODE_128
                                                        previewView.post {
                                                            autoSearchingSecond = false
                                                            firstCaptured = existingFirst to fmt1
                                                            awaitingSecondScan = false
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                } else {
                                    imageProxy.close()
                                }
                            }

                            cameraProvider.unbindAll()
                            boundCamera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                        } catch (e: Exception) {
                            Log.e("CameraScanner", "Failed to bind CameraX use cases", e)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Viewfinder Frame Overlay
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(220.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        border = BorderStroke(
                            width = 3.dp,
                            color = if (awaitingSecondScan) Color(0xFF34D399) else Color(0xFF60A5FA)
                        )
                    ) {}
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.68f)
                    ) {
                        Text(
                            text = when {
                                singleFieldLabel != null -> singleFieldLabel
                                autoSearchingSecond -> "已掃到條碼 1，正在自動尋找第二段條碼…"
                                awaitingSecondScan -> "請對準「第二段條碼」（已自動略過第一段）"
                                firstCaptured != null -> "已掃到第一段條碼，請選擇繼續掃第二段或直接完成"
                                else -> "可同時框入兩組條碼，或依序掃描 7-11 兩段條碼"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        } else {
            // Graceful camera permission denied / fallback state
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "需要相機權限以掃描商品卡條碼",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "您也可以改用「從相簿選擇截圖」功能，會自動一次辨識截圖中的兩組條碼與金額。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("request_camera_permission_button")
                ) {
                    Text("允許開啟相機")
                }
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = onPickScreenshotInstead,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("scanner_fallback_screenshot_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("改從相簿挑選截圖")
                }
            }
        }

        // Top Bar Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("scanner_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White
                    )
                }
            }

            if (hasCameraPermission) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            boundCamera?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier.testTag("scanner_torch_button")
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = if (torchEnabled) "關閉手電筒" else "開啟手電筒",
                            tint = if (torchEnabled) Color(0xFFFFD54F) else Color.White
                        )
                    }
                }
            }
        }

        // Bottom Controls / Dual-Barcode Step Confirmation Panel
        if (hasCameraPermission) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val captured = firstCaptured
                if (captured != null && !isSingleFieldMode) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF0F172A).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "已掃描條碼 1（${captured.second.label}）",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = captured.first,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            AnimatedVisibility(visible = awaitingSecondScan) {
                                Text(
                                    text = "正在等待掃描「條碼 2」… 請將下方第二組條碼對準綠框。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF6EE7B7)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!awaitingSecondScan) {
                                    Button(
                                        onClick = {
                                            awaitingSecondScan = true
                                            isPaused.set(false)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("scanner_scan_second_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.QrCodeScanner,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("繼續掃條碼 2")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        onBarcodesDetected(
                                            ScannedBarcodeResult(
                                                primaryValue = captured.first,
                                                primaryFormat = captured.second
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("scanner_finish_single_button"),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = if (awaitingSecondScan) "略過，用 1 組完成" else "只有 1 組，下一步",
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onPickScreenshotInstead,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("scanner_pick_screenshot_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("改從相簿截圖匯入（支援雙條碼）", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
