package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.capture.ScreenScanRequestActivity
import com.example.capture.ScreenScanService
import com.example.capture.ScreenScanState
import com.example.data.local.LocalGiftCardRepository
import com.example.data.local.WalletBackupCodec
import com.example.data.local.WalletDatabase
import com.example.widget.WalletWidgetProvider
import com.example.data.model.CardStatus
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.security.VaultCrypto
import com.example.ui.screens.AddEditCardScreen
import com.example.ui.screens.BarcodeFieldTarget
import com.example.ui.screens.BatchImportReviewScreen
import com.example.ui.screens.CameraScannerScreen
import com.example.ui.screens.CardDetailScreen
import com.example.ui.screens.CheckoutCarouselScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.ScannedBarcodeResult
import com.example.ui.screens.ScannedFieldUpdate
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmsImportScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.TWGiftCardTheme
import com.example.util.BarcodeHelper
import com.example.util.VoucherTextParser
import com.example.viewmodel.WalletViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ROUTE_WALLET = "wallet"
private const val ROUTE_INSIGHTS = "insights"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_DETAIL = "detail/{cardId}"
private const val ROUTE_ADD = "add"
private const val ROUTE_EDIT = "edit/{cardId}"
private const val ROUTE_SMS_IMPORT = "sms_import"
private const val ROUTE_SCANNER = "scanner"
private const val ROUTE_BATCH_IMPORT = "batch_import"
private const val ROUTE_CHECKOUT = "checkout"

class MainActivity : ComponentActivity() {

    private var incomingSharedText by mutableStateOf<String?>(null)
    private var incomingOpenCardId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            TWGiftCardTheme {
                LocalWalletApp(
                    sharedText = incomingSharedText,
                    onSharedTextConsumed = { incomingSharedText = null },
                    openCardId = incomingOpenCardId,
                    onOpenCardIdConsumed = { incomingOpenCardId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                incomingSharedText = shared
            }
        }
        val cardId = intent?.getStringExtra(EXTRA_OPEN_CARD_ID)
        if (!cardId.isNullOrBlank()) {
            incomingOpenCardId = cardId
        }
    }

