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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    showImportSheet: Boolean,
    onDismissImportSheet: () -> Unit,
    onOpenImportSheet: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onBrandSelected: (String?) -> Unit,
    onStatusFilterSelected: (WalletStatusFilter) -> Unit,
    onCardClick: (GiftCard) -> Unit,
    onTogglePin: (GiftCard) -> Unit,
    onLaunchCameraScan: () -> Unit,
    onLaunchScreenshotImport: () -> Unit,
    onLaunchSmsImport: () -> Unit,
    onLaunchManualAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCards = (cardsState as? UiState.Success)?.data ?: emptyList()
    val ownedBrandIds = remember(allCards) { allCards.map { it.brandId }.distinct() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp

        if (isWide) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = 104.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(span = { GridItemSpan(2) }) {
                    WalletHeaderSection(
                        summary = summary,
                        searchQuery = searchQuery,
                        selectedBrandId = selectedBrandId,
                        statusFilter = statusFilter,
                        ownedBrandIds = ownedBrandIds,
                        isProcessingImage = isProcessingImage,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onBrandSelected = onBrandSelected,
                        onStatusFilterSelected = onStatusFilterSelected,
                        onLaunchCameraScan = onLaunchCameraScan,
                        onLaunchScreenshotImport = onLaunchScreenshotImport,
                        onLaunchSmsImport = onLaunchSmsImport
                    )
                }

                when (cardsState) {
                    is UiState.Loading -> {
                        item(span = { GridItemSpan(2) }) { LoadingWalletBlock() }
                    }
                    is UiState.Error -> {
                        item(span = { GridItemSpan(2) }) { ErrorWalletBlock(cardsState.message) }
                    }
                    is UiState.Success -> {
                        if (filteredCards.isEmpty()) {
                            item(span = { GridItemSpan(2) }) {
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
                                VoucherWalletCard(
                                    card = card,
                                    onClick = { onCardClick(card) },
                                    onTogglePin = { onTogglePin(card) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    WalletHeaderSection(
                        summary = summary,
                        searchQuery = searchQuery,
                        selectedBrandId = selectedBrandId,
                        statusFilter = statusFilter,
                        ownedBrandIds = ownedBrandIds,
                        isProcessingImage = isProcessingImage,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onBrandSelected = onBrandSelected,
                        onStatusFilterSelected = onStatusFilterSelected,
                        onLaunchCameraScan = onLaunchCameraScan,
                        onLaunchScreenshotImport = onLaunchScreenshotImport,
                        onLaunchSmsImport = onLaunchSmsImport
                    )
                }

                when (cardsState) {
                    is UiState.Loading -> {
                        item { LoadingWalletBlock() }
                    }
                    is UiState.Error -> {
                        item { ErrorWalletBlock(cardsState.message) }
                    }
                    is UiState.Success -> {
                        if (filteredCards.isEmpty()) {
                            item {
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
                                VoucherWalletCard(
                                    card = card,
                                    onClick = { onCardClick(card) },
                                    onTogglePin = { onTogglePin(card) }
                                )
                            }
                        }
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
    onSearchQueryChanged: (String) -> Unit,
    onBrandSelected: (String?) -> Unit,
    onStatusFilterSelected: (WalletStatusFilter) -> Unit,
    onLaunchCameraScan: () -> Unit,
    onLaunchScreenshotImport: () -> Unit,
    onLaunchSmsImport: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Sleek Matte Obsidian Balance Card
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
                        Column {
                            Text(
                                text = "可用票券總餘額",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF94A3B8)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = VoucherTextParser.formatCurrency(summary.totalActiveBalance),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                modifier = Modifier.testTag("total_balance_text")
                            )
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

                    Spacer(modifier = Modifier.height(18.dp))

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
                            label = "截圖辨識",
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
                        text = "正在辨識截圖中的條碼與票券資訊...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Crisp Rose Expiring Alert Banner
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
            placeholder = { Text("搜尋品牌、商品卡名稱或序號") },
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

@Composable
private fun VoucherWalletCard(
    card: GiftCard,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val brand = card.brand
    val daysLeft = card.daysUntilExpiry()
    val isDepleted = card.cardStatus != CardStatus.ACTIVE
    val progress = if (card.initialBalance > 0L) {
        (card.remainingBalance.toFloat() / card.initialBalance.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("gift_card_item_${card.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDepleted) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDepleted) 0.dp else 1.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (card.pinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline
        )
    ) {
        Column {
            // Subtle refined 4dp merchant signature top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            ) {
                Box(Modifier.weight(0.65f).fillMaxHeight().background(brand.primaryColor))
                Box(Modifier.weight(0.35f).fillMaxHeight().background(brand.secondaryColor))
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = brand.primaryColor.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(brand.primaryColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = brand.shortBadge,
                                style = MaterialTheme.typography.labelMedium,
                                color = brand.primaryColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = card.platformOption.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    if (card.hasSecondaryBarcode) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "雙條碼",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pin_card_${card.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (card.pinned) "取消釘選" else "釘選票券",
                            tint = if (card.pinned) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.maskedCardNumber(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isDepleted) card.cardStatus.label else "剩餘餘額",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = VoucherTextParser.formatCurrency(card.remainingBalance),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isDepleted) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (card.initialBalance > 0L) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (isDepleted) MaterialTheme.colorScheme.outline else brand.primaryColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val (expiryText, expiryColor) = when {
                        daysLeft == null -> "無使用期限" to MaterialTheme.colorScheme.onSurfaceVariant
                        daysLeft < 0L -> "已過期 ${-daysLeft} 天" to MaterialTheme.colorScheme.error
                        daysLeft == 0L -> "今天到期" to MaterialTheme.colorScheme.error
                        daysLeft <= 30L -> "剩 $daysLeft 天到期" to MaterialTheme.colorScheme.error
                        else -> "效期 ${VoucherTextParser.formatDate(card.expiresAtMillis)}" to MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = expiryColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = expiryText,
                            style = MaterialTheme.typography.labelMedium,
                            color = expiryColor,
                            fontWeight = if (daysLeft != null && daysLeft <= 30L) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = "出示結帳條碼",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "出示條碼",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportHubSheetContent(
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
            text = "選擇最適合的方式，將超商商品卡、即享券或購物平台禮券收入拾券。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(6.dp))

        ImportMethodRow(
            icon = Icons.Rounded.QrCodeScanner,
            title = "相機掃描條碼 / QR Code",
            subtitle = "對準實體商品卡、超商小白單或螢幕條碼即時辨識",
            testTag = "sheet_camera_scan",
            onClick = onCameraScan
        )
        ImportMethodRow(
            icon = Icons.Rounded.PhotoLibrary,
            title = "從相簿挑選截圖辨識",
            subtitle = "免相簿權限，自動讀取截圖中的條碼、商家、面額與到期日",
            testTag = "sheet_screenshot_import",
            onClick = onScreenshotImport
        )
        ImportMethodRow(
            icon = Icons.Rounded.Sms,
            title = "貼上簡訊 / momo / 蝦皮文字",
            subtitle = "自動擷取序號、驗證碼、面額、效期與即享券網址",
            testTag = "sheet_sms_import",
            onClick = onSmsImport
        )
        ImportMethodRow(
            icon = Icons.Rounded.Edit,
            title = "手動建立商品卡",
            subtitle = "自訂台灣商家品牌、面額與條碼格式",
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
                text = "正在同步票券資料...",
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
                text = "資料同步發生問題",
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
                text = if (hasAnyCards) "找不到符合條件的票券" else "尚未收納任何商品卡",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAnyCards) {
                    "試著調整品牌或狀態篩選，查看其他卡片。"
                } else {
                    "掃描 7-ELEVEN、全家商品卡條碼，或直接匯入截圖與簡訊序號。"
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
                            .testTag("empty_add_card_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("掃描 / 匯入")
                    }
                    FilledTonalButton(
                        onClick = onLaunchSmsImport,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_sms_import_button")
                    ) {
                        Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("貼上簡訊")
                    }
                }
            }
        }
    }
}
