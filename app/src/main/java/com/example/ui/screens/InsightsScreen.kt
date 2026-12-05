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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.CardStatus
import com.example.data.model.GiftCard
import com.example.data.model.TaiwanBrandCatalog
import com.example.data.model.UiState
import com.example.util.VoucherTextParser
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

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
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCards = (cardsState as? UiState.Success)?.data ?: emptyList()
    val activeCards = remember(allCards) { allCards.filter { it.cardStatus == CardStatus.ACTIVE } }
    val activeBalanceCards = remember(activeCards) { activeCards.filter { !it.isItemVoucher } }
    val activeItemVouchers = remember(activeCards) { activeCards.filter { it.isItemVoucher } }
    val totalBalance = remember(activeBalanceCards) { activeBalanceCards.sumOf { it.remainingBalance } }

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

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

    val currentUser = Firebase.auth.currentUser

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

        // Account, Privacy Policy & Google Play Compliance Card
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
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Google 帳號已登入",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = currentUser?.email ?: "雲端同步啟用中",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "已同步",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    OutlinedButton(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("privacy_policy_button")
                    ) {
                        Icon(Icons.Rounded.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("隱私權政策與資料安全說明")
                    }

                    OutlinedButton(
                        onClick = onSignOutClick,
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("登出 Google 帳號")
                    }

                    OutlinedButton(
                        onClick = { showDeleteAccountDialog = true },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_button"),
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
                            Text("永久刪除帳號與所有雲端資料")
                        }
                    }

                    Text(
                        text = "拾券 v${BuildConfig.VERSION_NAME} · 截圖與條碼辨識皆在裝置本機完成，不上傳原始相片",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("隱私權政策與資料安全") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. 帳號與資料隔離\n拾券僅使用您的 Google 帳號識別身分（UID 與電子郵件），您的所有商品卡、兌換券、消費紀錄與分享存證紀錄皆受雲端權限規則保護，僅您本人可存取。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "2. 本機辨識、不上傳相片\n相機掃描與相簿截圖匯入皆透過系統零權限相片選擇器（Photo Picker）與裝置本機 ML Kit 完成條碼與文字辨識，原始截圖不會上傳至任何伺服器。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "3. 不販售或分享個人資料\n本應用程式不含第三方廣告追蹤，也不會將您的票券序號或消費紀錄提供給第三方。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "4. 資料刪除權\n您可隨時於本頁面點擊「永久刪除帳號與所有雲端資料」，系統將立即清除您所有的商品卡、交易紀錄、分享存證紀錄並註銷登入帳號。",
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

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("確定要永久刪除帳號與資料？") },
            text = {
                Text(
                    text = "此操作無法復原！將會永久刪除您在「拾券」雲端儲存的所有商品卡、兌換券、消費扣抵紀錄與分享防糾紛存證，並移除登入帳號。\n\n若系統提示需近期重新驗證，請先登出再重新登入一次即可完成刪除。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("永久刪除全部資料")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
