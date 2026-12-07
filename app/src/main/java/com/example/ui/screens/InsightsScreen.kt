package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.CardStatus
import com.example.data.model.GiftCard
import com.example.data.model.TaiwanBrandCatalog
import com.example.data.model.UiState
import com.example.security.VaultCrypto
import com.example.ui.theme.EmeraldVerified
import com.example.util.VoucherTextParser

private data class BrandBreakdown(
    val brandId: String,
    val brandName: String,
    val balanceCardCount: Int,
    val totalBalance: Long,
    val itemVoucherCount: Int,
    val totalItemUnits: Long
)

@Composable
fun InsightsScreen(
    cardsState: UiState<List<GiftCard>>,
    isSaving: Boolean,
    onCardClick: (GiftCard) -> Unit,
    onRequestExportBackup: (passphrase: String?) -> Unit,
    onRequestImportBackup: () -> Unit,
    onClearAllLocalData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCards = (cardsState as? UiState.Success)?.data ?: emptyList()
    val activeCards = remember(allCards) { allCards.filter { it.cardStatus == CardStatus.ACTIVE } }
    val activeBalanceCards = remember(activeCards) { activeCards.filter { !it.isItemVoucher } }
    val activeItemVouchers = remember(activeCards) { activeCards.filter { it.isItemVoucher } }
    val totalBalance = remember(activeBalanceCards) { activeBalanceCards.sumOf { it.remainingBalance } }

    var showExportDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }

    val brandBreakdowns = remember(activeCards) {
        activeCards
            .groupBy { it.brandId }
            .map { (brandId, cards) ->
                val balCards = cards.filter { !it.isItemVoucher }
                val itemCards = cards.filter { it.isItemVoucher }
                BrandBreakdown(
                    brandId = brandId,
                    brandName = cards.firstOrNull()?.brandName ?: TaiwanBrandCatalog.byId(brandId).displayName,
                    balanceCardCount = balCards.size,
                    totalBalance = balCards.sumOf { it.remainingBalance },
                    itemVoucherCount = itemCards.size,
                    totalItemUnits = itemCards.sumOf { it.remainingBalance }
                )
            }
            .sortedWith(compareByDescending<BrandBreakdown> { it.totalBalance }.thenByDescending { it.totalItemUnits })
    }

    val upcomingExpiring = remember(activeCards) {
        val now = System.currentTimeMillis()
        activeCards
            .filter { it.expiresAtMillis > 0L }
            .sortedBy { it.expiresAtMillis }
            .filter { (it.daysUntilExpiry(now) ?: Long.MAX_VALUE) <= 60L }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "資產統計與效期雷達",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Brand Distribution Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PieChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "各品牌可用餘額與兌換券分布",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (brandBreakdowns.isEmpty()) {
                        Text(
                            text = "尚未有可用餘額的商品卡或兌換券，匯入卡片後將自動為您統計各超商與量販品牌資產。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        brandBreakdowns.forEach { item ->
                            val brand = TaiwanBrandCatalog.byId(item.brandId)
                            val ratio = if (totalBalance > 0L && item.totalBalance > 0L) {
                                (item.totalBalance.toFloat() / totalBalance.toFloat()).coerceIn(0f, 1f)
                            } else 0f

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(brand.primaryColor)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val countSummary = buildList {
                                            if (item.balanceCardCount > 0) add("${item.balanceCardCount}張儲值卡")
                                            if (item.itemVoucherCount > 0) add("${item.itemVoucherCount}張兌換券")
                                        }.joinToString(" · ")
                                        Text(
                                            text = "${item.brandName} ($countSummary)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        if (item.totalBalance > 0L) {
                                            Text(
                                                text = VoucherTextParser.formatCurrency(item.totalBalance),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = brand.primaryColor
                                            )
                                        }
                                        if (item.totalItemUnits > 0L) {
                                            Text(
                                                text = "兌換券 ${item.totalItemUnits} 份",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                                if (item.totalBalance > 0L) {
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = brand.primaryColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Item Vouchers Quick Summary
        if (activeItemVouchers.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Redeem,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "待兌換物品券 (${activeItemVouchers.size} 張)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        activeItemVouchers.take(6).forEach { voucher ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onCardClick(voucher) }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${voucher.brand.shortBadge} · ${voucher.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = voucher.formattedRemaining(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expiring Timeline Card
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.EventAvailable,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "60 天內到期提醒 (${upcomingExpiring.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        if (upcomingExpiring.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = "太棒了！目前沒有 60 天內即將到期的票券。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(upcomingExpiring, key = { it.id }) { card ->
                val days = card.daysUntilExpiry() ?: 0L
                val urgencyColor = when {
                    days < 0L -> MaterialTheme.colorScheme.error
                    days <= 14L -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.secondary
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onCardClick(card) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, urgencyColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = card.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "效期 ${VoucherTextParser.formatDate(card.expiresAtMillis)} · ${if (card.isItemVoucher) "剩餘" else "餘額"} ${card.formattedRemaining()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = urgencyColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (days < 0L) "已過期" else if (days == 0L) "今天到期" else "剩 $days 天",
                                style = MaterialTheme.typography.labelMedium,
                                color = urgencyColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Local Offline Privacy & Backup Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本機離線票夾",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "免登入 · 資料僅存於此手機（共 ${allCards.size} 張票券）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldVerified.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = EmeraldVerified,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "100% 離線",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EmeraldVerified
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmeraldVerified.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EnhancedEncryption,
                                contentDescription = null,
                                tint = EmeraldVerified,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "不連網、不上傳任何伺服器",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "本 App 未申請網路權限，所有卡號、條碼與密碼完全留在本機。換機前可匯出 AES-256 加密備份檔自行保存。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showExportDialog = true },
                        enabled = !isSaving && allCards.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_backup_button")
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("匯出本機備份檔 (.json)", fontWeight = FontWeight.SemiBold)
                    }

                    FilledTonalButton(
                        onClick = onRequestImportBackup,
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_backup_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("匯入還原備份檔 (.json)")
                    }

                    OutlinedButton(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("privacy_policy_button")
                    ) {
                        Icon(Icons.Rounded.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("隱私權與本機安全說明")
                    }

                    OutlinedButton(
                        onClick = { showClearDataDialog = true },
                        enabled = !isSaving && allCards.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_local_data_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("清空本機所有票券資料")
                        }
                    }

                    Text(
                        text = "拾券 v${BuildConfig.VERSION_NAME} · 純本機 SQLite 離線儲存 ＋ 裝置端 ML Kit 辨識",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        ExportBackupDialog(
            cardCount = allCards.size,
            onDismiss = { showExportDialog = false },
            onConfirmExport = { passphrase ->
                showExportDialog = false
                onRequestExportBackup(passphrase)
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("隱私權與本機安全說明") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. 100% 離線本機儲存\n「拾券」不會要求登入帳號，也不使用任何雲端資料庫。所有商品卡卡號、條碼、PIN 密碼、消費與分享紀錄皆僅儲存於您手機的本機 Room SQLite 資料庫中。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "2. 無網路權限，零資料外流\n本 App 連 Android INTERNET（網路）權限都未申請，無論是開發者、第三方或伺服器皆不可能存取或讀取您的任何票券。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "3. 裝置端相片與條碼辨識\n相機掃描與多選截圖匯入皆透過 Android 系統零權限相片選擇器（Photo Picker）與本機 ML Kit 離線完成，不會讀取您未選取的相簿內容。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "4. 換機加密備份\n移除 App 或更換手機前，建議於本頁匯出備份檔並開啟 AES-256 密碼加密，即可安全保存於自己的 Google 雲端硬碟或電腦中，隨時還原。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showPrivacyDialog = false }) {
                    Text("我知道了")
                }
            }
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text("確定要清空所有本機票券？") },
            text = {
                Text(
                    text = "此操作無法復原！將會永久刪除這支手機內的所有商品卡、兌換券、消費扣抵紀錄與分享存證。\n\n建議先使用「匯出本機備份檔」保留備份後再執行清空。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDataDialog = false
                        onClearAllLocalData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_clear_local_data_button")
                ) {
                    Text("確認清空全部資料")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun ExportBackupDialog(
    cardCount: Int,
    onDismiss: () -> Unit,
    onConfirmExport: (passphrase: String?) -> Unit
) {
    var enableEncryption by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("匯出本機票券備份") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "將匯出目前本機全部 $cardCount 張票券、消費紀錄與分享存證為 JSON 檔案，方便換機或定期備份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "使用 AES-256 密碼加密",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "推薦開啟：存入雲端硬碟或電腦也不怕卡號外洩",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enableEncryption,
                        onCheckedChange = {
                            enableEncryption = it
                            errorText = null
                        },
                        modifier = Modifier.testTag("export_encrypt_switch")
                    )
                }

                if (enableEncryption) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = {
                            passphrase = it
                            if (errorText != null) errorText = null
                        },
                        label = { Text("設定備份解密密碼（至少 ${VaultCrypto.MIN_PASSPHRASE_LENGTH} 字元）") },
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
                            .testTag("export_passphrase_input")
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
                    if (enableEncryption) {
                        val trimmed = passphrase.trim()
                        if (trimmed.length < VaultCrypto.MIN_PASSPHRASE_LENGTH) {
                            errorText = "請輸入至少 ${VaultCrypto.MIN_PASSPHRASE_LENGTH} 個字元的備份密碼"
                            return@Button
                        }
                        onConfirmExport(trimmed)
                    } else {
                        onConfirmExport(null)
                    }
                },
                modifier = Modifier.testTag("confirm_export_backup_button")
            ) {
                Text("選擇儲存位置")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
