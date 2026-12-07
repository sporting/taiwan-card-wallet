package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CardStatus
import com.example.data.model.GiftCard
import com.example.data.model.TaiwanBrandCatalog
import com.example.data.model.UiState
import com.example.ui.theme.HeroObsidianEnd
import com.example.ui.theme.HeroObsidianMid
import com.example.ui.theme.HeroObsidianStart
import com.example.ui.theme.MonoFontFamily
import com.example.util.VoucherTextParser
import com.example.viewmodel.WalletStatusFilter
import com.example.viewmodel.WalletSummary

private enum class WalletCardLayout(val label: String) {
    SHOWCASE("大卡檢視"),
    WALL("卡片牆")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    cardsState: UiState<List<GiftCard>>,
    filteredCards: List<GiftCard>,
    summary: WalletSummary,
    searchQuery: String,
    selectedBrandId: String?,
    statusFilter: WalletStatusFilter,
    isProcessingImage: Boolean,
    imageProcessingLabel: String?,
    showImportSheet: Boolean,
    onDismissImportSheet: () -> Unit,
    onOpenImportSheet: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onBrandSelected: (String?) -> Unit,
    onStatusFilterSelected: (WalletStatusFilter) -> Unit,
    onCardClick: (GiftCard) -> Unit,
    onTogglePin: (GiftCard) -> Unit,
    onMultiSelectModeChanged: (Boolean) -> Unit = {},
    onStartMultiCheckout: (List<String>) -> Unit,
    isScreenScanRunning: Boolean = false,
    screenScanSessionCount: Int = 0,
    onLaunchScreenScan: () -> Unit = {},
    onLaunchCameraScan: () -> Unit,
    onLaunchScreenshotImport: () -> Unit,
    onLaunchSmsImport: () -> Unit,
    onLaunchManualAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCards = (cardsState as? UiState.Success)?.data ?: emptyList()
    val ownedBrandIds = remember(allCards) { allCards.map { it.brandId }.distinct() }
    val activeFilteredIds = remember(filteredCards) {
        filteredCards
            .filter { it.cardStatus == CardStatus.ACTIVE && it.remainingBalance > 0L }
            .map { it.id }
    }

    var cardLayout by rememberSaveable { mutableStateOf(WalletCardLayout.SHOWCASE) }
    var multiSelectMode by rememberSaveable { mutableStateOf(false) }
    val selectedCheckoutIds = remember { mutableStateListOf<String>() }

    LaunchedEffect(multiSelectMode) {
        onMultiSelectModeChanged(multiSelectMode)
    }
    DisposableEffect(Unit) {
        onDispose { onMultiSelectModeChanged(false) }
    }

