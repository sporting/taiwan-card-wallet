package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.GiftCard
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.MonoFontFamily
import com.example.util.BarcodeHelper
import com.example.util.VoucherTextParser
import kotlinx.coroutines.launch

/**
 * 結帳輪播：支援左右滑動切換排入結帳佇列的票券條碼，
 * 顯示目前進度與「✓ 已刷過」狀態，並在同一頁即時記錄扣抵與自動跳下一張。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutCarouselScreen(
    cards: List<GiftCard>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onDeductCard: (GiftCard, Long, String, () -> Unit) -> Unit,
    onOpenCardDetail: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var boostBrightness by remember { mutableStateOf(true) }
    val scannedIds = remember { mutableStateListOf<String>() }

    DisposableEffect(boostBrightness) {
        val window = (context as? Activity)?.window
        val originalBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            val params = window.attributes
            params.screenBrightness = if (boostBrightness) 1.0f else originalBrightness
            window.attributes = params
        }
        onDispose {
            if (window != null) {
                val params = window.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = params
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("連續刷卡結帳")
                        if (cards.isNotEmpty()) {
                            Text(
                                text = "已刷 ${scannedIds.size} / ${cards.size} 張",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("checkout_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { boostBrightness = !boostBrightness },
                        modifier = Modifier.testTag("checkout_brightness_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BrightnessHigh,
                            contentDescription = if (boostBrightness) "關閉螢幕增亮" else "開啟螢幕增亮",
                            tint = if (boostBrightness) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (cards.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "結帳佇列是空的",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "請先從錢包挑選要結帳的票券，再回來依序出示條碼。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onBack,
                        modifier = Modifier.testTag("checkout_empty_back_button")
                    ) {
                        Text("回錢包挑選")
                    }
                }
            }
            return@Scaffold
        }

        val pagerState = rememberPagerState(pageCount = { cards.size })

        fun advanceToNextAvailable(fromIndex: Int) {
            val nextIdx = ((fromIndex + 1) until cards.size).firstOrNull { idx ->
                val c = cards[idx]
                c.remainingBalance > 0L && !c.isExpired() && !scannedIds.contains(c.id)
            } ?: (fromIndex + 1).takeIf { it < cards.size }
            if (nextIdx != null) {
                scope.launch { pagerState.animateScrollToPage(nextIdx) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 頂部互動佇列標籤列：一眼辨識正在刷哪一張、哪些已刷過、各剩多少
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(cards, key = { _, card -> card.id }) { index, item ->
                    val isCurrent = pagerState.currentPage == index
                    val isScanned = scannedIds.contains(item.id) || item.remainingBalance <= 0L
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                            .testTag("checkout_queue_pill_$index"),
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isCurrent -> MaterialTheme.colorScheme.primary
                            isScanned -> EmeraldVerified.copy(alpha = 0.14f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isCurrent) 0.dp else 1.dp,
                            color = when {
                                isCurrent -> Color.Transparent
                                isScanned -> EmeraldVerified.copy(alpha = 0.4f)
                                else -> MaterialTheme.colorScheme.outline
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isScanned) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "已刷過",
                                    tint = if (isCurrent) Color.White else EmeraldVerified,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Text(
                                    text = "${index + 1}.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = item.brand.shortBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.formattedRemaining(),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isCurrent -> Color.White.copy(alpha = 0.9f)
                                    isScanned -> EmeraldVerified
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }

            // 上一張 / 頁碼 / 下一張導覽列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (pagerState.currentPage > 0) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                    },
                    enabled = pagerState.currentPage > 0,
                    modifier = Modifier.testTag("checkout_prev_button")
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一張")
                }
                Text(
                    text = "第 ${pagerState.currentPage + 1} / ${cards.size} 張（左右滑動切換）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = {
                        if (pagerState.currentPage < cards.lastIndex) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    enabled = pagerState.currentPage < cards.lastIndex,
                    modifier = Modifier.testTag("checkout_next_button")
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下一張")
                }
            }

            // 可左右滑動的結帳輪播
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { idx -> cards[idx].id }
            ) { pageIndex ->
                val card = cards[pageIndex]
                val isScannedInSession = scannedIds.contains(card.id)
                key(card.id) {
                    CheckoutCardPage(
                        card = card,
                        isScannedInSession = isScannedInSession,
                        isLastCard = pageIndex == cards.lastIndex,
                        isSaving = isSaving,
                        onDeductCard = { target, amount, note, onResetInputs ->
                            onDeductCard(target, amount, note) {
                                if (!scannedIds.contains(target.id)) {
                                    scannedIds.add(target.id)
                                }
                                onResetInputs()
                                advanceToNextAvailable(pageIndex)
                            }
                        },
                        onOpenCardDetail = onOpenCardDetail
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckoutCardPage(
    card: GiftCard,
    isScannedInSession: Boolean,
    isLastCard: Boolean,
    isSaving: Boolean,
    onDeductCard: (GiftCard, Long, String, () -> Unit) -> Unit,
    onOpenCardDetail: (String) -> Unit
) {
    var count by remember { mutableIntStateOf(1) }
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    val brand = card.brand
    val isItem = card.isItemVoucher
    val remaining = card.remainingBalance
    val expired = card.isExpired()
    val depleted = remaining <= 0L
    val canDeduct = !expired && !depleted

    val maxCount = remaining.coerceAtMost(9999L).toInt().coerceAtLeast(1)
    val safeCount = count.coerceIn(1, maxCount)
    val amount: Long? = if (isItem) safeCount.toLong() else amountInput.toLongOrNull()
    val amountValid = amount != null && amount > 0L && amount <= remaining

    val startColor = if (depleted || expired) Color(0xFF475569) else lerp(brand.primaryColor, Color(0xFF0F172A), 0.16f)
    val endColor = if (depleted || expired) Color(0xFF334155) else lerp(brand.secondaryColor, Color(0xFF0F172A), 0.34f)

    val barcodeBitmap = remember(card.cardNumber, card.barcodeFormat) {
        val isQr = card.formatOption == BarcodeFormatOption.QR_CODE
        BarcodeHelper.generateBarcodeBitmap(
            content = card.cardNumber,
            formatOption = card.formatOption,
            widthPx = if (isQr) 540 else 960,
            heightPx = if (isQr) 540 else 280
        )
    }
    val secondaryBarcodeBitmap = remember(card.secondaryBarcode, card.secondaryBarcodeFormat) {
        if (!card.hasSecondaryBarcode) null
        else {
            val isQr = card.secondaryFormatOption == BarcodeFormatOption.QR_CODE
            BarcodeHelper.generateBarcodeBitmap(
                content = card.secondaryBarcode,
                formatOption = card.secondaryFormatOption,
                widthPx = if (isQr) 540 else 960,
                heightPx = if (isQr) 540 else 280
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 品牌漸層卡片摘要
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(startColor, endColor)))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = brand.shortBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = card.typeOption.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (isScannedInSession || depleted) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EmeraldVerified
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (depleted) "已歸零" else "本次已刷",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = card.title.ifBlank { "未命名票券" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "使用期限：${expiryText(card)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (expired) Color(0xFFFECACA) else Color.White.copy(alpha = 0.82f)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (isItem) "剩餘數量" else "目前餘額",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Text(
                                text = card.formattedRemaining(),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }

                    if (expired) {
                        Text(
                            text = "這張票券已過期，無法再扣抵。",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFECACA),
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (depleted) {
                        Text(
                            text = "這張票券已經用完了。",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFBBF7D0),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 純白高對比條碼區（支援單條碼與 7-ELEVEN 雙條碼）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (card.hasSecondaryBarcode) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFEFF6FF)
                    ) {
                        Text(
                            text = "雙條碼結帳 · 請讓店員依序刷 1 與 2",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1D4ED8),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "條碼 1",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (barcodeBitmap != null) {
                    val isQr = card.formatOption == BarcodeFormatOption.QR_CODE
                    Image(
                        bitmap = barcodeBitmap.asImageBitmap(),
                        contentDescription = "結帳掃描條碼 1",
                        modifier = if (isQr) Modifier.size(196.dp) else Modifier.fillMaxWidth().height(104.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = card.cardNumber,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        letterSpacing = 1.1.sp
                    ),
                    color = Color(0xFF0F172A)
                )
                if (card.hasSecondaryBarcode) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "條碼 2",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF334155),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (secondaryBarcodeBitmap != null) {
                        val isQr2 = card.secondaryFormatOption == BarcodeFormatOption.QR_CODE
                        Image(
                            bitmap = secondaryBarcodeBitmap.asImageBitmap(),
                            contentDescription = "結帳掃描條碼 2",
                            modifier = if (isQr2) Modifier.size(196.dp) else Modifier.fillMaxWidth().height(104.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = card.secondaryBarcode,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = MonoFontFamily,
                            letterSpacing = 1.1.sp
                        ),
                        color = Color(0xFF0F172A)
                    )
                }
                if (card.pinCode.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF1F5F9)
                    ) {
                        Text(
                            text = "密碼 / PIN：${card.pinCode}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                            color = Color(0xFF1E293B),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // 一鍵刷完這張（快速歸零 / 兌換 1 份並自動跳下一張）
        if (canDeduct) {
            val quickAmount = if (isItem) 1L else remaining
            val quickNote = if (isItem) "連續結帳快速兌換" else "連續結帳全額用畢"
            val quickLabel = if (isItem) {
                if (isLastCard) "已兌換 1 ${card.displayUnit}" else "已兌換 1 ${card.displayUnit} → 下一張"
            } else {
                if (isLastCard) "刷完這張（扣除 ${card.formattedRemaining()} 歸零）"
                else "刷完這張（歸零）→ 下一張"
            }
            Button(
                onClick = {
                    onDeductCard(card, quickAmount, quickNote) {
                        count = 1
                        amountInput = ""
                        noteInput = ""
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldVerified,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("checkout_quick_finish_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(quickLabel, fontWeight = FontWeight.Bold)
            }
        }

        // 自訂部分扣抵 / 兌換數量與備註區
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isItem) "自訂兌換數量與備註" else "部分扣抵金額與備註",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (isItem) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = { count = (safeCount - 1).coerceAtLeast(1) },
                            enabled = canDeduct && !isSaving && safeCount > 1,
                            modifier = Modifier.testTag("checkout_count_minus_button")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "減少數量")
                        }
                        Text(
                            text = "$safeCount ${card.displayUnit}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { count = (safeCount + 1).coerceAtMost(maxCount) },
                            enabled = canDeduct && !isSaving && safeCount < maxCount,
                            modifier = Modifier.testTag("checkout_count_plus_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "增加數量")
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "剩餘 ${card.formattedRemaining()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it.filter(Char::isDigit).take(7) },
                        label = { Text("部分扣抵金額 (NT$)") },
                        placeholder = { Text("例如：65") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        enabled = canDeduct && !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_amount_input")
                    )
                }
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(100) },
                    label = { Text(if (isItem) "兌換門市或備註（選填）" else "消費項目或備註（選填）") },
                    placeholder = { Text(if (isItem) "例如：信義門市兌換" else "例如：大杯美式、門市早餐") },
                    singleLine = true,
                    enabled = canDeduct && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_note_input")
                )
                Button(
                    onClick = {
                        val deductAmount = amount ?: return@Button
                        onDeductCard(card, deductAmount, noteInput.trim()) {
                            count = 1
                            amountInput = ""
                            noteInput = ""
                        }
                    },
                    enabled = canDeduct && amountValid && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("checkout_deduct_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        if (isItem) "確認兌換 $safeCount ${card.displayUnit}"
                        else "確認扣抵 ${amount?.let { card.formattedAmount(it) } ?: ""}"
                    )
                }
                FilledTonalButton(
                    onClick = { onOpenCardDetail(card.id) },
                    enabled = !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("checkout_open_detail_button")
                ) {
                    Text("查看票券明細")
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun expiryText(card: GiftCard): String {
    if (card.expiresAtMillis <= 0L) return "無使用期限"
    val date = VoucherTextParser.formatDate(card.expiresAtMillis)
    if (card.isExpired()) return "已過期（$date）"
    val daysLeft = card.daysUntilExpiry()
    return if (daysLeft != null) "剩 $daysLeft 天到期（$date）" else date
}
