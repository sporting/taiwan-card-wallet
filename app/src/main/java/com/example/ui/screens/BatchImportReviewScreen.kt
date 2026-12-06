package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.VoucherType
import com.example.ui.theme.MonoFontFamily
import com.example.util.VoucherTextParser

/**
 * 批次匯入確認：列出多選截圖或文字解析出的票券草稿，逐張勾選後一次收納。
 * 由 MainActivity 的 ROUTE_BATCH_IMPORT 呼叫，草稿來源為 walletViewModel 的 batchDrafts；
 * 返回時 MainActivity 會清空 batchDrafts，儲存時呼叫 walletViewModel.saveBatchCards。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchImportReviewScreen(
    initialDrafts: List<ParsedVoucherDraft>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveSelected: (List<ParsedVoucherDraft>) -> Unit
) {
    var selectedIndices by remember(initialDrafts) {
        mutableStateOf(initialDrafts.indices.toSet())
    }
    val selectedDrafts = initialDrafts.filterIndexed { index, _ -> index in selectedIndices }
    val allSelected = initialDrafts.isNotEmpty() && selectedIndices.size == initialDrafts.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("批次匯入確認") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("batch_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (initialDrafts.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                selectedIndices = if (allSelected) {
                                    emptySet()
                                } else {
                                    initialDrafts.indices.toSet()
                                }
                            },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("batch_toggle_all_button")
                        ) {
                            Text(if (allSelected) "取消全選" else "全選")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (initialDrafts.isNotEmpty()) {
                Surface(
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "已選 ${selectedDrafts.size} / ${initialDrafts.size} 張",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onSaveSelected(selectedDrafts) },
                            enabled = selectedDrafts.isNotEmpty() && !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("batch_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("正在儲存...")
                            } else {
                                Text("收納 ${selectedDrafts.size} 張票券", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (initialDrafts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "目前沒有待確認的票券",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "請先用截圖或文字匯入票券，解析出的草稿會在這裡讓你逐張確認。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onBack,
                        modifier = Modifier.testTag("batch_empty_back_button")
                    ) {
                        Text("返回")
                    }
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(initialDrafts, key = { index, _ -> index }) { index, draft ->
                DraftReviewCard(
                    draft = draft,
                    checked = index in selectedIndices,
                    enabled = !isSaving,
                    onCheckedChange = { checked ->
                        selectedIndices = if (checked) {
                            selectedIndices + index
                        } else {
                            selectedIndices - index
                        }
                    },
                    modifier = Modifier.testTag("batch_draft_item_$index")
                )
            }
        }
    }
}

@Composable
private fun DraftReviewCard(
    draft: ParsedVoucherDraft,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (checked) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = draft.title.ifBlank { "未命名票券" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = draft.voucherType.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (draft.secondaryBarcode.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "雙條碼",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = draft.brandName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${if (draft.voucherType == VoucherType.ITEM_COUNT) "數量" else "面額"}：${draftAmountText(draft)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (draft.cardNumber.isNotBlank()) {
                    Text(
                        text = "卡號：${maskDraftNumber(draft.cardNumber)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (draft.pinCode.isNotBlank()) {
                    Text(
                        text = "PIN 碼：已辨識",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    text = "使用期限：${VoucherTextParser.formatDate(draft.expiresAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "來源：${draft.sourcePlatform.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (draft.notes.isNotBlank()) {
                    Text(
                        text = draft.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun draftAmountText(draft: ParsedVoucherDraft): String =
    if (draft.voucherType == VoucherType.ITEM_COUNT) {
        "${draft.amount} ${draft.unitLabel.trim().ifBlank { "份" }}"
    } else {
        VoucherTextParser.formatCurrency(draft.amount)
    }

private fun maskDraftNumber(number: String): String =
    if (number.length > 8) {
        "${number.take(4)} •••• ${number.takeLast(4)}"
    } else {
        number
    }