    fun toggleCardForCheckout(card: GiftCard) {
        if (selectedCheckoutIds.contains(card.id)) {
            selectedCheckoutIds.remove(card.id)
        } else {
            selectedCheckoutIds.add(card.id)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 640.dp
            val columnCount = when {
                isWide && cardLayout == WalletCardLayout.WALL -> 3
                isWide -> 2
                cardLayout == WalletCardLayout.WALL -> 2
                else -> 1
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = if (isWide) 20.dp else 16.dp,
                    end = if (isWide) 20.dp else 16.dp,
                    top = 8.dp,
                    bottom = if (multiSelectMode) 140.dp else 104.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = { GridItemSpan(columnCount) }) {
                    WalletHeaderSection(
                        summary = summary,
                        searchQuery = searchQuery,
                        selectedBrandId = selectedBrandId,
                        statusFilter = statusFilter,
                        ownedBrandIds = ownedBrandIds,
                        isProcessingImage = isProcessingImage,
                        imageProcessingLabel = imageProcessingLabel,
                        activeFilteredCount = activeFilteredIds.size,
                        cardLayout = cardLayout,
                        multiSelectMode = multiSelectMode,
                        selectedCheckoutCount = selectedCheckoutIds.size,
                        onToggleLayout = {
                            cardLayout = if (cardLayout == WalletCardLayout.SHOWCASE) {
                                WalletCardLayout.WALL
                            } else {
                                WalletCardLayout.SHOWCASE
                            }
                        },
                        onToggleMultiSelect = {
                            multiSelectMode = !multiSelectMode
                            if (!multiSelectMode) selectedCheckoutIds.clear()
                        },
                        onQuickLaunchAllCheckout = {
                            onStartMultiCheckout(activeFilteredIds)
                        },
                        onSearchQueryChanged = onSearchQueryChanged,
                        onBrandSelected = onBrandSelected,
                        onStatusFilterSelected = onStatusFilterSelected,
                        isScreenScanRunning = isScreenScanRunning,
                        screenScanSessionCount = screenScanSessionCount,
                        onLaunchScreenScan = onLaunchScreenScan,
                        onLaunchCameraScan = onLaunchCameraScan,
                        onLaunchScreenshotImport = onLaunchScreenshotImport,
                        onLaunchSmsImport = onLaunchSmsImport
                    )
                }

                when (cardsState) {
                    is UiState.Loading -> {
                        item(span = { GridItemSpan(columnCount) }) { LoadingWalletBlock() }
                    }
                    is UiState.Error -> {
                        item(span = { GridItemSpan(columnCount) }) { ErrorWalletBlock(cardsState.message) }
                    }
                    is UiState.Success -> {
                        if (filteredCards.isEmpty()) {
                            item(span = { GridItemSpan(columnCount) }) {
                                EmptyWalletBlock(
                                    hasAnyCards = allCards.isNotEmpty(),
                                    onClearFilters = {
                                        onSearchQueryChanged("")
                                        onBrandSelected(null)
                                        onStatusFilterSelected(WalletStatusFilter.ALL)
                                    },
                                    onOpenImportSheet = onOpenImportSheet,
                                    onLaunchSmsImport = onLaunchSmsImport
                                )
                            }
                        } else {
                            items(filteredCards, key = { it.id }) { card ->
                                val orderNumber = selectedCheckoutIds.indexOf(card.id)
                                    .takeIf { it >= 0 }
                                    ?.plus(1)
                                if (cardLayout == WalletCardLayout.WALL) {
                                    CompactPhysicalGiftCard(
                                        card = card,
                                        multiSelectMode = multiSelectMode,
                                        selectionOrder = orderNumber,
                                        onClick = {
                                            if (multiSelectMode) {
                                                toggleCardForCheckout(card)
                                            } else {
                                                onCardClick(card)
                                            }
                                        }
                                    )
                                } else {
                                    PhysicalGiftCardTile(
                                        card = card,
                                        multiSelectMode = multiSelectMode,
                                        selectionOrder = orderNumber,
                                        onClick = {
                                            if (multiSelectMode) {
                                                toggleCardForCheckout(card)
                                            } else {
                                                onCardClick(card)
                                            }
                                        },
                                        onTogglePin = { onTogglePin(card) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky multi-card checkout launch bar when selecting specific cards
        AnimatedVisibility(
            visible = multiSelectMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondary,
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            multiSelectMode = false
                            selectedCheckoutIds.clear()
                        },
                        modifier = Modifier.testTag("cancel_multi_select_bar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "取消挑卡連刷",
                            tint = MaterialTheme.colorScheme.onSecondary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedCheckoutIds.isEmpty()) {
                                "請點選要連刷的卡片"
                            } else {
                                "已選 ${selectedCheckoutIds.size} 張票券"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (selectedCheckoutIds.isEmpty()) {
                                "依點選順序排列條碼"
                            } else {
                                "點擊右側開始顯示條碼連刷"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.80f)
                        )
                    }
                    Button(
                        onClick = {
                            val queue = selectedCheckoutIds.toList()
                            multiSelectMode = false
                            selectedCheckoutIds.clear()
                            onStartMultiCheckout(queue)
                        },
                        enabled = selectedCheckoutIds.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("launch_selected_checkout_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedCheckoutIds.isEmpty()) {
                                "前往刷條碼"
                            } else {
                                "刷條碼 (${selectedCheckoutIds.size})"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissImportSheet,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ImportHubSheetContent(
                isScreenScanRunning = isScreenScanRunning,
                onScreenScan = {
                    onDismissImportSheet()
                    onLaunchScreenScan()
                },
                onCameraScan = {
                    onDismissImportSheet()
                    onLaunchCameraScan()
                },
                onScreenshotImport = {
                    onDismissImportSheet()
                    onLaunchScreenshotImport()
                },
                onSmsImport = {
                    onDismissImportSheet()
                    onLaunchSmsImport()
                },
                onManualAdd = {
                    onDismissImportSheet()
                    onLaunchManualAdd()
                }
            )
        }
    }
}

@Composable
private fun WalletHeaderSection(
    summary: WalletSummary,
    searchQuery: String,
    selectedBrandId: String?,
    statusFilter: WalletStatusFilter,
    ownedBrandIds: List<String>,
    isProcessingImage: Boolean,
    imageProcessingLabel: String?,
    activeFilteredCount: Int,
    cardLayout: WalletCardLayout,
    multiSelectMode: Boolean,
    selectedCheckoutCount: Int,
    onToggleLayout: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onQuickLaunchAllCheckout: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onBrandSelected: (String?) -> Unit,
    onStatusFilterSelected: (WalletStatusFilter) -> Unit,
    isScreenScanRunning: Boolean,
    screenScanSessionCount: Int,
    onLaunchScreenScan: () -> Unit,
    onLaunchCameraScan: () -> Unit,
    onLaunchScreenshotImport: () -> Unit,
    onLaunchSmsImport: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // Matte Obsidian Hero Wallet Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(HeroObsidianStart, HeroObsidianMid, HeroObsidianEnd)
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "可用儲值卡總餘額",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF94A3B8)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = VoucherTextParser.formatCurrency(summary.totalActiveBalance),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 31.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                modifier = Modifier.testTag("total_balance_text")
                            )
                            if (summary.activeItemVoucherCardCount > 0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = "另有物品兌換券 ${summary.activeItemVoucherCardCount} 張（剩餘 ${summary.activeItemVoucherUnits} 份）",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFBAE6FD),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "${summary.activeCardCount} 張可用",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "共 ${summary.totalCardCount} 張",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroQuickActionChip(
                            icon = Icons.Rounded.QrCodeScanner,
                            label = "掃描條碼",
                            onClick = onLaunchCameraScan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_scan_button")
                        )
                        HeroQuickActionChip(
                            icon = Icons.Rounded.PhotoLibrary,
                            label = "多選截圖",
                            onClick = onLaunchScreenshotImport,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_screenshot_button")
                        )
                        HeroQuickActionChip(
                            icon = Icons.Rounded.Sms,
                            label = "簡訊匯入",
                            onClick = onLaunchSmsImport,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_sms_button")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onLaunchScreenScan)
                            .testTag("hero_screen_scan_button"),
                        color = if (isScreenScanRunning) {
                            Color(0xFF059669).copy(alpha = 0.90f)
                        } else {
                            Color.White.copy(alpha = 0.13f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isScreenScanRunning) Color(0xFF6EE7B7) else Color(0xFF60A5FA).copy(alpha = 0.45f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Screenshot,
                                contentDescription = null,
                                tint = if (isScreenScanRunning) Color.White else Color(0xFF93C5FD),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isScreenScanRunning) {
                                    val countSuffix = if (screenScanSessionCount > 0) "（已收 $screenScanSessionCount 張）" else ""
                                    "螢幕即掃運作中$countSuffix · 點擊關閉"
                                } else {
                                    "開啟螢幕即掃懸浮按鈕（切 App 免截圖直接掃）"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (activeFilteredCount > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onQuickLaunchAllCheckout)
                                .testTag("hero_multi_checkout_button"),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Style,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "連續刷多張模式（目前篩選 $activeFilteredCount 張快切）",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = isProcessingImage) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = imageProcessingLabel ?: "正在辨識截圖中的條碼與票券資訊...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Expiring Alert Banner
        AnimatedVisibility(visible = summary.expiringSoonCount > 0 || summary.expiredCount > 0) {
            val alertText = buildString {
                if (summary.expiredCount > 0) {
                    append("${summary.expiredCount} 張票券已過期")
                }
                if (summary.expiringSoonCount > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("${summary.expiringSoonCount} 張 30 天內到期")
                }
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onStatusFilterSelected(WalletStatusFilter.EXPIRING) }
                    .testTag("expiring_alert_banner"),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.22f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "到期提醒",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = alertText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "查看",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Clean Search Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChanged,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wallet_search_input"),
            placeholder = { Text("搜尋品牌、品項名稱（如茶葉蛋）或序號") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜尋",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChanged("") }) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "清除搜尋")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedBorderColor = MaterialTheme.colorScheme.primary
            )
        )

        // Status filter pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(WalletStatusFilter.entries) { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { onStatusFilterSelected(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("status_filter_${filter.name.lowercase()}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = statusFilter == filter,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                )
            }
        }

        // Brand filter chips
        val displayBrands = remember(ownedBrandIds) {
            val prioritized = ownedBrandIds.map { TaiwanBrandCatalog.byId(it) }
            val popular = listOf("seven_eleven", "family_mart", "px_mart", "carrefour", "starbucks", "mos_burger")
                .map { TaiwanBrandCatalog.byId(it) }
            (prioritized + popular).distinctBy { it.id }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedBrandId == null,
                    onClick = { onBrandSelected(null) },
                    label = { Text("全部品牌") },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedBrandId == null,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                )
            }
            items(displayBrands, key = { it.id }) { brand ->
                val isSelected = selectedBrandId == brand.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onBrandSelected(brand.id) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(brand.primaryColor)
                        )
                    },
                    label = { Text(brand.shortBadge) },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outline
                    )
                )
            }
        }

