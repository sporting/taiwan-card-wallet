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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CardStatus
import com.example.data.model.GiftCard
import com.example.data.model.TaiwanBrandCatalog
import com.example.data.model.UiState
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
    onCardClick: (GiftCard) -> Unit,
    modifier: Modifier = Modifier
) {
    val allCards = (cardsState as? UiState.Success)?.data ?: emptyList()
    val activeCards = remember(allCards) { allCards.filter { it.cardStatus == CardStatus.ACTIVE } }
    val activeBalanceCards = remember(activeCards) { activeCards.filter { !it.isItemVoucher } }
    val activeItemVouchers = remember(activeCards) { activeCards.filter { it.isItemVoucher } }
    val totalBalance = remember(activeBalanceCards) { activeBalanceCards.sumOf { it.remainingBalance } }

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
    }
}
