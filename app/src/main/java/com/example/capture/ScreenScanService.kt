package com.example.capture

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalGiftCardRepository
import com.example.data.local.ScreenScanSaveOutcome
import com.example.data.local.WalletDatabase
import com.example.data.model.SourcePlatformOption
import com.example.util.BarcodeHelper
import com.example.widget.WalletWidgetProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Foreground MediaProjection service that provides a compact draggable floating pill
 * (when overlay permission is granted) plus a persistent notification capture button
 * so users can scan vouchers directly from any app screen into 拾券 without manual screenshots.
 */
class ScreenScanService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var readerThread: HandlerThread? = null
    private var readerHandler: Handler? = null

    private var captureWidth = 1080
    private var captureHeight = 1920
    private var captureDensityDpi = 320

    private var overlayRoot: LinearLayout? = null
    private var scanLabelView: TextView? = null
    private var pillBackground: GradientDrawable? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    private val isCapturing = AtomicBoolean(false)
    private val pendingFrameDeferred = AtomicReference<CompletableDeferred<Bitmap?>?>(null)
    private val lastFrameLock = Any()
    private var lastFramePixels: ByteArray? = null
    private var lastFrameRowStride: Int = 0
    private var lastFramePixelStride: Int = 4

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system")
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startProjectionSession(resultCode, resultData)
            }
            ACTION_CAPTURE_NOW -> {
                triggerSingleScreenScan(fromNotification = true)
            }
            ACTION_STOP -> {
                stopSelf()
            }
            else -> {
                if (mediaProjection == null) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startProjectionSession(resultCode: Int, resultData: Intent) {
        tearDownProjectionOnly()

        val notification = buildOngoingNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(ONGOING_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground mediaProjection service", e)
            Toast.makeText(this, "無法啟動螢幕掃描服務，請再試一次", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }

        val projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, resultData)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get MediaProjection", e)
            null
        }
        if (projection == null) {
            Toast.makeText(this, "螢幕擷取授權無效，請重新開啟", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        computeCaptureDimensions()
        val thread = HandlerThread("ScreenScanReader").apply { start() }
        val handler = Handler(thread.looper)
        readerThread = thread
        readerHandler = handler

        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            var image: Image? = null
            try {
                image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                val deferred = pendingFrameDeferred.getAndSet(null)
                if (deferred != null) {
                    val bmp = imageToBitmap(image)
                    deferred.complete(bmp)
                } else {
                    cacheLatestFrameBytes(image)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error acquiring virtual display frame", e)
                pendingFrameDeferred.getAndSet(null)?.complete(null)
            } finally {
                image?.close()
            }
        }, handler)
        imageReader = reader

        try {
            virtualDisplay = projection.createVirtualDisplay(
                "ShiQuanScreenScan",
                captureWidth,
                captureHeight,
                captureDensityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create VirtualDisplay", e)
            Toast.makeText(this, "建立螢幕擷取通道失敗", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }

        ScreenScanState.markStarted()

        if (Settings.canDrawOverlays(this)) {
            showFloatingPill()
            Toast.makeText(this, "螢幕即掃已啟動！切到票券畫面點「掃螢幕」即可收納", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "螢幕即掃已啟動！請下拉通知列點擊「立即掃描螢幕」", Toast.LENGTH_LONG).show()
        }
    }

    private fun computeCaptureDimensions() {
        val wm = windowManager
        val rawW: Int
        val rawH: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.maximumWindowMetrics.bounds
            rawW = bounds.width()
            rawH = bounds.height()
            captureDensityDpi = resources.configuration.densityDpi
        } else {
            val dm = resources.displayMetrics
            rawW = dm.widthPixels
            rawH = dm.heightPixels
            captureDensityDpi = dm.densityDpi
        }
        val maxSide = max(rawW, rawH)
        val scale = if (maxSide > 2160) 2160f / maxSide else 1f
        captureWidth = max(360, (rawW * scale).roundToInt())
        captureHeight = max(360, (rawH * scale).roundToInt())
    }

    private fun cacheLatestFrameBytes(image: Image) {
        val plane = image.planes.firstOrNull() ?: return
        val buffer = plane.buffer
        val size = buffer.remaining()
        if (size <= 0) return
        synchronized(lastFrameLock) {
            val existing = lastFramePixels
            val target = if (existing != null && existing.size == size) existing else ByteArray(size)
            buffer.get(target)
            lastFramePixels = target
            lastFrameRowStride = plane.rowStride
            lastFramePixelStride = plane.pixelStride
        }
    }

    private fun copyCachedFrameBitmap(): Bitmap? {
        synchronized(lastFrameLock) {
            val bytes = lastFramePixels ?: return null
            val pixelStride = lastFramePixelStride.coerceAtLeast(1)
            val rowStride = lastFrameRowStride
            val rowPadding = rowStride - pixelStride * captureWidth
            val paddedWidth = captureWidth + rowPadding / pixelStride
            if (paddedWidth <= 0 || captureHeight <= 0) return null
            val paddedBitmap = Bitmap.createBitmap(paddedWidth, captureHeight, Bitmap.Config.ARGB_8888)
            paddedBitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(bytes))
            return if (paddedWidth != captureWidth) {
                val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, captureWidth, captureHeight)
                paddedBitmap.recycle()
                cropped
            } else {
                paddedBitmap
            }
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride.coerceAtLeast(1)
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * captureWidth
        val paddedWidth = captureWidth + rowPadding / pixelStride
        if (paddedWidth <= 0 || captureHeight <= 0) return null
        val paddedBitmap = Bitmap.createBitmap(paddedWidth, captureHeight, Bitmap.Config.ARGB_8888)
        paddedBitmap.copyPixelsFromBuffer(buffer)
        return if (paddedWidth != captureWidth) {
            val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, captureWidth, captureHeight)
            paddedBitmap.recycle()
            cropped
        } else {
            paddedBitmap
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingPill() {
        removeFloatingPill()
        val wm = windowManager ?: return

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(COLOR_PILL_IDLE)
            setStroke(dp(1), Color.argb(70, 255, 255, 255))
        }
        pillBackground = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            elevation = dp(8).toFloat()
            setPadding(dp(14), dp(8), dp(8), dp(8))
        }

        val scanText = TextView(this).apply {
            text = "掃螢幕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(4), dp(10), dp(4))
        }
        scanLabelView = scanText

        val closeBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(46, 255, 255, 255))
        }
        val closeButton = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            background = closeBg
            contentDescription = "關閉螢幕即掃"
            setOnClickListener { stopSelf() }
        }
        val closeLp = LinearLayout.LayoutParams(dp(28), dp(28))

        root.addView(scanText)
        root.addView(closeButton, closeLp)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = (resources.displayMetrics.heightPixels * 0.28f).roundToInt()
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startRawX = 0f
        var startRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var isDragging = false

        scanText.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val screenW = resources.displayMetrics.widthPixels
                        val screenH = resources.displayMetrics.heightPixels
                        params.x = (startParamX + dx.roundToInt()).coerceIn(0, max(0, screenW - root.width))
                        params.y = (startParamY + dy.roundToInt()).coerceIn(dp(24), max(dp(24), screenH - root.height - dp(24)))
                        runCatching { wm.updateViewLayout(root, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        triggerSingleScreenScan(fromNotification = false)
                    } else {
                        // Snap to nearest horizontal screen edge so pill stays neatly tucked out of the way
                        val screenW = resources.displayMetrics.widthPixels
                        val centerX = params.x + root.width / 2
                        params.x = if (centerX < screenW / 2) dp(10) else max(dp(10), screenW - root.width - dp(10))
                        runCatching { wm.updateViewLayout(root, params) }
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(root, params)
            overlayRoot = root
            overlayParams = params
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach floating scan pill", e)
        }
    }

    private fun triggerSingleScreenScan(fromNotification: Boolean) {
        if (mediaProjection == null || imageReader == null) {
            Toast.makeText(this, "螢幕掃描尚未就緒，請重新開啟小工具", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isCapturing.compareAndSet(false, true)) return

        serviceScope.launch {
            try {
                updatePillUi("辨識中…", COLOR_PILL_SCANNING)
                overlayRoot?.visibility = View.INVISIBLE

                // Wait briefly so our floating pill hides (or notification shade collapses) before snapping the frame
                delay(if (fromNotification) 450L else 140L)

                val frameDeferred = CompletableDeferred<Bitmap?>()
                pendingFrameDeferred.set(frameDeferred)
                var bitmap = withTimeoutOrNull(450L) { frameDeferred.await() }
                pendingFrameDeferred.set(null)

                if (bitmap == null) {
                    bitmap = withContext(Dispatchers.Default) { copyCachedFrameBitmap() }
                }

                overlayRoot?.visibility = View.VISIBLE

                if (bitmap == null) {
                    showScanFeedback("擷取失敗", COLOR_PILL_ERROR, "暫時無法擷取畫面，請滑動一下螢幕再試")
                    return@launch
                }

                val analysisResult = BarcodeHelper.analyzeVoucherBitmap(
                    bitmap = bitmap,
                    sourcePlatform = SourcePlatformOption.SCREENSHOT,
                    recycleBitmap = true
                )

                analysisResult.onSuccess { draft ->
                    if (draft.cardNumber.isBlank()) {
                        showScanFeedback(
                            pillText = "未見條碼",
                            pillColor = COLOR_PILL_WARN,
                            toastText = "畫面上未偵測到條碼，請捲動至條碼處再點一次"
                        )
                        return@onSuccess
                    }

                    val repo = LocalGiftCardRepository(
                        database = WalletDatabase.getInstance(applicationContext),
                        onDataChanged = { WalletWidgetProvider.requestUpdate(applicationContext) }
                    )
                    val saveResult = withContext(Dispatchers.IO) {
                        repo.saveScannedDraftIfNew(draft)
                    }
                    saveResult.onSuccess { outcome ->
                        when (outcome) {
                            is ScreenScanSaveOutcome.Saved -> {
                                ScreenScanState.incrementCaptured()
                                val card = outcome.card
                                val dualNote = if (card.hasSecondaryBarcode) "（雙條碼）" else ""
                                val summary = "${card.brand.shortBadge} ${card.formattedRemaining()}$dualNote"
                                showScanFeedback(
                                    pillText = "✓ 已收入",
                                    pillColor = COLOR_PILL_SUCCESS,
                                    toastText = "已自動收入拾券：$summary"
                                )
                                postCapturedCardNotification(
                                    cardId = card.id,
                                    title = "已收入：${card.title}",
                                    subtitle = "$summary · 點擊查看或微調"
                                )
                            }
                            is ScreenScanSaveOutcome.Duplicate -> {
                                showScanFeedback(
                                    pillText = "已在票夾",
                                    pillColor = COLOR_PILL_WARN,
                                    toastText = "此條碼已在票夾中：${outcome.existingCard.title}"
                                )
                            }
                        }
                    }.onFailure { err ->
                        showScanFeedback(
                            pillText = "儲存失敗",
                            pillColor = COLOR_PILL_ERROR,
                            toastText = err.localizedMessage ?: "儲存票券失敗"
                        )
                    }
                }.onFailure {
                    showScanFeedback(
                        pillText = "未見條碼",
                        pillColor = COLOR_PILL_WARN,
                        toastText = "畫面上未辨識到條碼，請確認條碼清楚顯示後再試"
                    )
                }
            } finally {
                overlayRoot?.visibility = View.VISIBLE
                isCapturing.set(false)
            }
        }
    }

    private fun showScanFeedback(pillText: String, pillColor: Int, toastText: String) {
        updatePillUi(pillText, pillColor)
        Toast.makeText(this, toastText, Toast.LENGTH_SHORT).show()
        serviceScope.launch {
            delay(2200L)
            if (!isCapturing.get()) {
                val count = ScreenScanState.sessionCapturedCount.value
                val idleLabel = if (count > 0) "掃螢幕 ($count)" else "掃螢幕"
                updatePillUi(idleLabel, COLOR_PILL_IDLE)
            }
        }
    }

    private fun updatePillUi(label: String, bgColor: Int) {
        scanLabelView?.text = label
        pillBackground?.setColor(bgColor)
    }

    private fun removeFloatingPill() {
        val root = overlayRoot ?: return
        runCatching { windowManager?.removeView(root) }
        overlayRoot = null
        scanLabelView = null
        pillBackground = null
        overlayParams = null
    }

    private fun tearDownProjectionOnly() {
        pendingFrameDeferred.getAndSet(null)?.complete(null)
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { readerThread?.quitSafely() }
        readerThread = null
        readerHandler = null
        synchronized(lastFrameLock) {
            lastFramePixels = null
        }
    }

    override fun onDestroy() {
        removeFloatingPill()
        tearDownProjectionOnly()
        ScreenScanState.markStopped()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val ongoingChannel = NotificationChannel(
                CHANNEL_ONGOING,
                "螢幕即掃服務",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "於背景待命，點擊即可掃描目前螢幕上的票券條碼"
                setShowBadge(false)
            }
            val resultChannel = NotificationChannel(
                CHANNEL_RESULT,
                "掃描收納結果",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "顯示剛剛透過螢幕即掃收入的票券資訊"
            }
            nm.createNotificationChannel(ongoingChannel)
            nm.createNotificationChannel(resultChannel)
        }
    }

    private fun buildOngoingNotification(): Notification {
        val captureIntent = Intent(this, ScreenScanService::class.java).apply {
            action = ACTION_CAPTURE_NOW
        }
        val capturePi = PendingIntent.getService(
            this,
            REQ_CAPTURE,
            captureIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenScanService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            REQ_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_screen_scan_tile)
            .setContentTitle("拾券・螢幕即掃待命中")
            .setContentText("切到票券畫面後，點懸浮「掃螢幕」或下方按鈕即可辨識收納")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppPi)
            .addAction(0, "立即掃描螢幕", capturePi)
            .addAction(0, "關閉", stopPi)
            .build()
    }

    private fun postCapturedCardNotification(cardId: String, title: String, subtitle: String) {
        val openCardIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_CARD_ID, cardId)
        }
        val pi = PendingIntent.getActivity(
            this,
            cardId.hashCode(),
            openCardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_screen_scan_tile)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(RESULT_NOTIFICATION_BASE_ID + (cardId.hashCode() and 0xFF), notification)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).roundToInt()

    companion object {
        private const val TAG = "ScreenScanService"
        private const val CHANNEL_ONGOING = "shiquan_screen_scan_ongoing"
        private const val CHANNEL_RESULT = "shiquan_screen_scan_result"
        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val RESULT_NOTIFICATION_BASE_ID = 4200
        private const val REQ_CAPTURE = 4102
        private const val REQ_STOP = 4103
        private const val REQ_OPEN_APP = 4104

        const val ACTION_START = "com.example.capture.ACTION_START"
        const val ACTION_CAPTURE_NOW = "com.example.capture.ACTION_CAPTURE_NOW"
        const val ACTION_STOP = "com.example.capture.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private val COLOR_PILL_IDLE = Color.parseColor("#0F172A")
        private val COLOR_PILL_SCANNING = Color.parseColor("#1D4ED8")
        private val COLOR_PILL_SUCCESS = Color.parseColor("#059669")
        private val COLOR_PILL_WARN = Color.parseColor("#D97706")
        private val COLOR_PILL_ERROR = Color.parseColor("#DC2626")

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, ScreenScanService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, ScreenScanService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
