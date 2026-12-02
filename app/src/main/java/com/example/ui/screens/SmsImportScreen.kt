package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TaiwanBrandCatalog
import com.example.ui.theme.MonoFontFamily
import com.example.util.VoucherTextParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsImportScreen(
    initialSharedText: String?,
    onBack: () -> Unit,
    onContinueWithDraft: (ParsedVoucherDraft) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var rawText by remember { mutableStateOf(initialSharedText.orEmpty()) }

    LaunchedEffect(initialSharedText) {
        if (!initialSharedText.isNullOrBlank()) {
            rawText = initialSharedText
        }
    }

    val parsedDraft = remember(rawText) {
        if (rawText.isBlank()) null
        else VoucherTextParser.parseText(
            rawText = rawText,
            defaultPlatform = SourcePlatformOption.SMS
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("簡訊 / 平台文字智慧匯入") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("sms_import_back_button")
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "直接貼上 momo、蝦皮、LINE 禮物或宜睿即享券簡訊（支援 7-ELEVEN、全家、全聯、家樂福與民國／西元日期），App 會在手機本機自動擷取品牌、面額、序號與驗證碼。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            rawText = pasted
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("paste_clipboard_button")
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("從剪貼簿貼上")
                }

                if (rawText.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { rawText = "" },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "清除文字", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("清除")
                    }
                }
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it.take(1500) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sms_raw_text_input"),
                label = { Text("貼上完整簡訊或電子票券通知內容") },
                placeholder = {
                    Text("例如：【momo通知】您購買的 7-ELEVEN 雲端開心卡 500元，序號：71109283746510，密碼：8842，請於 2027/06/30 前使用。")
                },
                minLines = 5,
                maxLines = 9,
                shape = RoundedCornerShape(16.dp)
            )

            if (parsedDraft != null) {
                val brand = TaiwanBrandCatalog.byId(parsedDraft.brandId)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, brand.primaryColor.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "即時解析預覽",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = brand.primaryColor
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = brand.primaryColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = parsedDraft.sourcePlatform.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = brand.primaryColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        ParsedRow("辨識商家", parsedDraft.brandName)
                        ParsedRow("建議標題", parsedDraft.title)
                        ParsedRow(
                            "面額 / 金額",
                            if (parsedDraft.amount > 0L) VoucherTextParser.formatCurrency(parsedDraft.amount)
                            else "未偵測到（下一步可補充）"
                        )
                        ParsedRow(
                            "序號 / 條碼",
                            parsedDraft.cardNumber.ifBlank { "未偵測到（下一步可手動填入）" },
                            mono = true
                        )
                        if (parsedDraft.pinCode.isNotBlank()) {
                            ParsedRow("密碼 / PIN", parsedDraft.pinCode, mono = true)
                        }
                        ParsedRow("有效期限", VoucherTextParser.formatDate(parsedDraft.expiresAtMillis))
                        if (parsedDraft.sourceUrl.isNotBlank()) {
                            ParsedRow("票券網址", parsedDraft.sourceUrl, mono = true)
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val draftToUse = parsedDraft ?: ParsedVoucherDraft(
                        sourcePlatform = SourcePlatformOption.SMS
                    )
                    onContinueWithDraft(draftToUse)
                },
                enabled = rawText.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("confirm_sms_parse_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("帶入解析結果並儲存")
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ParsedRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
