package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.CardStatus
import com.example.data.model.GiftCard
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TaiwanBrandCatalog
import com.example.data.model.VoucherType
import com.example.ui.theme.MonoFontFamily
import com.example.util.BarcodeHelper
import com.example.util.VoucherTextParser

enum class BarcodeFieldTarget {
    PRIMARY,
    SECONDARY
}

data class ScannedFieldUpdate(
    val target: BarcodeFieldTarget,
    val rawValue: String,
    val format: BarcodeFormatOption
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCardScreen(
    existingCard: GiftCard?,
    draft: ParsedVoucherDraft?,
    scannedFieldUpdate: ScannedFieldUpdate?,
    onScannedFieldConsumed: () -> Unit,
    scannedScreenshotBarcodes: ScannedBarcodeResult?,
    onScannedScreenshotBarcodesConsumed: () -> Unit,
    isProcessingScreenshot: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onLaunchScannerForField: (BarcodeFieldTarget) -> Unit,
    onPickScreenshotForBarcodes: () -> Unit,
    onSave: (
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String,
        secondaryBarcodeFormat: BarcodeFormatOption,
        voucherType: VoucherType,
        unitLabel: String,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        status: CardStatus,
        pinned: Boolean,
        notes: String
    ) -> Unit
) {
    val isEditMode = existingCard != null

    var selectedBrandId by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.brandId ?: draft?.brandId ?: "seven_eleven")
    }
    var customBrandName by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.brandName
                ?: draft?.brandName
                ?: TaiwanBrandCatalog.byId(selectedBrandId).displayName
        )
    }
    var title by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.title
                ?: draft?.title?.takeIf { it.isNotBlank() }
                ?: "${TaiwanBrandCatalog.byId(selectedBrandId).displayName} 商品卡"
        )
    }
    var cardNumber by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.cardNumber ?: draft?.cardNumber ?: "")
    }
    var barcodeFormat by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.formatOption ?: draft?.barcodeFormat ?: BarcodeFormatOption.CODE_128
        )
    }
    var secondaryBarcode by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.secondaryBarcode ?: draft?.secondaryBarcode ?: "")
    }
    var secondaryBarcodeFormat by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.secondaryFormatOption
                ?: draft?.secondaryBarcodeFormat
                ?: BarcodeFormatOption.CODE_128
        )
    }
    var showSecondarySection by remember(existingCard?.id, draft) {
        mutableStateOf(
            (existingCard?.secondaryBarcode ?: draft?.secondaryBarcode).orEmpty().isNotBlank() ||
                selectedBrandId == "seven_eleven"
        )
    }
    var pinCode by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.pinCode ?: draft?.pinCode ?: "")
    }
    var voucherType by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.typeOption ?: draft?.voucherType ?: VoucherType.BALANCE)
    }
    var unitLabel by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.unitLabel?.takeIf { it.isNotBlank() }
                ?: draft?.unitLabel?.takeIf { it.isNotBlank() }
                ?: "份"
        )
    }
    var initialBalanceText by remember(existingCard?.id, draft) {
        val init = existingCard?.initialBalance ?: draft?.amount ?: 0L
        mutableStateOf(if (init > 0L) init.toString() else "")
    }
    var remainingBalanceText by remember(existingCard?.id, draft) {
        val rem = existingCard?.remainingBalance ?: draft?.amount ?: 0L
        mutableStateOf(if (rem > 0L) rem.toString() else "")
    }
    var sourcePlatform by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.platformOption ?: draft?.sourcePlatform ?: SourcePlatformOption.MANUAL
        )
    }
    var sourceUrl by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.sourceUrl ?: draft?.sourceUrl ?: "")
    }
    var expiresAtMillis by remember(existingCard?.id, draft) {
        mutableLongStateOf(existingCard?.expiresAtMillis ?: draft?.expiresAtMillis ?: 0L)
    }
    var notes by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.notes ?: draft?.notes ?: "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    // Apply single-field scan return without overwriting other form inputs
    LaunchedEffect(scannedFieldUpdate) {
        if (scannedFieldUpdate != null) {
            when (scannedFieldUpdate.target) {
                BarcodeFieldTarget.PRIMARY -> {
                    cardNumber = scannedFieldUpdate.rawValue.take(120)
                    barcodeFormat = scannedFieldUpdate.format
                }
                BarcodeFieldTarget.SECONDARY -> {
                    secondaryBarcode = scannedFieldUpdate.rawValue.take(120)
                    secondaryBarcodeFormat = scannedFieldUpdate.format
                    showSecondarySection = true
                }
            }
            onScannedFieldConsumed()
        }
    }

    // Apply dual-barcode screenshot scan inside Add/Edit without wiping user's existing title/balance
    LaunchedEffect(scannedScreenshotBarcodes) {
        if (scannedScreenshotBarcodes != null) {
            if (scannedScreenshotBarcodes.primaryValue.isNotBlank()) {
                cardNumber = scannedScreenshotBarcodes.primaryValue.take(120)
                barcodeFormat = scannedScreenshotBarcodes.primaryFormat
            }
            if (scannedScreenshotBarcodes.secondaryValue.isNotBlank()) {
                secondaryBarcode = scannedScreenshotBarcodes.secondaryValue.take(120)
                secondaryBarcodeFormat = scannedScreenshotBarcodes.secondaryFormat
                showSecondarySection = true
            }
            onScannedScreenshotBarcodesConsumed()
        }
    }

    val selectedBrand = TaiwanBrandCatalog.byId(selectedBrandId)

    val previewBitmap1 = remember(cardNumber, barcodeFormat) {
        if (cardNumber.isBlank() || barcodeFormat == BarcodeFormatOption.NONE) null
        else {
            val isQr = barcodeFormat == BarcodeFormatOption.QR_CODE
            BarcodeHelper.generateBarcodeBitmap(
                content = cardNumber.trim(),
                formatOption = barcodeFormat,
                widthPx = if (isQr) 360 else 720,
                heightPx = if (isQr) 360 else 200
            )
        }
    }

    val previewBitmap2 = remember(secondaryBarcode, secondaryBarcodeFormat) {
        if (secondaryBarcode.isBlank() || secondaryBarcodeFormat == BarcodeFormatOption.NONE) null
        else {
            val isQr = secondaryBarcodeFormat == BarcodeFormatOption.QR_CODE
            BarcodeHelper.generateBarcodeBitmap(
                content = secondaryBarcode.trim(),
                formatOption = secondaryBarcodeFormat,
                widthPx = if (isQr) 360 else 720,
                heightPx = if (isQr) 360 else 200
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditMode) "編輯商品卡" else "新增台灣商品卡") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("add_edit_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回"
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (draft != null && !isEditMode) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = if (draft.secondaryBarcode.isNotBlank()) {
                            "已自動辨識到 2 組條碼與票券資訊！請核對條碼 1、條碼 2 與金額後點擊儲存。"
                        } else {
                            "已自動帶入辨識結果，若是 7-ELEVEN 雙條碼商品卡，可順手補掃「條碼 2」。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // 1. Taiwan Brand Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "選擇台灣商家品牌",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(TaiwanBrandCatalog.allBrands, key = { it.id }) { brand ->
                        val isSelected = selectedBrandId == brand.id
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val previousDefault = "${selectedBrand.displayName} 商品卡"
                                selectedBrandId = brand.id
                                if (brand.id == "seven_eleven") {
                                    showSecondarySection = true
                                }
                                if (brand.id != "other") {
                                    customBrandName = brand.displayName
                                    if (title.isBlank() || title == previousDefault) {
                                        title = "${brand.displayName} 商品卡"
                                    }
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(brand.primaryColor)
                                )
                            },
                            label = { Text(brand.shortBadge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = brand.primaryColor,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("brand_chip_${brand.id}")
                        )
                    }
                }

                if (selectedBrandId == "other") {
                    OutlinedTextField(
                        value = customBrandName,
                        onValueChange = { customBrandName = it.take(80) },
                        label = { Text("自訂商家名稱 *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_brand_input")
                    )
                }
            }

            // 2. Title
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text("商品卡名稱 / 說明 *") },
                placeholder = { Text("例如：7-ELEVEN 雲端開心卡 $500") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_title_input")
            )

            // Quick Screenshot Dual-Barcode Auto-Fill (especially helpful in Edit mode or when adding Bar 2 from same-device screenshot)
            FilledTonalButton(
                onClick = onPickScreenshotForBarcodes,
                enabled = !isProcessingScreenshot && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("form_pick_screenshot_barcodes_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isProcessingScreenshot) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在辨識截圖中的雙條碼…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("從相簿截圖自動掃入條碼 1 ＆ 2")
                }
            }

            // 3. Primary Barcode (條碼 1)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "第一段條碼 / 卡號 *",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = cardNumber,
                        onValueChange = { cardNumber = it.take(120) },
                        label = { Text("條碼 1 內容 / 卡號序號 *") },
                        placeholder = { Text("掃描或輸入第一段條碼數字") },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFontFamily),
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = { onLaunchScannerForField(BarcodeFieldTarget.PRIMARY) },
                                modifier = Modifier.testTag("field_scan_barcode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = "相機掃描填入條碼 1",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_number_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BarcodeFormatOption.entries) { option ->
                            FilterChip(
                                selected = barcodeFormat == option,
                                onClick = { barcodeFormat = option },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }
            }

            // 4. Secondary Barcode (條碼 2 — for 7-ELEVEN & dual-barcode Taiwan gift cards)
            if (!showSecondarySection) {
                OutlinedButton(
                    onClick = { showSecondarySection = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("add_secondary_barcode_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("新增第二段條碼（7-ELEVEN 等雙條碼商品卡）")
                }
            }

            AnimatedVisibility(visible = showSecondarySection) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "第二段條碼（選填）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "7-ELEVEN 商品卡結帳會連刷兩組條碼，可點右側掃描鍵獨立補掃",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (secondaryBarcode.isBlank()) {
                                IconButton(onClick = { showSecondarySection = false }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "收起第二段條碼"
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = secondaryBarcode,
                            onValueChange = { secondaryBarcode = it.take(120) },
                            label = { Text("條碼 2 內容（例如下方條碼 / 檢核碼）") },
                            placeholder = { Text("掃描或輸入第二段條碼") },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFontFamily),
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = { onLaunchScannerForField(BarcodeFieldTarget.SECONDARY) },
                                    modifier = Modifier.testTag("field_scan_secondary_barcode_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = "相機掃描填入條碼 2",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("secondary_barcode_input")
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BarcodeFormatOption.entries) { option ->
                                FilterChip(
                                    selected = secondaryBarcodeFormat == option,
                                    onClick = { secondaryBarcodeFormat = option },
                                    label = { Text(option.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Live Stacked Barcode Preview
            if (previewBitmap1 != null || previewBitmap2 != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (previewBitmap2 != null) "結帳雙條碼即時預覽" else "結帳條碼即時預覽",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF475569),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (previewBitmap1 != null) {
                            Image(
                                bitmap = previewBitmap1.asImageBitmap(),
                                contentDescription = "條碼 1 預覽",
                                modifier = if (barcodeFormat == BarcodeFormatOption.QR_CODE) {
                                    Modifier.size(120.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(66.dp)
                                },
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = cardNumber.trim(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = Color(0xFF0F172A)
                            )
                        }
                        if (previewBitmap2 != null) {
                            HorizontalDivider(color = Color(0xFFE2E8F0))
                            Image(
                                bitmap = previewBitmap2.asImageBitmap(),
                                contentDescription = "條碼 2 預覽",
                                modifier = if (secondaryBarcodeFormat == BarcodeFormatOption.QR_CODE) {
                                    Modifier.size(120.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(66.dp)
                                },
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = secondaryBarcode.trim(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = Color(0xFF0F172A)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = pinCode,
                onValueChange = { pinCode = it.take(60) },
                label = { Text("驗證碼 / 密碼 PIN（選填）") },
                placeholder = { Text("部分即享券或實體卡背面密碼") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFontFamily),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_pin_input")
            )

            // 5. Voucher Type (儲值金額卡 vs 物品兌換券) & Balance / Quantity
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "票券類型與額度",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoucherType.entries.forEach { option ->
                        FilterChip(
                            selected = voucherType == option,
                            onClick = {
                                voucherType = option
                                if (option == VoucherType.ITEM_COUNT && initialBalanceText.isBlank()) {
                                    initialBalanceText = "1"
                                    remainingBalanceText = "1"
                                }
                            },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("voucher_type_${option.code.lowercase()}")
                        )
                    }
                }

                if (voucherType == VoucherType.ITEM_COUNT) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "兌換單位（如：茶葉蛋用「顆」、咖啡用「杯」）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("顆", "杯", "份", "支", "瓶", "張")) { unit ->
                                FilterChip(
                                    selected = unitLabel == unit,
                                    onClick = { unitLabel = unit },
                                    label = { Text(unit) },
                                    modifier = Modifier.testTag("unit_chip_$unit")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = unitLabel,
                            onValueChange = { unitLabel = it.take(12) },
                            label = { Text("自訂單位") },
                            placeholder = { Text("顆 / 杯 / 份 / 盒") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_unit_input")
                        )
                    }
                }

                val isItemMode = voucherType == VoucherType.ITEM_COUNT
                val displayUnit = unitLabel.ifBlank { "份" }
                val presets = if (isItemMode) listOf(1L, 2L, 3L, 5L, 10L) else listOf(50L, 100L, 200L, 500L, 1000L)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets) { preset ->
                        SuggestionChip(
                            onClick = {
                                initialBalanceText = preset.toString()
                                remainingBalanceText = preset.toString()
                            },
                            label = { Text(if (isItemMode) "$preset $displayUnit" else "$$preset") },
                            modifier = Modifier.testTag("preset_amount_$preset")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = initialBalanceText,
                        onValueChange = { raw ->
                            val clean = raw.filter(Char::isDigit).take(7)
                            val wasSame = remainingBalanceText == initialBalanceText
                            initialBalanceText = clean
                            if (!isEditMode && (remainingBalanceText.isEmpty() || wasSame)) {
                                remainingBalanceText = clean
                            }
                        },
                        label = { Text(if (isItemMode) "原始數量" else "原始面額") },
                        prefix = if (!isItemMode) { { Text("NT$ ") } } else null,
                        suffix = if (isItemMode) { { Text(displayUnit) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("initial_balance_input")
                    )

                    OutlinedTextField(
                        value = remainingBalanceText,
                        onValueChange = { remainingBalanceText = it.filter(Char::isDigit).take(7) },
                        label = { Text(if (isItemMode) "剩餘數量" else "目前餘額") },
                        prefix = if (!isItemMode) { { Text("NT$ ") } } else null,
                        suffix = if (isItemMode) { { Text(displayUnit) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("remaining_balance_input")
                    )
                }
            }

            // 6. Expiry Date Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "有效期限",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("select_expiry_date_button")
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(VoucherTextParser.formatDate(expiresAtMillis))
                    }
                    if (expiresAtMillis > 0L) {
                        IconButton(onClick = { expiresAtMillis = 0L }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除有效期限")
                        }
                    }
                }
            }

            // 7. Source Platform
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "購買 / 取得來源",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SourcePlatformOption.entries) { platform ->
                        FilterChip(
                            selected = sourcePlatform == platform,
                            onClick = { sourcePlatform = platform },
                            label = { Text(platform.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = sourceUrl,
                onValueChange = { sourceUrl = it.take(500) },
                label = { Text("即享券 / 原票券連結（選填）") },
                placeholder = { Text("https://...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("source_url_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(500) },
                label = { Text("備註 / 簡訊摘要（選填）") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_notes_input")
            )

            if (validationError != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val resolvedBrandName = if (selectedBrandId == "other") {
                        customBrandName.trim()
                    } else {
                        selectedBrand.displayName
                    }
                    if (resolvedBrandName.isEmpty()) {
                        validationError = "請輸入商家品牌名稱"
                        return@Button
                    }
                    if (title.trim().isEmpty()) {
                        validationError = "請輸入商品卡名稱"
                        return@Button
                    }
                    if (cardNumber.trim().isEmpty()) {
                        validationError = "請掃描或輸入條碼 1 序號"
                        return@Button
                    }
                    validationError = null
                    val defaultInit = if (voucherType == VoucherType.ITEM_COUNT) 1L else 0L
                    val initBal = initialBalanceText.toLongOrNull() ?: defaultInit
                    val remBal = remainingBalanceText.toLongOrNull() ?: initBal
                    onSave(
                        selectedBrandId,
                        resolvedBrandName,
                        title.trim(),
                        cardNumber.trim(),
                        pinCode.trim(),
                        barcodeFormat,
                        secondaryBarcode.trim(),
                        secondaryBarcodeFormat,
                        voucherType,
                        unitLabel.trim().ifBlank { "份" },
                        initBal,
                        remBal,
                        sourcePlatform,
                        sourceUrl.trim(),
                        expiresAtMillis,
                        existingCard?.cardStatus ?: CardStatus.ACTIVE,
                        existingCard?.pinned ?: false,
                        notes.trim()
                    )
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_card_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isEditMode) "儲存變更" else "收入拾券")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = if (expiresAtMillis > 0L) expiresAtMillis else System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            expiresAtMillis = picked
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("確定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
