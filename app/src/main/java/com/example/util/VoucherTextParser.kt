package com.example.util

import com.example.data.model.BarcodeFormatOption
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TaiwanBrandCatalog
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object VoucherTextParser {

    private val urlRegex = Regex("""https?://[^\s\u4e00-\u9fff]+""", RegexOption.IGNORE_CASE)

    private val amountPatterns = listOf(
        Regex("""(?:面額|金額|價值|餘額|NT\$?|TWD)\s*[:：]?\s*\$?\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{2,6})\s*元?""", RegexOption.IGNORE_CASE),
        Regex("""\$\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{2,6})"""),
        Regex("""([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{2,6})\s*元""")
    )

    private val labeledCodeRegex = Regex(
        """(?:卡號|序號|兌換碼|兌換序號|票券碼|券號|條碼|禮券號碼|憑證號碼|商品卡號|Card\s*No\.?|Code)\s*[:：#]?\s*([A-Za-z0-9\-]{6,32})""",
        RegexOption.IGNORE_CASE
    )

    private val labeledPinRegex = Regex(
        """(?:密碼|驗證碼|核銷碼|檢核碼|安全碼|提貨密碼|PIN(?:\s*Code)?)\s*[:：#]?\s*([A-Za-z0-9]{3,16})""",
        RegexOption.IGNORE_CASE
    )

    // Matches 2026/12/31, 2026-12-31, 2026.12.31, 2026年12月31日
    private val gregorianDateRegex = Regex(
        """(20[2-9][0-9])\s*[/\-\.年]\s*(0?[1-9]|1[0-2])\s*[/\-\.月]\s*(0?[1-9]|[12][0-9]|3[01])\s*日?"""
    )

    // Matches ROC calendar dates like 115/12/31 or 民國116年06月30日
    private val rocDateRegex = Regex(
        """(?:民國)?\s*(1[1-3][0-9])\s*[/\-\.年]\s*(0?[1-9]|1[0-2])\s*[/\-\.月]\s*(0?[1-9]|[12][0-9]|3[01])\s*日?"""
    )

    // Fallback standalone code (e.g., 12-24 digits or uppercase alphanumeric voucher code)
    private val fallbackCodeRegex = Regex("""\b([0-9]{10,24}|[A-Z0-9]{4}-[A-Z0-9]{4}(?:-[A-Z0-9]{4}){1,3}|[A-Z]{2,4}[0-9]{8,16})\b""")

    fun parseText(
        rawText: String,
        defaultPlatform: SourcePlatformOption = SourcePlatformOption.SMS,
        detectedBarcode: String? = null,
        detectedFormat: BarcodeFormatOption? = null,
        detectedSecondaryBarcode: String? = null,
        detectedSecondaryFormat: BarcodeFormatOption? = null
    ): ParsedVoucherDraft {
        val text = rawText.trim()
        val brand = TaiwanBrandCatalog.detectBrand(text) ?: TaiwanBrandCatalog.byId("other")
        val platform = detectSourcePlatform(text, defaultPlatform)
        val url = urlRegex.find(text)?.value?.trimEnd(')', ']', '。', ',', '，') ?: ""
        val textWithoutUrls = urlRegex.replace(text, " ")

        val amount = extractAmount(textWithoutUrls)
        val pin = labeledPinRegex.find(textWithoutUrls)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val cardNumber = detectedBarcode?.takeIf { it.isNotBlank() }
            ?: labeledCodeRegex.find(textWithoutUrls)?.groupValues?.getOrNull(1)?.trim()
            ?: fallbackCodeRegex.find(textWithoutUrls)?.groupValues?.getOrNull(1)?.trim()
            ?: ""

        val secondaryCode = detectedSecondaryBarcode
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != cardNumber }
            .orEmpty()
        val expiresAtMillis = extractExpiryMillis(textWithoutUrls)
        val format = detectedFormat ?: guessBarcodeFormat(cardNumber, url)
        val secondaryFormat = detectedSecondaryFormat
            ?: if (secondaryCode.isNotBlank()) guessBarcodeFormat(secondaryCode, "") else BarcodeFormatOption.CODE_128

        val suggestedTitle = buildString {
            append(brand.displayName)
            when {
                text.contains("雲端開心卡") -> append(" 雲端開心卡")
                text.contains("開心卡") -> append(" 開心卡")
                text.contains("禮物卡") -> append(" 禮物卡")
                text.contains("即享券") -> append(" 即享券")
                text.contains("咖啡") || text.contains("美式") || text.contains("拿鐵") -> append(" 咖啡兌換券")
                else -> append(" 商品卡")
            }
            if (amount > 0L) {
                append(" $$amount")
            }
        }

        val cleanNotes = if (text.isNotEmpty()) text.take(400) else ""

        return ParsedVoucherDraft(
            brandId = brand.id,
            brandName = brand.displayName,
            title = suggestedTitle.take(120),
            cardNumber = cardNumber.take(120),
            pinCode = pin.take(60),
            barcodeFormat = format,
            secondaryBarcode = secondaryCode.take(120),
            secondaryBarcodeFormat = secondaryFormat,
            amount = amount,
            sourcePlatform = platform,
            sourceUrl = url.take(500),
            expiresAtMillis = expiresAtMillis,
            notes = cleanNotes
        )
    }

    private fun detectSourcePlatform(
        text: String,
        fallback: SourcePlatformOption
    ): SourcePlatformOption {
        val lower = text.lowercase()
        return when {
            lower.contains("momo") || lower.contains("富邦媒") -> SourcePlatformOption.MOMO
            lower.contains("蝦皮") || lower.contains("shopee") -> SourcePlatformOption.SHOPEE
            lower.contains("pchome") -> SourcePlatformOption.PCHOME
            lower.contains("line 禮物") || lower.contains("line禮物") || lower.contains("line gift") -> SourcePlatformOption.LINE_GIFT
            lower.contains("edenred") || lower.contains("宜睿") || lower.contains("ticketxpress") || lower.contains("即享券") -> SourcePlatformOption.EDENRED
            else -> fallback
        }
    }

    private fun extractAmount(text: String): Long {
        for (regex in amountPatterns) {
            val match = regex.find(text)
            if (match != null) {
                val digits = match.groupValues[1].replace(",", "")
                val parsed = digits.toLongOrNull()
                if (parsed != null && parsed in 1L..500_000L) {
                    return parsed
                }
            }
        }
        return 0L
    }

    private fun extractExpiryMillis(text: String): Long {
        gregorianDateRegex.find(text)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return@let
            val month = m.groupValues[2].toIntOrNull() ?: return@let
            val day = m.groupValues[3].toIntOrNull() ?: return@let
            return toEndOfDayMillis(year, month, day)
        }
        rocDateRegex.find(text)?.let { m ->
            val rocYear = m.groupValues[1].toIntOrNull() ?: return@let
            val month = m.groupValues[2].toIntOrNull() ?: return@let
            val day = m.groupValues[3].toIntOrNull() ?: return@let
            return toEndOfDayMillis(rocYear + 1911, month, day)
        }
        return 0L
    }

    private fun toEndOfDayMillis(year: Int, month: Int, day: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis.coerceIn(0L, 4_102_444_800_000L)
    }

    private fun guessBarcodeFormat(code: String, url: String): BarcodeFormatOption {
        if (code.isBlank()) {
            return if (url.isNotBlank()) BarcodeFormatOption.QR_CODE else BarcodeFormatOption.CODE_128
        }
        return when {
            code.startsWith("http", ignoreCase = true) || code.length > 36 -> BarcodeFormatOption.QR_CODE
            code.length == 13 && code.all { it.isDigit() } -> BarcodeFormatOption.EAN_13
            else -> BarcodeFormatOption.CODE_128
        }
    }

    fun formatCurrency(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US)
        return "NT$ ${formatter.format(amount)}"
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "無使用期限"
        val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.TAIWAN)
        return sdf.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.TAIWAN)
        return sdf.format(Date(millis))
    }
}