    companion object {
        const val EXTRA_OPEN_CARD_ID = "extra_open_card_id"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocalWalletApp(
    sharedText: String?,
    onSharedTextConsumed: () -> Unit,
    openCardId: String?,
    onOpenCardIdConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val walletViewModel: WalletViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val database = WalletDatabase.getInstance(app.applicationContext)
                WalletViewModel(
                    repository = LocalGiftCardRepository(
                        database = database,
                        onDataChanged = { WalletWidgetProvider.requestUpdate(app.applicationContext) }
                    )
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_WALLET

    val cardsState by walletViewModel.cardsState.collectAsStateWithLifecycle()
    val filteredCards by walletViewModel.filteredCards.collectAsStateWithLifecycle()
    val summary by walletViewModel.walletSummary.collectAsStateWithLifecycle()
    val searchQuery by walletViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedBrandId by walletViewModel.selectedBrandId.collectAsStateWithLifecycle()
    val statusFilter by walletViewModel.statusFilter.collectAsStateWithLifecycle()
    val transactionsState by walletViewModel.selectedCardTransactions.collectAsStateWithLifecycle()
    val shareLogsState by walletViewModel.selectedCardShareLogs.collectAsStateWithLifecycle()
    val pendingDraft by walletViewModel.pendingDraft.collectAsStateWithLifecycle()
    val batchDrafts by walletViewModel.batchDrafts.collectAsStateWithLifecycle()
    val checkoutQueueIds by walletViewModel.checkoutQueueIds.collectAsStateWithLifecycle()
    val snackbarMessage by walletViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isSaving by walletViewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showImportSheet by remember { mutableStateOf(false) }
    var isWalletMultiSelectActive by remember { mutableStateOf(false) }
    var isProcessingImage by remember { mutableStateOf(false) }
    var imageProcessingLabel by remember { mutableStateOf("正在辨識截圖中的條碼與金額…") }
    var pendingSmsText by remember { mutableStateOf<String?>(null) }
    var activeScanTarget by remember { mutableStateOf<BarcodeFieldTarget?>(null) }
    var pendingScannedField by remember { mutableStateOf<ScannedFieldUpdate?>(null) }
    var pendingFormScreenshotBarcodes by remember { mutableStateOf<ScannedBarcodeResult?>(null) }

    // Backup Export & Import State (Zero-permission Android SAF)
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var pendingImportRawJson by remember { mutableStateOf<String?>(null) }
    var pendingImportIsEncrypted by remember { mutableStateOf(false) }

    // Screen-Scan floating tool state
    val isScreenScanRunning by ScreenScanState.isRunning.collectAsStateWithLifecycle()
    val screenScanSessionCount by ScreenScanState.sessionCapturedCount.collectAsStateWithLifecycle()
    var showOverlayPermissionDialog by remember { mutableStateOf(false) }

    val startScreenScanActivityNow: () -> Unit = {
        context.startActivity(
            ScreenScanRequestActivity.createLaunchIntent(
                context = context,
                moveToHomeOnStart = true,
                toggleIfRunning = false
            )
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        if (Settings.canDrawOverlays(context)) {
            startScreenScanActivityNow()
        } else {
            showOverlayPermissionDialog = true
        }
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        if (Settings.canDrawOverlays(context)) {
            startScreenScanActivityNow()
        } else {
            walletViewModel.postMessage("尚未開啟懸浮權限，您仍可選擇「用通知列掃描」")
        }
    }

    val launchOrToggleScreenScan: () -> Unit = {
        if (isScreenScanRunning) {
            context.startService(ScreenScanService.createStopIntent(context))
            walletViewModel.postMessage("已關閉螢幕即掃小工具")
        } else {
            val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED

            if (needsNotifPerm) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (Settings.canDrawOverlays(context)) {
                startScreenScanActivityNow()
            } else {
                showOverlayPermissionDialog = true
            }
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val jsonToSave = pendingExportJson
        pendingExportJson = null
        if (uri != null && jsonToSave != null) {
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(jsonToSave.toByteArray(StandardCharsets.UTF_8))
                            out.flush()
                        } ?: throw IllegalStateException("無法寫入所選檔案位置")
                    }
                }
                writeResult.onSuccess {
                    walletViewModel.postMessage("已成功匯出本機票券備份檔！")
                }.onFailure { err ->
                    walletViewModel.postMessage(err.localizedMessage ?: "寫入備份檔失敗")
                }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(StandardCharsets.UTF_8).readText()
                        } ?: throw IllegalStateException("無法讀取所選備份檔")
                    }
                }
                readResult.onSuccess { rawText ->
                    if (rawText.isBlank()) {
                        walletViewModel.postMessage("所選檔案內容為空")
                    } else {
                        pendingImportIsEncrypted = WalletBackupCodec.isEncryptedBackup(rawText)
                        pendingImportRawJson = rawText
                    }
                }.onFailure { err ->
                    walletViewModel.postMessage(err.localizedMessage ?: "讀取備份檔失敗")
                }
            }
        }
    }

    // Zero-permission Android Photo Picker supporting single or multi-select (up to 20 screenshots)
    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessingImage = true
                if (uris.size == 1) {
                    imageProcessingLabel = "正在辨識截圖中的雙條碼與金額…"
                    val result = BarcodeHelper.analyzeVoucherScreenshot(context, uris.first())
                    isProcessingImage = false
                    result.onSuccess { draft ->
                        walletViewModel.setPendingDraft(draft)
                        navController.navigate(ROUTE_ADD)
                    }.onFailure { err ->
                        walletViewModel.postMessage(
                            err.localizedMessage ?: "截圖中未找到可辨識的條碼或票券資訊"
                        )
                    }
                } else {
                    val collectedDrafts = mutableListOf<ParsedVoucherDraft>()
                    uris.forEachIndexed { idx, uri ->
                        imageProcessingLabel = "正在批次辨識第 ${idx + 1} / ${uris.size} 張截圖…"
                        val res = BarcodeHelper.analyzeVoucherScreenshot(context, uri)
                        res.onSuccess { draft ->
                            collectedDrafts.add(draft)
                        }.onFailure {
                            collectedDrafts.add(
                                ParsedVoucherDraft(
                                    brandId = "other",
                                    brandName = "其他台灣商家",
                                    title = "第 ${idx + 1} 張截圖（未辨識出條碼）",
                                    sourcePlatform = SourcePlatformOption.SCREENSHOT
                                )
                            )
                        }
                    }
                    isProcessingImage = false
                    if (collectedDrafts.isEmpty()) {
                        walletViewModel.postMessage("選取的截圖中皆未找到可辨識的條碼")
                    } else {
                        walletViewModel.setBatchDrafts(collectedDrafts)
                        navController.navigate(ROUTE_BATCH_IMPORT)
                    }
                }
            }
        }
    }

    // Zero-permission Photo Picker used inside Add/Edit form to auto-fill Barcode 1 & Barcode 2
    val formScreenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingImage = true
                val result = BarcodeHelper.analyzeVoucherScreenshot(context, uri)
                isProcessingImage = false
                result.onSuccess { draft ->
                    if (draft.cardNumber.isBlank() && draft.secondaryBarcode.isBlank()) {
                        walletViewModel.postMessage("這張截圖中未偵測到條碼，請確認圖片清晰度")
                    } else {
                        pendingFormScreenshotBarcodes = ScannedBarcodeResult(
                            primaryValue = draft.cardNumber,
                            primaryFormat = draft.barcodeFormat,
                            secondaryValue = draft.secondaryBarcode,
                            secondaryFormat = draft.secondaryBarcodeFormat
                        )
                        val count = listOf(draft.cardNumber, draft.secondaryBarcode).count { it.isNotBlank() }
                        walletViewModel.postMessage(
                            if (count >= 2) "已自動辨識並帶入 2 組條碼！" else "已辨識並帶入 1 組條碼"
                        )
                    }
                }.onFailure { err ->
                    walletViewModel.postMessage(
                        err.localizedMessage ?: "無法辨識截圖中的條碼"
                    )
                }
            }
        }
    }

    val launchScreenshotPicker: () -> Unit = {
        screenshotPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFormScreenshotPicker: () -> Unit = {
        formScreenshotPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    // Open SMS import screen automatically if user shared an SMS into 拾券
    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            pendingSmsText = sharedText
            onSharedTextConsumed()
            navController.navigate(ROUTE_SMS_IMPORT)
        }
    }

    // Open specific card detail when user taps a Screen-Scan result notification
    LaunchedEffect(openCardId) {
        if (!openCardId.isNullOrBlank()) {
            walletViewModel.selectCard(openCardId)
            onOpenCardIdConsumed()
            navController.navigate("detail/$openCardId")
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            walletViewModel.consumeSnackbar()
        }
    }

    val pinHomeWidget: () -> Unit = {
        val requested = WalletWidgetProvider.requestPinWidget(context)
        if (requested) {
            walletViewModel.postMessage("請在彈出視窗點擊「新增」即可釘選到桌面！")
        } else {
            walletViewModel.postMessage("請長按手機桌面空白處 →「小工具」→ 拖曳「拾券・螢幕即掃」")
        }
    }

    val isTopLevelRoute = currentRoute == ROUTE_WALLET ||
        currentRoute == ROUTE_INSIGHTS ||
        currentRoute == ROUTE_SETTINGS
    val allCards = (cardsState as? UiState.Success)?.data ?: emptyList()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 640.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail && isTopLevelRoute) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    NavigationRailItem(
                        selected = currentRoute == ROUTE_WALLET,
                        onClick = {
                            navController.navigate(ROUTE_WALLET) {
                                popUpTo(ROUTE_WALLET) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_WALLET) {
                                    Icons.Rounded.AccountBalanceWallet
                                } else {
                                    Icons.Outlined.AccountBalanceWallet
                                },
                                contentDescription = stringResource(R.string.nav_wallet)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_wallet)) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == ROUTE_INSIGHTS,
                        onClick = {
                            navController.navigate(ROUTE_INSIGHTS) {
                                popUpTo(ROUTE_WALLET)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_INSIGHTS) {
                                    Icons.Rounded.Insights
                                } else {
                                    Icons.Outlined.Insights
                                },
                                contentDescription = stringResource(R.string.nav_insights)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_insights)) }
                    )
                    NavigationRailItem(
                        selected = currentRoute == ROUTE_SETTINGS,
                        onClick = {
                            navController.navigate(ROUTE_SETTINGS) {
                                popUpTo(ROUTE_WALLET)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == ROUTE_SETTINGS) {
                                    Icons.Rounded.Settings
                                } else {
                                    Icons.Outlined.Settings
                                },
                                contentDescription = stringResource(R.string.nav_settings)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_settings)) }
                    )
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (isTopLevelRoute) {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            },
                            actions = {
                                if (currentRoute == ROUTE_WALLET) {
                                    IconButton(
                                        onClick = pinHomeWidget,
                                        modifier = Modifier.testTag("topbar_pin_widget_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Widgets,
                                            contentDescription = "加入桌面小工具",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!useNavRail && isTopLevelRoute) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_WALLET,
                                onClick = {
                                    navController.navigate(ROUTE_WALLET) {
                                        popUpTo(ROUTE_WALLET) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_WALLET) {
                                            Icons.Rounded.AccountBalanceWallet
                                        } else {
                                            Icons.Outlined.AccountBalanceWallet
                                        },
                                        contentDescription = stringResource(R.string.nav_wallet)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_wallet)) },
                                modifier = Modifier.testTag("nav_tab_wallet")
                            )
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_INSIGHTS,
                                onClick = {
                                    navController.navigate(ROUTE_INSIGHTS) {
                                        popUpTo(ROUTE_WALLET)
                                        launchSingleTop = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_INSIGHTS) {
                                            Icons.Rounded.Insights
                                        } else {
                                            Icons.Outlined.Insights
                                        },
                                        contentDescription = stringResource(R.string.nav_insights)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_insights)) },
                                modifier = Modifier.testTag("nav_tab_insights")
                            )
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_SETTINGS,
                                onClick = {
                                    navController.navigate(ROUTE_SETTINGS) {
                                        popUpTo(ROUTE_WALLET)
                                        launchSingleTop = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_SETTINGS) {
                                            Icons.Rounded.Settings
                                        } else {
                                            Icons.Outlined.Settings
                                        },
                                        contentDescription = stringResource(R.string.nav_settings)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_settings)) },
                                modifier = Modifier.testTag("nav_tab_settings")
                            )
                        }
                    }
                },
                floatingActionButton = {
                    if (currentRoute == ROUTE_WALLET && !isWalletMultiSelectActive) {
                        ExtendedFloatingActionButton(
                            onClick = { showImportSheet = true },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.action_add_card)) },
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.testTag("fab_add_card")
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isTopLevelRoute) innerPadding else PaddingValues(0.dp))
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_WALLET
                    ) {
                        composable(ROUTE_WALLET) {
                            WalletScreen(
                                cardsState = cardsState,
                                filteredCards = filteredCards,
                                summary = summary,
                                searchQuery = searchQuery,
                                selectedBrandId = selectedBrandId,
                                statusFilter = statusFilter,
                                isProcessingImage = isProcessingImage,
                                imageProcessingLabel = imageProcessingLabel,
                                showImportSheet = showImportSheet,
                                onDismissImportSheet = { showImportSheet = false },
                                onOpenImportSheet = { showImportSheet = true },
                                onSearchQueryChanged = walletViewModel::onSearchQueryChanged,
                                onBrandSelected = walletViewModel::onBrandFilterSelected,
                                onStatusFilterSelected = walletViewModel::onStatusFilterSelected,
                                onCardClick = { card ->
                                    walletViewModel.selectCard(card.id)
                                    navController.navigate("detail/${card.id}")
                                },
                                onTogglePin = walletViewModel::togglePin,
                                onMultiSelectModeChanged = { isWalletMultiSelectActive = it },
                                onStartMultiCheckout = { queueIds ->
                                    isWalletMultiSelectActive = false
                                    if (queueIds.isEmpty()) {
                                        walletViewModel.postMessage("目前沒有可供連續刷卡的有效票券")
                                    } else {
                                        walletViewModel.setCheckoutQueueIds(queueIds)
                                        navController.navigate(ROUTE_CHECKOUT)
                                    }
                                },
                                isScreenScanRunning = isScreenScanRunning,
                                screenScanSessionCount = screenScanSessionCount,
                                onLaunchScreenScan = launchOrToggleScreenScan,
                                onLaunchCameraScan = {
                                    activeScanTarget = null
                                    navController.navigate(ROUTE_SCANNER)
                                },
                                onLaunchScreenshotImport = launchScreenshotPicker,
                                onLaunchSmsImport = {
                                    pendingSmsText = null
                                    navController.navigate(ROUTE_SMS_IMPORT)
                                },
                                onLaunchManualAdd = {
                                    walletViewModel.setPendingDraft(null)
                                    navController.navigate(ROUTE_ADD)
                                }
                            )
                        }

                        composable(ROUTE_INSIGHTS) {
                            InsightsScreen(
                                cardsState = cardsState,
                                onCardClick = { card ->
                                    walletViewModel.selectCard(card.id)
                                    navController.navigate("detail/${card.id}")
                                }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                cardsState = cardsState,
                                isSaving = isSaving,
                                isScreenScanRunning = isScreenScanRunning,
                                onLaunchScreenScan = launchOrToggleScreenScan,
                                onPinHomeWidget = pinHomeWidget,
                                onRequestExportBackup = { passphrase ->
                                    walletViewModel.generateBackupJson(passphrase) { json ->
                                        pendingExportJson = json
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
                                            .format(Date())
                                        val suffix = if (passphrase.isNullOrBlank()) "" else "_encrypted"
                                        createBackupLauncher.launch("shiquan_backup_${stamp}${suffix}.json")
                                    }
                                },
                                onRequestImportBackup = {
                                    openBackupLauncher.launch(
                                        arrayOf("application/json", "text/plain", "*/*")
                                    )
                                },
                                onClearAllLocalData = walletViewModel::clearAllLocalData
                            )
                        }

                        composable(
                            route = ROUTE_DETAIL,
                            arguments = listOf(navArgument("cardId") { type = NavType.StringType })
                        ) { entry ->
                            val cardId = entry.arguments?.getString("cardId").orEmpty()
                            LaunchedEffect(cardId) {
                                walletViewModel.selectCard(cardId)
                            }
                            val card = allCards.firstOrNull { it.id == cardId }
                            CardDetailScreen(
                                card = card,
                                transactionsState = transactionsState,
                                shareLogsState = shareLogsState,
                                isSaving = isSaving,
                                onBack = { navController.popBackStack() },
                                onEdit = { navController.navigate("edit/$cardId") },
                                onTogglePin = walletViewModel::togglePin,
                                onRecordTransaction = { targetCard, txType, amt, note ->
                                    walletViewModel.recordTransaction(targetCard, txType, amt, note)
                                },
                                onShareWithLog = walletViewModel::shareCardWithLog,
                                onUpdateStatus = walletViewModel::markStatus,
                                onDelete = { id ->
                                    walletViewModel.deleteCard(id) {
                                        navController.popBackStack()
                                    }
                                },
                                onStartMultiCheckout = { startCard ->
                                    val sameBrandOthers = allCards.filter {
                                        it.id != startCard.id &&
                                            it.cardStatus == CardStatus.ACTIVE &&
                                            it.brandId == startCard.brandId
                                    }
                                    val fallbackOthers = if (sameBrandOthers.isNotEmpty()) {
                                        sameBrandOthers
                                    } else {
                                        allCards.filter {
                                            it.id != startCard.id && it.cardStatus == CardStatus.ACTIVE
                                        }
                                    }
                                    val queue = listOf(startCard.id) + fallbackOthers.map { it.id }
                                    walletViewModel.setCheckoutQueueIds(queue)
                                    navController.navigate(ROUTE_CHECKOUT)
                                },
                                onCopyFeedback = walletViewModel::postMessage
                            )
                        }

                        composable(ROUTE_CHECKOUT) {
                            val cardsById = remember(allCards) { allCards.associateBy { it.id } }
                            val queuedCards = remember(checkoutQueueIds, cardsById) {
                                checkoutQueueIds.mapNotNull { cardsById[it] }
                            }
                            CheckoutCarouselScreen(
                                cards = queuedCards,
                                isSaving = isSaving,
                                onBack = { navController.popBackStack() },
                                onDeductCard = { targetCard, amount, note, onDone ->
                                    walletViewModel.recordTransaction(
                                        card = targetCard,
                                        type = TransactionType.SPEND,
                                        amount = amount,
                                        note = note,
                                        onSuccess = onDone
                                    )
                                },
                                onOpenCardDetail = { id ->
                                    walletViewModel.selectCard(id)
                                    navController.navigate("detail/$id")
                                }
                            )
                        }

                        composable(ROUTE_BATCH_IMPORT) {
                            BatchImportReviewScreen(
                                initialDrafts = batchDrafts,
                                isSaving = isSaving,
                                onBack = {
                                    walletViewModel.setBatchDrafts(emptyList())
                                    navController.popBackStack()
                                },
                                onSaveSelected = { selectedDrafts ->
                                    walletViewModel.saveBatchCards(selectedDrafts) {
                                        navController.popBackStack(ROUTE_WALLET, inclusive = false)
                                    }
                                }
                            )
                        }

                        composable(ROUTE_ADD) {
                            AddEditCardScreen(
                                existingCard = null,
                                draft = pendingDraft,
                                scannedFieldUpdate = pendingScannedField,
                                onScannedFieldConsumed = { pendingScannedField = null },
                                scannedScreenshotBarcodes = pendingFormScreenshotBarcodes,
                                onScannedScreenshotBarcodesConsumed = { pendingFormScreenshotBarcodes = null },
                                isProcessingScreenshot = isProcessingImage,
                                isSaving = isSaving,
                                onBack = {
                                    walletViewModel.setPendingDraft(null)
                                    pendingScannedField = null
                                    pendingFormScreenshotBarcodes = null
                                    navController.popBackStack()
                                },
                                onLaunchScannerForField = { target ->
                                    activeScanTarget = target
                                    navController.navigate(ROUTE_SCANNER)
                                },
                                onPickScreenshotForBarcodes = launchFormScreenshotPicker,
                                onSave = { brandId, brandName, title, cardNumber, pinCode, barcodeFormat, secondaryBarcode, secondaryBarcodeFormat, voucherType, unitLabel, initialBalance, remainingBalance, sourcePlatform, sourceUrl, expiresAtMillis, _, _, notes ->
                                    walletViewModel.saveNewCard(
                                        brandId = brandId,
                                        brandName = brandName,
                                        title = title,
                                        cardNumber = cardNumber,
                                        pinCode = pinCode,
                                        barcodeFormat = barcodeFormat,
                                        secondaryBarcode = secondaryBarcode,
                                        secondaryBarcodeFormat = secondaryBarcodeFormat,
                                        voucherType = voucherType,
                                        unitLabel = unitLabel,
                                        initialBalance = initialBalance,
                                        remainingBalance = remainingBalance,
                                        sourcePlatform = sourcePlatform,
                                        sourceUrl = sourceUrl,
                                        expiresAtMillis = expiresAtMillis,
                                        notes = notes
                                    ) {
                                        navController.popBackStack(ROUTE_WALLET, inclusive = false)
                                    }
                                }
                            )
                        }

                        composable(
                            route = ROUTE_EDIT,
                            arguments = listOf(navArgument("cardId") { type = NavType.StringType })
                        ) { entry ->
                            val cardId = entry.arguments?.getString("cardId").orEmpty()
                            val existing = allCards.firstOrNull { it.id == cardId }
                            AddEditCardScreen(
                                existingCard = existing,
                                draft = null,
                                scannedFieldUpdate = pendingScannedField,
                                onScannedFieldConsumed = { pendingScannedField = null },
                                scannedScreenshotBarcodes = pendingFormScreenshotBarcodes,
                                onScannedScreenshotBarcodesConsumed = { pendingFormScreenshotBarcodes = null },
                                isProcessingScreenshot = isProcessingImage,
                                isSaving = isSaving,
                                onBack = {
                                    pendingScannedField = null
                                    pendingFormScreenshotBarcodes = null
                                    navController.popBackStack()
                                },
                                onLaunchScannerForField = { target ->
                                    activeScanTarget = target
                                    navController.navigate(ROUTE_SCANNER)
                                },
                                onPickScreenshotForBarcodes = launchFormScreenshotPicker,
                                onSave = { brandId, brandName, title, cardNumber, pinCode, barcodeFormat, secondaryBarcode, secondaryBarcodeFormat, voucherType, unitLabel, initialBalance, remainingBalance, sourcePlatform, sourceUrl, expiresAtMillis, status, pinned, notes ->
                                    walletViewModel.updateExistingCard(
                                        cardId = cardId,
                                        brandId = brandId,
                                        brandName = brandName,
                                        title = title,
                                        cardNumber = cardNumber,
                                        pinCode = pinCode,
                                        barcodeFormat = barcodeFormat,
                                        secondaryBarcode = secondaryBarcode,
                                        secondaryBarcodeFormat = secondaryBarcodeFormat,
                                        voucherType = voucherType,
                                        unitLabel = unitLabel,
                                        initialBalance = initialBalance,
                                        remainingBalance = remainingBalance,
                                        sourcePlatform = sourcePlatform,
                                        sourceUrl = sourceUrl,
                                        expiresAtMillis = expiresAtMillis,
                                        status = status,
                                        pinned = pinned,
                                        notes = notes
                                    ) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(ROUTE_SMS_IMPORT) {
                            SmsImportScreen(
                                initialSharedText = pendingSmsText,
                                onBack = {
                                    pendingSmsText = null
                                    navController.popBackStack()
                                },
                                onContinueWithDraft = { draft ->
                                    pendingSmsText = null
                                    walletViewModel.setPendingDraft(draft)
                                    navController.navigate(ROUTE_ADD) {
                                        popUpTo(ROUTE_SMS_IMPORT) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(ROUTE_SCANNER) {
                            val fieldTarget = activeScanTarget
                            val fieldHint = when (fieldTarget) {
                                BarcodeFieldTarget.PRIMARY -> "請對準「第一段條碼」進行掃描"
                                BarcodeFieldTarget.SECONDARY -> "請對準「第二段條碼」進行掃描"
                                null -> null
                            }
                            CameraScannerScreen(
                                singleFieldLabel = fieldHint,
                                onBack = {
                                    activeScanTarget = null
                                    navController.popBackStack()
                                },
                                onBarcodesDetected = { scanned ->
                                    if (fieldTarget != null) {
                                        pendingScannedField = ScannedFieldUpdate(
                                            target = fieldTarget,
                                            rawValue = scanned.primaryValue,
                                            format = scanned.primaryFormat
                                        )
                                        activeScanTarget = null
                                        navController.popBackStack()
                                    } else {
                                        val parsed = VoucherTextParser.parseText(
                                            rawText = scanned.primaryValue,
                                            defaultPlatform = SourcePlatformOption.CAMERA_SCAN,
                                            detectedBarcode = scanned.primaryValue,
                                            detectedFormat = scanned.primaryFormat,
                                            detectedSecondaryBarcode = scanned.secondaryValue.takeIf { it.isNotBlank() },
                                            detectedSecondaryFormat = scanned.secondaryFormat
                                        )
                                        val draft = ParsedVoucherDraft(
                                            brandId = parsed.brandId,
                                            brandName = parsed.brandName,
                                            title = parsed.title,
                                            cardNumber = scanned.primaryValue,
                                            pinCode = parsed.pinCode,
                                            barcodeFormat = scanned.primaryFormat,
                                            secondaryBarcode = scanned.secondaryValue,
                                            secondaryBarcodeFormat = scanned.secondaryFormat,
                                            voucherType = parsed.voucherType,
                                            unitLabel = parsed.unitLabel,
                                            amount = parsed.amount,
                                            sourcePlatform = SourcePlatformOption.CAMERA_SCAN,
                                            sourceUrl = parsed.sourceUrl,
                                            expiresAtMillis = parsed.expiresAtMillis,
                                            notes = ""
                                        )
                                        walletViewModel.setPendingDraft(draft)
                                        navController.navigate(ROUTE_ADD) {
                                            popUpTo(ROUTE_SCANNER) { inclusive = true }
                                        }
                                    }
                                },
                                onPickScreenshotInstead = {
                                    activeScanTarget = null
                                    navController.popBackStack()
                                    launchScreenshotPicker()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val rawBackupToImport = pendingImportRawJson
    if (rawBackupToImport != null) {
        ImportBackupDialog(
            isEncrypted = pendingImportIsEncrypted,
            isSaving = isSaving,
            onDismiss = { pendingImportRawJson = null },
            onConfirmImport = { passphrase, replaceExisting ->
                walletViewModel.importBackupJson(
                    rawJson = rawBackupToImport,
                    passphrase = passphrase,
                    replaceExisting = replaceExisting
                ) {
                    pendingImportRawJson = null
                }
            }
        )
    }

    if (showOverlayPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showOverlayPermissionDialog = false },
            title = { Text("開啟「懸浮掃螢幕按鈕」？") },
            text = {
                Text(
                    text = "允許「顯示在其他應用程式上層」權限後，切到 LINE、momo、OPENPOINT 或網頁票券時，畫面上會出現一顆可拖曳的「掃螢幕」小按鈕，點一下就能直接掃進拾券，完全不用手動截圖。\n\n若不想開啟懸浮權限，也可以直接改用通知列上的「立即掃描螢幕」按鈕。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverlayPermissionDialog = false
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        overlaySettingsLauncher.launch(intent)
                    },
                    modifier = Modifier.testTag("grant_overlay_permission_button")
                ) {
                    Text("前往開啟懸浮權限")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showOverlayPermissionDialog = false
                        startScreenScanActivityNow()
                    },
                    modifier = Modifier.testTag("skip_overlay_use_notification_button")
                ) {
                    Text("略過，用通知列掃描")
                }
            }
        )
    }
}

@Composable
private fun ImportBackupDialog(
    isEncrypted: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmImport: (passphrase: String?, replaceExisting: Boolean) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var replaceExisting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (isEncrypted) "解密並匯入備份檔" else "匯入本機備份檔") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isEncrypted) {
                        "此備份檔已使用 AES-256 加密，請輸入匯出時設定的密碼以還原票券。"
                    } else {
                        "請選擇要將備份中的票券「合併」到現有票夾，或「覆蓋」目前本機資料。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isEncrypted) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = {
                            passphrase = it
                            if (errorText != null) errorText = null
                        },
                        label = { Text("備份解密密碼") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "隱藏密碼" else "顯示密碼"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_passphrase_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !replaceExisting,
                        onClick = { replaceExisting = false },
                        label = { Text("合併匯入（保留現有）") },
                        modifier = Modifier.testTag("import_mode_merge")
                    )
                    FilterChip(
                        selected = replaceExisting,
                        onClick = { replaceExisting = true },
                        label = { Text("覆蓋還原") },
                        modifier = Modifier.testTag("import_mode_replace")
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isEncrypted) {
                        val trimmed = passphrase.trim()
                        if (trimmed.length < VaultCrypto.MIN_PASSPHRASE_LENGTH) {
                            errorText = "請輸入至少 ${VaultCrypto.MIN_PASSPHRASE_LENGTH} 個字元的解密密碼"
                            return@Button
                        }
                        onConfirmImport(trimmed, replaceExisting)
                    } else {
                        onConfirmImport(null, replaceExisting)
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_import_backup_button")
            ) {
                Text(if (replaceExisting) "確認覆蓋還原" else "確認合併匯入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("取消")
            }
        }
    )
}