        // Card Wall / Showcase Layout Toggle + Multi-Select Checkout Picker Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (multiSelectMode) {
                    "已勾選 $selectedCheckoutCount 張（點卡片排序）"
                } else {
                    "我的卡片夾"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = multiSelectMode,
                    onClick = onToggleMultiSelect,
                    leadingIcon = {
                        Icon(
                            imageVector = if (multiSelectMode) Icons.Rounded.Close else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (multiSelectMode) "取消選刷" else "挑卡連刷") },
                    modifier = Modifier.testTag("toggle_multi_select_checkout_chip"),
                    shape = RoundedCornerShape(10.dp)
                )
                FilterChip(
                    selected = cardLayout == WalletCardLayout.WALL,
                    onClick = onToggleLayout,
                    leadingIcon = {
                        Icon(
                            imageVector = if (cardLayout == WalletCardLayout.WALL) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(if (cardLayout == WalletCardLayout.WALL) "大卡" else "卡片牆")
                    },
                    modifier = Modifier.testTag("toggle_card_layout_chip"),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }
    }
}

@Composable
private fun HeroQuickActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = Color.White.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color(0xFF93C5FD),
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Tactile 1-column physical-card wallet tile with merchant-branded gradient face.
 */
@Composable
private fun PhysicalGiftCardTile(
    card: GiftCard,
    multiSelectMode: Boolean,
    selectionOrder: Int?,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val brand = card.brand
    val daysLeft = card.daysUntilExpiry()
    val isDepleted = card.cardStatus != CardStatus.ACTIVE || card.remainingBalance <= 0L
    val progress = if (card.initialBalance > 0L) {
        (card.remainingBalance.toFloat() / card.initialBalance.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    val startColor = if (isDepleted) {
        Color(0xFF475569)
    } else {
        lerp(brand.primaryColor, Color(0xFF0F172A), 0.18f)
    }
    val endColor = if (isDepleted) {
        Color(0xFF334155)
    } else {
        lerp(brand.secondaryColor, Color(0xFF0F172A), 0.32f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("gift_card_item_${card.id}"),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDepleted) 1.dp else 5.dp),
        border = when {
            selectionOrder != null -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
            card.pinned -> BorderStroke(1.5.dp, Color.White.copy(alpha = 0.55f))
            else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(startColor, endColor)))
        ) {
            // Subtle decorative card watermark circle
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
            )

            Column(modifier = Modifier.padding(18.dp)) {
                // Top row: Brand pill + tags + pin / selection badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = brand.shortBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    if (card.isItemVoucher) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF08A).copy(alpha = 0.92f)
                        ) {
                            Text(
                                text = "兌換券",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF713F12),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    if (card.hasSecondaryBarcode) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "雙條碼",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (multiSelectMode) {
                        Surface(
                            shape = CircleShape,
                            color = if (selectionOrder != null) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (selectionOrder != null) {
                                    Text(
                                        text = "$selectionOrder",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "選取卡片",
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pin_card_${card.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (card.pinned) "取消釘選" else "釘選票券",
                                tint = if (card.pinned) Color(0xFFFDE047) else Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Middle row: Title & Card Number on left, Big Balance / Item Count on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.maskedCardNumber(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = MonoFontFamily,
                                letterSpacing = 1.sp
                            ),
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = when {
                                isDepleted -> card.cardStatus.label
                                card.isItemVoucher -> "剩餘數量"
                                else -> "可用餘額"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = card.formattedRemaining(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = Color.White
                        )
                    }
                }

                if (card.initialBalance > 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.24f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom row: Expiry & Quick barcode affordance
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isUrgent = daysLeft != null && daysLeft <= 30L
                    val expiryText = when {
                        daysLeft == null -> "無使用期限"
                        daysLeft < 0L -> "已過期 ${-daysLeft} 天"
                        daysLeft == 0L -> "今天到期"
                        daysLeft <= 30L -> "剩 $daysLeft 天到期"
                        else -> "效期 ${VoucherTextParser.formatDate(card.expiresAtMillis)}"
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isUrgent) Color(0xFFFEE2E2) else Color.Black.copy(alpha = 0.20f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (isUrgent) Color(0xFFB91C1C) else Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = expiryText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUrgent) Color(0xFFB91C1C) else Color.White.copy(alpha = 0.92f),
                                fontWeight = if (isUrgent) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = "出示結帳條碼",
                                tint = startColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (multiSelectMode) {
                                    if (selectionOrder != null) "第 $selectionOrder 張" else "點選加入"
                                } else {
                                    "出示條碼"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = startColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact 2-column Card Wall tile so users with 10+ cards can visually scan balances & items at a glance.
 */
@Composable
private fun CompactPhysicalGiftCard(
    card: GiftCard,
    multiSelectMode: Boolean,
    selectionOrder: Int?,
    onClick: () -> Unit
) {
    val brand = card.brand
    val isDepleted = card.cardStatus != CardStatus.ACTIVE || card.remainingBalance <= 0L
    val startColor = if (isDepleted) Color(0xFF475569) else lerp(brand.primaryColor, Color(0xFF0F172A), 0.16f)
    val endColor = if (isDepleted) Color(0xFF334155) else lerp(brand.secondaryColor, Color(0xFF0F172A), 0.34f)
    val daysLeft = card.daysUntilExpiry()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("gift_card_item_${card.id}"),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDepleted) 1.dp else 4.dp),
        border = if (selectionOrder != null) {
            BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(startColor, endColor)))
                .padding(13.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = brand.shortBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    if (multiSelectMode) {
                        Surface(
                            shape = CircleShape,
                            color = if (selectionOrder != null) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = selectionOrder?.toString() ?: "+",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else if (card.isItemVoucher) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEF08A)
                        ) {
                            Text(
                                text = "兌換券",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF713F12),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Column {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.92f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = card.formattedRemaining(),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isDepleted -> card.cardStatus.label
                            daysLeft == null -> "無期限"
                            daysLeft < 0L -> "已過期"
                            daysLeft <= 30L -> "剩 $daysLeft 天"
                            else -> VoucherTextParser.formatDate(card.expiresAtMillis)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (daysLeft != null && daysLeft <= 30L && !isDepleted) {
                            Color(0xFFFECACA)
                        } else {
                            Color.White.copy(alpha = 0.78f)
                        },
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportHubSheetContent(
    isScreenScanRunning: Boolean,
    onScreenScan: () -> Unit,
    onCameraScan: () -> Unit,
    onScreenshotImport: () -> Unit,
    onSmsImport: () -> Unit,
    onManualAdd: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "匯入或新增票券",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "支援超商商品卡、茶葉蛋/咖啡物品兌換券、即享券與多張截圖一次批量匯入。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(6.dp))

        ImportMethodRow(
            icon = Icons.Rounded.Screenshot,
            title = if (isScreenScanRunning) "關閉螢幕即掃懸浮按鈕" else "螢幕即掃懸浮按鈕（免截圖直接掃）",
            subtitle = "開著 LINE / momo / 網頁票券，點一下懸浮球立即辨識收入票夾",
            testTag = "sheet_screen_scan",
            onClick = onScreenScan
        )
        ImportMethodRow(
            icon = Icons.Rounded.PhotoLibrary,
            title = "從相簿多選截圖批量匯入（最多 20 張）",
            subtitle = "免相簿權限，自動讀取單/雙條碼、金額與物品兌換數量",
            testTag = "sheet_screenshot_import",
            onClick = onScreenshotImport
        )
        ImportMethodRow(
            icon = Icons.Rounded.QrCodeScanner,
            title = "相機掃描條碼 / QR Code",
            subtitle = "對準實體商品卡、超商小白單或螢幕條碼即時辨識",
            testTag = "sheet_camera_scan",
            onClick = onCameraScan
        )
        ImportMethodRow(
            icon = Icons.Rounded.Sms,
            title = "貼上簡訊 / momo / 蝦皮文字",
            subtitle = "自動擷取序號、驗證碼、面額、物品數量、效期與網址",
            testTag = "sheet_sms_import",
            onClick = onSmsImport
        )
        ImportMethodRow(
            icon = Icons.Rounded.Edit,
            title = "手動建立商品卡或兌換券",
            subtitle = "自訂台灣商家品牌、儲值面額或物品兌換數量（顆/杯/份）",
            testTag = "sheet_manual_add",
            onClick = onManualAdd
        )
    }
}

@Composable
private fun ImportMethodRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LoadingWalletBlock() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "正在載入本機票券...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorWalletBlock(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "載入本機資料發生問題",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EmptyWalletBlock(
    hasAnyCards: Boolean,
    onClearFilters: () -> Unit,
    onOpenImportSheet: () -> Unit,
    onLaunchSmsImport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(64.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (hasAnyCards) "找不到符合條件的票券" else "尚未收納任何票券",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAnyCards) {
                    "試著調整品牌或狀態篩選，查看其他卡片。"
                } else {
                    "一次多選多張截圖，或掃描 7-ELEVEN、全家商品卡與茶葉蛋兌換券。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))

            if (hasAnyCards) {
                OutlinedButton(
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("clear_filters_button")
                ) {
                    Text("顯示全部票券")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenImportSheet,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_add_card_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("匯入票券")
                    }
                    FilledTonalButton(
                        onClick = onLaunchSmsImport,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_sms_import_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("簡訊匯入")
                    }
                }
            }
        }
    }
}
