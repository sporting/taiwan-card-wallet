package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.CardStatus
import com.example.data.model.CardTransaction
import com.example.data.model.GiftCard
import com.example.data.model.ShareChannel
import com.example.data.model.ShareLog
import com.example.data.model.ShareScope
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.MonoFontFamily
import com.example.util.BarcodeHelper
import com.example.util.VoucherTextParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailScreen(
    card: GiftCard?,
    transactionsState: UiState<List<CardTransaction>>,
    shareLogsState: UiState<List<ShareLog>>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: (GiftCard) -> Unit,
    onRecordTransaction: (GiftCard, TransactionType, Long, String) -> Unit,
    onShareWithLog: (
        card: GiftCard,
        recipientName: String,
        recipientContact: String,
        channel: ShareChannel,
        scope: ShareScope,
        includePin: Boolean,
        archiveAfterShare: Boolean,
        note: String,
        onLogged: (ShareLog) -> Unit
    ) -> Unit,
    onUpdateStatus: (GiftCard, CardStatus) -> Unit,
    onDelete: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onStartMultiCheckout: (GiftCard) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var boostBrightness by remember { mutableStateOf(true) }
    var showSpendDialog by remember { mutableStateOf(false) }
    var activeTxType by remember { mutableStateOf(TransactionType.SPEND) }
    var txAmountInput by remember { mutableStateOf("") }
    var txNoteInput by remember { mutableStateOf("") }
    var showShareSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
                title = { Text(card?.brandName ?: "票券詳情") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                actions = {
                    if (card != null) {
                        IconButton(
                            onClick = { showShareSheet = true },
                            modifier = Modifier.testTag("detail_top_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "分享給親友",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onTogglePin(card) },
                            modifier = Modifier.testTag("detail_pin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (card.pinned) "取消釘選" else "釘選票券",
                                tint = if (card.pinned) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "編輯商品卡"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (card == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "找不到此票券或已被刪除",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        val brand = card.brand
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

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Checkout Barcode & Balance Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        ) {
                            Box(Modifier.weight(0.65f).fillMaxHeight().background(brand.primaryColor))
                            Box(Modifier.weight(0.35f).fillMaxHeight().background(brand.secondaryColor))
                        }

                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = card.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${card.platformOption.label} · ${card.cardStatus.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (card.isItemVoucher) "剩餘數量" else "目前餘額",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = card.formattedRemaining(),
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("detail_remaining_balance")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Pure White Scannable Barcode Area (Single or Stacked Dual-Barcode for 7-ELEVEN)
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
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "條碼 1",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF334155)
                                            )
                                            Text(
                                                text = card.formatOption.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }

                                    if (barcodeBitmap != null) {
                                        val isQr = card.formatOption == BarcodeFormatOption.QR_CODE
                                        Image(
                                            bitmap = barcodeBitmap.asImageBitmap(),
                                            contentDescription = "結帳掃描條碼 1",
                                            modifier = if (isQr) {
                                                Modifier.size(196.dp)
                                            } else {
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(104.dp)
                                            },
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
                                        color = Color(0xFF0F172A),
                                        modifier = Modifier.testTag("detail_card_number")
                                    )

                                    if (card.hasSecondaryBarcode) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        HorizontalDivider(color = Color(0xFFE2E8F0))
                                        Spacer(modifier = Modifier.height(16.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "條碼 2",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF334155)
                                            )
                                            Text(
                                                text = card.secondaryFormatOption.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))

                                        if (secondaryBarcodeBitmap != null) {
                                            val isQr2 = card.secondaryFormatOption == BarcodeFormatOption.QR_CODE
                                            Image(
                                                bitmap = secondaryBarcodeBitmap.asImageBitmap(),
                                                contentDescription = "結帳掃描條碼 2",
                                                modifier = if (isQr2) {
                                                    Modifier.size(196.dp)
                                                } else {
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .height(104.dp)
                                                },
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
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier.testTag("detail_secondary_barcode")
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
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = MonoFontFamily
                                                ),
                                                color = Color(0xFF1E293B),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(card.cardNumber))
                                        onCopyFeedback(if (card.hasSecondaryBarcode) "已複製條碼 1" else "已複製卡號 / 序號")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_card_number_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (card.hasSecondaryBarcode) "複製條碼 1" else "複製序號")
                                }
                                if (card.hasSecondaryBarcode) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(card.secondaryBarcode))
                                            onCopyFeedback("已複製條碼 2")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("copy_secondary_barcode_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("複製條碼 2")
                                    }
                                } else if (card.pinCode.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(card.pinCode))
                                            onCopyFeedback("已複製密碼 / PIN")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("copy_pin_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("複製密碼")
                                    }
                                }
                            }

                            if (card.hasSecondaryBarcode && card.pinCode.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(card.pinCode))
                                        onCopyFeedback("已複製密碼 / PIN")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("copy_pin_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("複製密碼 / PIN")
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (card.cardStatus == CardStatus.ACTIVE && card.remainingBalance > 0L) {
                                Button(
                                    onClick = { onStartMultiCheckout(card) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("detail_start_multi_checkout_button")
                                ) {
                                    Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("開啟連續刷多張模式（結帳快切）", fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            // Prominent Share with Anti-Dispute Log Button
                            FilledTonalButton(
                                onClick = { showShareSheet = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("share_card_with_log_button"),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("分享給親友（自動留存防糾紛紀錄）", fontWeight = FontWeight.SemiBold)
                            }

                            if (card.sourceUrl.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(card.sourceUrl))
                                            )
                                        }.onFailure {
                                            onCopyFeedback("無法開啟連結，請確認網址格式")
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_source_url_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("開啟原即享券 / 簡訊網頁")
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.BrightnessHigh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "結帳自動調亮螢幕",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = boostBrightness,
                                    onCheckedChange = { boostBrightness = it },
                                    modifier = Modifier.testTag("brightness_boost_switch")
                                )
                            }
                        }
                    }
                }
            }

            // Quick Balance Deduction & Top-Up Panel
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (card.isItemVoucher) "快速兌換 ＆ 數量管理" else "快速扣抵 ＆ 餘額管理",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (card.remainingBalance > 0L) {
                            val quickPresets = if (card.isItemVoucher) {
                                listOf(1L, 2L, 3L).filter { card.remainingBalance >= it }
                            } else {
                                listOf(35L, 50L, 100L).filter { card.remainingBalance >= it }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(quickPresets) { preset ->
                                    SuggestionChip(
                                        onClick = {
                                            onRecordTransaction(
                                                card,
                                                TransactionType.SPEND,
                                                preset,
                                                if (card.isItemVoucher) "快速兌換" else "快速扣抵"
                                            )
                                        },
                                        label = {
                                            Text(
                                                if (card.isItemVoucher) "-$preset ${card.displayUnit}" else "-$preset"
                                            )
                                        },
                                        modifier = Modifier.testTag("quick_deduct_$preset")
                                    )
                                }
                                item {
                                    SuggestionChip(
                                        onClick = {
                                            onRecordTransaction(
                                                card,
                                                TransactionType.SPEND,
                                                card.remainingBalance,
                                                if (card.isItemVoucher) "全部兌換完畢" else "全額結清"
                                            )
                                        },
                                        label = { Text(if (card.isItemVoucher) "全部兌換" else "全部扣抵") },
                                        modifier = Modifier.testTag("quick_deduct_all")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    activeTxType = TransactionType.SPEND
                                    txAmountInput = if (card.isItemVoucher) "1" else ""
                                    txNoteInput = ""
                                    showSpendDialog = true
                                },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("record_spend_button")
                            ) {
                                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (card.isItemVoucher) "記錄兌換" else "記錄消費")
                            }
                            OutlinedButton(
                                onClick = {
                                    activeTxType = TransactionType.TOP_UP
                                    txAmountInput = ""
                                    txNoteInput = ""
                                    showSpendDialog = true
                                },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("record_topup_button")
                            ) {
                                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (card.isItemVoucher) "增補 / 校正" else "儲值 / 校正")
                            }
                        }
                    }
                }
            }

            // Immutable Share Audit Log Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldVerified,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "分享與轉贈存證紀錄",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldVerified.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = EmeraldVerified,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "本機存證",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldVerified
                            )
                        }
                    }
                }
            }

            when (shareLogsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = shareLogsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    if (shareLogsState.data.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = "尚無分享紀錄。將禮券分享給親友時，系統會於本機自動記錄時間、當下餘額、接收對象與存證編號，方便日後核對。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(shareLogsState.data, key = { it.id }) { log ->
                            ShareLogAuditCard(
                                log = log,
                                card = card,
                                onCopyProof = {
                                    val proof = buildAuditProofText(log, card)
                                    clipboard.setText(AnnotatedString(proof))
                                    onCopyFeedback("已複製完整存證摘要（${log.receiptCode}）")
                                }
                            )
                        }
                    }
                }
            }

            // Card Metadata & Notes
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = "票券資訊", style = MaterialTheme.typography.titleMedium)
                        InfoLineRow("票券類型", card.typeOption.shortLabel)
                        InfoLineRow(
                            if (card.isItemVoucher) "原始數量" else "原始面額",
                            card.formattedInitial()
                        )
                        InfoLineRow("使用期限", VoucherTextParser.formatDate(card.expiresAtMillis))
                        InfoLineRow("條碼 1 格式", card.formatOption.label)
                        if (card.hasSecondaryBarcode) {
                            InfoLineRow("條碼 2 格式", card.secondaryFormatOption.label)
                        }
                        InfoLineRow("匯入來源", card.platformOption.label)
                        if (card.notes.isNotBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = "備註 / 原始訊息",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = card.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Transaction History Header
            item {
                Text(
                    text = "消費與異動紀錄",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            when (transactionsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = transactionsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    if (transactionsState.data.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = if (card.isItemVoucher) {
                                        "尚無兌換紀錄，門市兌換後點擊「記錄兌換」即可即時追蹤剩餘數量。"
                                    } else {
                                        "尚無消費扣抵紀錄，結帳後點擊「記錄消費」即可即時追蹤餘額。"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(transactionsState.data, key = { it.id }) { tx ->
                            TransactionItemCard(tx = tx, card = card)
                        }
                    }
                }
            }

            // Archive / Restore & Delete Actions
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val isArchivedOrDepleted = card.cardStatus != CardStatus.ACTIVE
                    OutlinedButton(
                        onClick = {
                            onUpdateStatus(
                                card,
                                if (isArchivedOrDepleted) CardStatus.ACTIVE else CardStatus.ARCHIVED
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_archive_button")
                    ) {
                        Icon(
                            imageVector = if (isArchivedOrDepleted) Icons.Rounded.Restore else Icons.Rounded.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArchivedOrDepleted) "恢復使用" else "封存票券")
                    }

                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("delete_card_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("刪除票券")
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showShareSheet && card != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ShareVoucherSheetContent(
                card = card,
                isSaving = isSaving,
                onSubmitShare = { recipient, contact, channel, scope, includePin, archiveAfter, note, launchSystemShare ->
                    onShareWithLog(
                        card,
                        recipient,
                        contact,
                        channel,
                        scope,
                        includePin,
                        archiveAfter,
                        note
                    ) { createdLog ->
                        showShareSheet = false
                        if (launchSystemShare) {
                            val shareText = buildOutgoingShareMessage(
                                card = card,
                                log = createdLog,
                                includePin = includePin
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${card.brandName} ${card.title} 禮券分享")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "分享商品卡給 $recipient"))
                        }
                    }
                }
            )
        }
    }

    if (showSpendDialog && card != null) {
        AlertDialog(
            onDismissRequest = { showSpendDialog = false },
            title = {
                Text(
                    when (activeTxType) {
                        TransactionType.SPEND -> if (card.isItemVoucher) "記錄物品兌換" else "記錄消費扣抵"
                        TransactionType.TOP_UP -> if (card.isItemVoucher) "增補或校正數量" else "儲值或校正餘額"
                        TransactionType.ADJUST -> if (card.isItemVoucher) "直接校正剩餘數量" else "直接校正剩餘餘額"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeTxType != TransactionType.SPEND) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SuggestionChip(
                                onClick = { activeTxType = TransactionType.TOP_UP },
                                label = {
                                    Text(
                                        if (activeTxType == TransactionType.TOP_UP) {
                                            if (card.isItemVoucher) "✓ 增補" else "✓ 加值"
                                        } else {
                                            if (card.isItemVoucher) "增補" else "加值"
                                        }
                                    )
                                }
                            )
                            SuggestionChip(
                                onClick = { activeTxType = TransactionType.ADJUST },
                                label = {
                                    Text(
                                        if (activeTxType == TransactionType.ADJUST) {
                                            if (card.isItemVoucher) "✓ 直接設定數量" else "✓ 直接設定餘額"
                                        } else {
                                            if (card.isItemVoucher) "直接設定數量" else "直接設定餘額"
                                        }
                                    )
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = txAmountInput,
                        onValueChange = { txAmountInput = it.filter(Char::isDigit).take(7) },
                        label = {
                            Text(
                                when (activeTxType) {
                                    TransactionType.SPEND -> if (card.isItemVoucher) "兌換數量 (${card.displayUnit})" else "消費金額 (NT$)"
                                    TransactionType.TOP_UP -> if (card.isItemVoucher) "增補數量 (${card.displayUnit})" else "加值金額 (NT$)"
                                    TransactionType.ADJUST -> if (card.isItemVoucher) "校正後數量 (${card.displayUnit})" else "校正後餘額 (NT$)"
                                }
                            )
                        },
                        suffix = if (card.isItemVoucher) { { Text(card.displayUnit) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_amount_input")
                    )
                    OutlinedTextField(
                        value = txNoteInput,
                        onValueChange = { txNoteInput = it.take(100) },
                        label = { Text(if (card.isItemVoucher) "兌換門市或備註（選填）" else "消費項目或備註（選填）") },
                        placeholder = { Text(if (card.isItemVoucher) "例如：信義門市兌換" else "例如：大杯美式、門市早餐") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amount = txAmountInput.toLongOrNull() ?: 0L
                        if (amount > 0L || activeTxType == TransactionType.ADJUST) {
                            onRecordTransaction(card, activeTxType, amount, txNoteInput)
                            showSpendDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_transaction_button")
                ) {
                    Text("確認儲存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpendDialog = false }) { Text("取消") }
            }
        )
    }

    if (showDeleteConfirm && card != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("確定要刪除這張商品卡？") },
            text = { Text("刪除「${card.title}」後，卡片條碼、消費紀錄與分享存證紀錄將一併移除且無法復原。若僅需保留紀錄建議改用「封存票券」。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(card.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_card_button")
                ) {
                    Text("確認刪除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ShareVoucherSheetContent(
    card: GiftCard,
    isSaving: Boolean,
    onSubmitShare: (
        recipientName: String,
        recipientContact: String,
        channel: ShareChannel,
        scope: ShareScope,
        includePin: Boolean,
        archiveAfterShare: Boolean,
        note: String,
        launchSystemShare: Boolean
    ) -> Unit
) {
    var recipientName by remember { mutableStateOf("") }
    var recipientContact by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf(ShareChannel.LINE) }
    var selectedScope by remember { mutableStateOf(ShareScope.FULL_TRANSFER) }
    var includePin by remember { mutableStateOf(card.pinCode.isNotBlank()) }
    var archiveAfterShare by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "分享商品卡並建立存證",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        // Anti-dispute notice box
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = EmeraldVerified.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = EmeraldVerified,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "分享紀錄保護：送出前會先於本機記錄分享時間、當下${if (card.isItemVoucher) "剩餘數量" else "餘額"} ${card.formattedRemaining()}、接收對象與唯一存證編號，方便日後核對並隨備份檔保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        OutlinedTextField(
            value = recipientName,
            onValueChange = {
                recipientName = it.take(80)
                if (errorText != null) errorText = null
            },
            label = { Text("接收人姓名 / 稱呼 *") },
            placeholder = { Text("例如：王小明、媽媽、同事 Alex") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("share_recipient_name_input")
        )

        OutlinedTextField(
            value = recipientContact,
            onValueChange = { recipientContact = it.take(100) },
            label = { Text("對方聯絡資訊（選填，方便備查）") },
            placeholder = { Text("例如：LINE 名稱、手機末三碼或 Email") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("share_recipient_contact_input")
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "分享方式與權限",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ShareScope.entries) { scope ->
                    FilterChip(
                        selected = selectedScope == scope,
                        onClick = {
                            selectedScope = scope
                            archiveAfterShare = (scope == ShareScope.FULL_TRANSFER)
                        },
                        label = { Text(scope.label) },
                        modifier = Modifier.testTag("share_scope_${scope.code.lowercase()}")
                    )
                }
            }
            Text(
                text = selectedScope.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "分享管道",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ShareChannel.entries) { ch ->
                    FilterChip(
                        selected = selectedChannel == ch,
                        onClick = { selectedChannel = ch },
                        label = { Text(ch.label) }
                    )
                }
            }
        }

        if (card.pinCode.isNotBlank() && selectedScope != ShareScope.LINK_ONLY) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "分享訊息中一併附帶密碼 (PIN)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = includePin,
                    onCheckedChange = { includePin = it }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "分享後自動封存此卡",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "避免自己誤刷已轉贈給親友的餘額，紀錄仍完整保留",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = archiveAfterShare,
                onCheckedChange = { archiveAfterShare = it }
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(200) },
            label = { Text("備註說明（選填）") },
            placeholder = { Text("例如：聚餐拆帳、生日賀禮、代購抵扣") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("share_note_input")
        )

        if (errorText != null) {
            Text(
                text = errorText.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Button(
            onClick = {
                if (recipientName.trim().isEmpty()) {
                    errorText = "請填寫接收人姓名或稱呼，方便日後查證"
                    return@Button
                }
                if (selectedScope == ShareScope.LINK_ONLY && card.sourceUrl.isBlank()) {
                    errorText = "此商品卡沒有儲存票券網址，請改選「轉贈移交」或「共同使用」"
                    return@Button
                }
                onSubmitShare(
                    recipientName.trim(),
                    recipientContact.trim(),
                    selectedChannel,
                    selectedScope,
                    includePin && card.pinCode.isNotBlank() && selectedScope != ShareScope.LINK_ONLY,
                    archiveAfterShare,
                    note.trim(),
                    true
                )
            },
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("confirm_share_and_send_button")
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("建立存證並傳送分享")
            }
        }

        OutlinedButton(
            onClick = {
                if (recipientName.trim().isEmpty()) {
                    errorText = "請填寫接收人姓名或稱呼，方便日後查證"
                    return@OutlinedButton
                }
                onSubmitShare(
                    recipientName.trim(),
                    recipientContact.trim(),
                    ShareChannel.IN_PERSON,
                    selectedScope,
                    includePin && card.pinCode.isNotBlank(),
                    archiveAfterShare,
                    note.trim(),
                    false
                )
            },
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("confirm_share_log_only_button")
        ) {
            Text("當面出示條碼（僅留存本機存證紀錄）")
        }
    }
}

@Composable
private fun ShareLogAuditCard(
    log: ShareLog,
    card: GiftCard,
    onCopyProof: () -> Unit
) {
    val timeMillis = log.createdAtMillis
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("share_log_item_${log.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = log.recipientName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (log.recipientContact.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "(${log.recipientContact})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${log.shareChannel.label} · ${log.shareScope.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "分享當下${if (card.isItemVoucher) "數量" else "餘額"}：${card.formattedAmount(log.balanceAtShare)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (log.includedPin) "已附帶密碼" else "未附帶密碼",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (log.note.isNotBlank()) {
                Text(
                    text = "備註：${log.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "存證編號 ${log.receiptCode}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "紀錄時間 ${VoucherTextParser.formatDateTime(timeMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onCopyProof,
                    modifier = Modifier.testTag("copy_proof_${log.id}")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("複製存證")
                }
            }
        }
    }
}

private fun buildOutgoingShareMessage(
    card: GiftCard,
    log: ShareLog,
    includePin: Boolean
): String = buildString {
    appendLine("【拾券 · 台灣商品卡分享】")
    appendLine("品牌：${card.brandName}")
    appendLine("品項：${card.title}")
    appendLine("分享當下${if (card.isItemVoucher) "數量" else "餘額"}：${card.formattedAmount(log.balanceAtShare)}")
    appendLine("有效期限：${VoucherTextParser.formatDate(card.expiresAtMillis)}")
    if (log.shareScope != ShareScope.LINK_ONLY) {
        appendLine(if (card.hasSecondaryBarcode) "條碼 1：${card.cardNumber}" else "卡號 / 序號：${card.cardNumber}")
        if (card.hasSecondaryBarcode) {
            appendLine("條碼 2：${card.secondaryBarcode}")
        }
        if (includePin && card.pinCode.isNotBlank()) {
            appendLine("密碼 / PIN：${card.pinCode}")
        }
    }
    if (card.sourceUrl.isNotBlank()) {
        appendLine("原票券網址：${card.sourceUrl}")
    }
    appendLine("方式：${log.shareScope.label}（對象：${log.recipientName}）")
    if (log.note.isNotBlank()) {
        appendLine("備註：${log.note}")
    }
    append("存證編號：${log.receiptCode}")
}

private fun buildAuditProofText(log: ShareLog, card: GiftCard): String {
    val timeMillis = log.createdAtMillis
    return buildString {
        appendLine("【拾券 · 分享防糾紛存證摘要】")
        appendLine("存證編號：${log.receiptCode}")
        appendLine("紀錄時間：${VoucherTextParser.formatDateTime(timeMillis)}")
        appendLine("商品卡：${log.brandName} - ${log.cardTitle}")
        appendLine("卡號末碼：${log.cardNumberMasked}")
        appendLine("接收對象：${log.recipientName}${if (log.recipientContact.isNotBlank()) " (${log.recipientContact})" else ""}")
        appendLine("管道與方式：${log.shareChannel.label} / ${log.shareScope.label}")
        appendLine("分享當下${if (card.isItemVoucher) "數量" else "餘額"}：${card.formattedAmount(log.balanceAtShare)}")
        appendLine("密碼提供：${if (log.includedPin) "有提供 PIN" else "未提供 PIN"}")
        if (log.note.isNotBlank()) {
            append("備註：${log.note}")
        }
    }.trim()
}

@Composable
private fun InfoLineRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TransactionItemCard(tx: CardTransaction, card: GiftCard) {
    val isSpend = tx.transactionType == TransactionType.SPEND
    val amountPrefix = when (tx.transactionType) {
        TransactionType.SPEND -> "-"
        TransactionType.TOP_UP -> "+"
        TransactionType.ADJUST -> "="
    }
    val amountColor = if (isSpend) MaterialTheme.colorScheme.error else EmeraldVerified
    val timeMillis = tx.createdAtMillis

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.note.ifBlank { tx.transactionType.label },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = buildString {
                            append(VoucherTextParser.formatDateTime(timeMillis))
                            if (tx.actorName.isNotBlank()) {
                                append(" · ")
                                append(tx.actorName)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${amountPrefix}${card.formattedAmount(tx.amount)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
                Text(
                    text = "${if (card.isItemVoucher) "剩餘" else "餘額"} ${card.formattedAmount(tx.balanceAfter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
