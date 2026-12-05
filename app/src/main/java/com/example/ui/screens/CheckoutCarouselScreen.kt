package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.GiftCard
import com.example.ui.theme.MonoFontFamily
import com.example.util.BarcodeHelper
import com.example.util.VoucherTextParser

/**
 * 結帳輪播：依序出示排入結帳佇列的票券條碼，店員掃碼後直接在同一頁記錄扣抵。
 * 由 MainActivity 的 ROUTE_CHECKOUT 呼叫，卡片來源為 walletViewModel 的 checkoutQueueIds。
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
    var currentIndex by remember { mutableIntStateOf(0) }
    val safeIndex = if (cards.isEmpty()) 0 else currentIndex.coerceIn(0, cards.lastIndex)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("結帳輪播") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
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
                    Button(onClick = onBack) { Text("回錢包挑選") }
                }
            }
            return@Scaffold
        }

        val card = cards[safeIndex]
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 上一張 / 頁數 / 下一張
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { currentIndex = (safeIndex - 1).coerceAtLeast(0) },
                    enabled = safeIndex > 0
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一張")
                }
                Text(
                    text = "第 ${safeIndex + 1} / ${cards.size} 張",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { currentIndex = (safeIndex + 1).coerceAtMost(cards.lastIndex) },
                    enabled = safeIndex < cards.lastIndex
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下一張")
                }
            }

            // 換卡時重置該頁的扣抵輸入
            key(card.id) {
                CheckoutCardPage(
                    card = card,
                    isSaving = isSaving,
                    onDeductCard = onDeductCard,
                    onOpenCardDetail = onOpenCardDetail
                )
            }
        }
    }
}

@Composable
private fun CheckoutCardPage(
    card: GiftCard,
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

    // 卡片資訊
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = brand.primaryColor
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
                    text = brand.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = card.typeOption.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = card.title.ifBlank { "未命名票券" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "剩餘 ${card.formattedRemaining()}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "使用期限：${expiryText(card)}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (expired) {
                Text(
                    text = "這張票券已過期，無法再扣抵。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (depleted) {
                Text(
                    text = "這張票券已經用完了。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    // 條碼區（白底，方便店員掃描；雙條碼時依序顯示）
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
                Spacer(modifier = Modifier.height(12.dp))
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
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Spacer(modifier = Modifier.height(16.dp))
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
        }
    }

    // 扣抵區
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isItem) "記錄兌換" else "記錄消費",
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
                        enabled = canDeduct && !isSaving && safeCount > 1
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
                        enabled = canDeduct && !isSaving && safeCount < maxCount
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
                    label = { Text("消費金額 (NT$)") },
                    placeholder = { Text("例如：65") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = canDeduct && !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "剩餘 ${card.formattedRemaining()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it.take(100) },
                label = { Text(if (isItem) "兌換門市或備註（選填）" else "消費項目或備註（選填）") },
                placeholder = { Text(if (isItem) "例如：信義門市兌換" else "例如：大杯美式、門市早餐") },
                singleLine = true,
                enabled = canDeduct && !isSaving,
                modifier = Modifier.fillMaxWidth()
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
                modifier = Modifier.fillMaxWidth()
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("查看票券明細")
            }
        }
    }
}

private fun expiryText(card: GiftCard): String {
    if (card.expiresAtMillis <= 0L) return "無使用期限"
    val date = VoucherTextParser.formatDate(card.expiresAtMillis)
    if (card.isExpired()) return "已過期（$date）"
    val daysLeft = card.daysUntilExpiry()
    return if (daysLeft != null) "剩 $daysLeft 天到期（$date）" else date
}
