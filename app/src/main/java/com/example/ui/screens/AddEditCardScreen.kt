package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.example.ui.theme.MonoFontFamily
import com.example.util.BarcodeHelper
import com.example.util.VoucherTextParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCardScreen(
    existingCard: GiftCard?,
    draft: ParsedVoucherDraft?,
    isSaving: Boolean,
    onBack: () -> Unit,
    onLaunchScannerForField: () -> Unit,
    onSave: (
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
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
    var pinCode by remember(existingCard?.id, draft) {
        mutableStateOf(existingCard?.pinCode ?: draft?.pinCode ?: "")
    }
    var barcodeFormat by remember(existingCard?.id, draft) {
        mutableStateOf(
            existingCard?.formatOption ?: draft?.barcodeFormat ?: BarcodeFormatOption.CODE_128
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

    val selectedBrand = TaiwanBrandCatalog.byId(selectedBrandId)

    val previewBitmap = remember(cardNumber, barcodeFormat) {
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
                        text = "已自動帶入辨識結果，請確認金額、序號與到期日後點擊儲存。",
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

            // 2. Title & Card Number / Barcode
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

            OutlinedTextField(
                value = cardNumber,
                onValueChange = { cardNumber = it.take(120) },
                label = { Text("卡號 / 條碼 / 兌換序號 *") },
                placeholder = { Text("掃描或輸入條碼數字與序號") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFontFamily),
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = onLaunchScannerForField,
                        modifier = Modifier.testTag("field_scan_barcode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "相機掃描填入條碼",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_number_input")
            )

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

            // Barcode format selector + live preview
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "結帳條碼格式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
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

                if (previewBitmap != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "條碼預覽",
                                modifier = if (barcodeFormat == BarcodeFormatOption.QR_CODE) {
                                    Modifier.size(120.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(68.dp)
                                },
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }

            // 3. Balance & Quick Denominations
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "面額與餘額 (NT$)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(100L, 200L, 500L, 1000L, 2000L)) { preset ->
                        SuggestionChip(
                            onClick = {
                                initialBalanceText = preset.toString()
                                remainingBalanceText = preset.toString()
                            },
                            label = { Text("$$preset") },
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
                        label = { Text("原始面額") },
                        prefix = { Text("NT$ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("initial_balance_input")
                    )

                    OutlinedTextField(
                        value = remainingBalanceText,
                        onValueChange = { remainingBalanceText = it.filter(Char::isDigit).take(7) },
                        label = { Text("目前餘額") },
                        prefix = { Text("NT$ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("remaining_balance_input")
                    )
                }
            }

            // 4. Expiry Date Picker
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

            // 5. Source Platform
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
                        validationError = "請掃描或輸入條碼序號"
                        return@Button
                    }
                    validationError = null
                    val initBal = initialBalanceText.toLongOrNull() ?: 0L
                    val remBal = remainingBalanceText.toLongOrNull() ?: initBal
                    onSave(
                        selectedBrandId,
                        resolvedBrandName,
                        title.trim(),
                        cardNumber.trim(),
                        pinCode.trim(),
                        barcodeFormat,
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
                    Text(if (isEditMode) "儲存變更" else "收入票券夾")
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
