package com.example.util

import com.example.data.model.BarcodeFormatOption
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TaiwanBrandCatalog
import com.example.data.model.VoucherType
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object VoucherTextParser {

    private val urlRegex = Regex("""https?://[^\s\u4e00-\u9fff]+""", RegexOption.IGNORE_CASE)

    // Noise patterns to strip before amount extraction so OCR clock/battery/phone/barcode/date numbers never pollute amounts
    private val timeNoiseRegex = Regex("""\b\d{1,2}\s*:\s*\d{2}(?:\s*:\s*\d{2})?\b""")
    private val percentNoiseRegex = Regex("""\b\d{1,3}\s*%""")
    private val phoneNoiseRegex = Regex("""\b(?:09\d{2}[-\s]?\d{3}[-\s]?\d{3}|0[2-8][-\s]?\d{3,4}[-\s]?\d{4}|0800[-\s]?\d{3}[-\s]?\d{3})\b""")
    private val longCodeNoiseRegex = Regex("""\b\d{8,}\b""")
    private val brandNumberNoiseRegex = Regex("""(?i)\b(?:7[-\s]?11|7[-\s]?eleven|24\s*h|5g|4g|lte)\b""")

    // Fine-print terms that introduce threshold / original-price / cap numbers rather than the card's actual balance
    private val finePrintExclusionRegex = Regex(
        """(?:消費滿|滿額|滿\s*\d|原價|建議售價|定價|最高折|折抵上限|上限|手續費|運費|單筆滿|每滿)""",
        RegexOption.IGNORE_CASE
    )

    // Tier 1: Remaining balance ("餘額：NT$50", "可用餘額 500元", "剩餘金額 $200")
    private val balanceLabelRegex = Regex(
        """(?:可用餘額|剩餘餘額|剩餘金額|目前餘額|餘額|尚餘)\s*[:：]?\s*(?:NT\$?|NTD|TWD)?\s*\$?\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,6})\s*元?""",
        RegexOption.IGNORE_CASE
    )

    // Tier 2: Face value ("面額：500元", "商品卡金額 NT$100", "票面價值 $1,000")
    private val faceValueLabelRegex = Regex(
        """(?:票面價值|票面金額|商品卡金額|面額|價值|金額)\s*[:：]?\s*(?:NT\$?|NTD|TWD)?\s*\$?\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,6})\s*元?""",
        RegexOption.IGNORE_CASE
    )

    // Tier 3: Voucher title + denomination ("統一超商50元商品卡", "7-ELEVEN 虛擬商品卡 100元", "萬家福即享券$500")
    private val titleDenominationRegex = Regex(
        """(?:商品卡|開心卡|禮物卡|即享券|禮券|抵用券|購物金|現金券)\s*(?:NT\$?|\$)?\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{2,6})\s*元?|(?:NT\$?|\$)?\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{2,6})\s*元\s*(?:虛擬)?(?:商品卡|開心卡|禮物卡|即享券|禮券|抵用券|購物金)""",
        RegexOption.IGNORE_CASE
    )

    // Tier 4: Explicit currency symbols ("NT$ 50", "NT$1,000", "$500", "50元")
    private val explicitCurrencyRegexes = listOf(
        Regex("""(?:NT\$?|NTD|TWD)\s*\$?\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,6})\s*元?""", RegexOption.IGNORE_CASE),
        Regex("""\$\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,6})"""),
        Regex("""([0-9]{1,3}(?:,[0-9]{3})+|[0-9]{2,6})\s*元""")
    )

    private val commonTaiwanDenominations = setOf(
        10L, 20L, 25L, 30L, 35L, 40L, 45L, 50L, 60L, 65L, 70L, 75L, 80L, 85L, 90L,
        100L, 120L, 150L, 200L, 250L, 300L, 350L, 400L, 500L, 600L, 800L,
        1000L, 1200L, 1500L, 2000L, 2500L, 3000L, 5000L, 10000L
    )

    // Item-count voucher detection (e.g., 茶葉蛋 1顆, 拿鐵 2杯, 霜淇淋 1支)
    private data class ItemVoucherHint(
        val keyword: String,
        val defaultUnit: String,
        val titleLabel: String
    )

    private val itemVoucherHints = listOf(
        ItemVoucherHint("茶葉蛋", "顆", "茶葉蛋兌換券"),
        ItemVoucherHint("所長茶葉蛋", "顆", "所長茶葉蛋兌換券"),
        ItemVoucherHint("溫泉蛋", "顆", "溫泉蛋兌換券"),
        ItemVoucherHint("霜淇淋", "支", "霜淇淋兌換券"),
        ItemVoucherHint("雪糕", "支", "雪糕兌換券"),
        ItemVoucherHint("熱狗", "支", "熱狗兌換券"),
        ItemVoucherHint("大亨堡", "份", "大亨堡兌換券"),
        ItemVoucherHint("拿鐵", "杯", "拿鐵咖啡兌換券"),
        ItemVoucherHint("美式", "杯", "美式咖啡兌換券"),
        ItemVoucherHint("卡布奇諾", "杯", "咖啡兌換券"),
        ItemVoucherHint("city cafe", "杯", "CITY CAFE 兌換券"),
        ItemVoucherHint("let's cafe", "杯", "Let's Café 兌換券"),
        ItemVoucherHint("咖啡", "杯", "咖啡兌換券"),
        ItemVoucherHint("珍珠奶茶", "杯", "珍奶兌換券"),
        ItemVoucherHint("奶茶", "杯", "奶茶兌換券"),
        ItemVoucherHint("思樂冰", "杯", "思樂冰兌換券"),
        ItemVoucherHint("酷繽沙", "杯", "酷繽沙兌換券"),
        ItemVoucherHint("御飯糰", "個", "御飯糰兌換券"),
        ItemVoucherHint("飯糰", "個", "飯糰兌換券"),
        ItemVoucherHint("三明治", "份", "三明治兌換券"),
        ItemVoucherHint("麵包", "個", "麵包兌換券"),
        ItemVoucherHint("包子", "顆", "包子兌換券"),
        ItemVoucherHint("豆漿", "瓶", "豆漿兌換券"),
        ItemVoucherHint("鮮乳", "瓶", "鮮乳兌換券"),
        ItemVoucherHint("礦泉水", "瓶", "礦泉水兌換券"),
        ItemVoucherHint("麥香", "瓶", "飲料兌換券"),
        ItemVoucherHint("蛋捲冰淇淋", "支", "蛋捲冰淇淋兌換券"),
        ItemVoucherHint("大麥克", "份", "大麥克兌換券"),
        ItemVoucherHint("薯條", "份", "薯條兌換券"),
        ItemVoucherHint("雞塊", "份", "雞塊兌換券"),
        ItemVoucherHint("漢堡", "份", "漢堡兌換券"),
        ItemVoucherHint("兌換券", "份", "商品兌換券"),
        ItemVoucherHint("兌換卷", "份", "商品兌換券")
    )

    private val balanceCardKeywords = listOf(
        "商品卡", "雲端開心卡", "開心卡", "禮物卡", "即享券", "購物金", "現金抵用", "儲值卡", "餘額"
    )

    private val itemQuantityRegex = Regex(
        """(?:數量|剩餘|可兌換|共|x|X|×)?\s*([1-9][0-9]?|[一乙二兩三四五六七八九十])\s*(顆|粒|杯|支|根|瓶|罐|份|個|包|盒|組|張)"""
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

        // Detect whether this is an item-count redemption voucher (e.g., 茶葉蛋 1顆, 拿鐵 2杯) vs NT$ stored-value card
        val itemDetection = detectItemVoucher(textWithoutUrls)
        val extractedBalance = extractAmount(textWithoutUrls, cardNumber, secondaryCode)

        val isBalanceCard = balanceCardKeywords.any { textWithoutUrls.contains(it, ignoreCase = true) }
        val isItemVoucher = itemDetection != null && !(isBalanceCard && extractedBalance > 0L)

        val voucherType = if (isItemVoucher) VoucherType.ITEM_COUNT else VoucherType.BALANCE
        val unitLabel = if (isItemVoucher) itemDetection!!.unit else "份"
        val resolvedAmount = if (isItemVoucher) {
            itemDetection!!.quantity.coerceAtLeast(1L)
        } else {
            extractedBalance
        }

        val suggestedTitle = buildString {
            append(brand.displayName)
            if (isItemVoucher && itemDetection != null) {
                append(" ${itemDetection.titleLabel}")
            } else {
                when {
                    text.contains("雲端開心卡") -> append(" 雲端開心卡")
                    text.contains("開心卡") -> append(" 開心卡")
                    text.contains("禮物卡") -> append(" 禮物卡")
                    text.contains("即享券") -> append(" 即享券")
                    else -> append(" 商品卡")
                }
                if (resolvedAmount > 0L) {
                    append(" $$resolvedAmount")
                }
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
            voucherType = voucherType,
            unitLabel = unitLabel,
            amount = resolvedAmount,
            sourcePlatform = platform,
            sourceUrl = url.take(500),
            expiresAtMillis = expiresAtMillis,
            notes = cleanNotes
        )
    }

    private data class ItemDetectionResult(
        val quantity: Long,
        val unit: String,
        val titleLabel: String
    )

    private fun detectItemVoucher(text: String): ItemDetectionResult? {
        val lower = text.lowercase()
        val matchedHint = itemVoucherHints.firstOrNull { hint ->
            lower.contains(hint.keyword.lowercase())
        } ?: return null

        // Look for explicit quantity + unit (e.g. "茶葉蛋乙顆", "大杯拿鐵 3杯", "x2顆")
        val qtyMatch = itemQuantityRegex.find(text)
        val parsedQty = qtyMatch?.groupValues?.getOrNull(1)?.let(::parseChineseOrArabicNumber) ?: 1L
        val matchedUnit = qtyMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }

        // Prefer domain-specific unit if generic "張" matched on a food/drink item like 茶葉蛋
        val finalUnit = when {
            matchedUnit == null -> matchedHint.defaultUnit
            matchedUnit == "張" && matchedHint.defaultUnit != "份" -> matchedHint.defaultUnit
            else -> matchedUnit
        }

        return ItemDetectionResult(
            quantity = parsedQty.coerceIn(1L, 999L),
            unit = finalUnit,
            titleLabel = matchedHint.titleLabel
        )
    }

    private fun parseChineseOrArabicNumber(token: String): Long? {
        token.toLongOrNull()?.let { return it }
        return when (token.trim()) {
            "一", "乙", "壹" -> 1L
            "二", "兩", "貳" -> 2L
            "三", "參" -> 3L
            "四", "肆" -> 4L
            "五", "伍" -> 5L
            "六", "陸" -> 6L
            "七", "柒" -> 7L
            "八", "捌" -> 8L
            "九", "玖" -> 9L
            "十", "拾" -> 10L
            else -> null
        }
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

    internal fun extractAmount(
        rawText: String,
        primaryBarcode: String = "",
        secondaryBarcode: String = ""
    ): Long {
        // Strip known noise (URLs, detected barcodes, dates, clock times, percentages, phone numbers, 7-11/24h/5G)
        var cleaned = urlRegex.replace(rawText, " ")
        if (primaryBarcode.isNotBlank()) cleaned = cleaned.replace(primaryBarcode, " ")
        if (secondaryBarcode.isNotBlank()) cleaned = cleaned.replace(secondaryBarcode, " ")
        cleaned = gregorianDateRegex.replace(cleaned, " ")
        cleaned = rocDateRegex.replace(cleaned, " ")
        cleaned = timeNoiseRegex.replace(cleaned, " ")
        cleaned = percentNoiseRegex.replace(cleaned, " ")
        cleaned = phoneNoiseRegex.replace(cleaned, " ")
        cleaned = brandNumberNoiseRegex.replace(cleaned, " ")
        cleaned = longCodeNoiseRegex.replace(cleaned, " ")

        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val nonFinePrintLines = lines.filterNot { finePrintExclusionRegex.containsMatchIn(it) }
        val cleanBlock = nonFinePrintLines.joinToString("\n")

        // Helper to parse valid NT$ candidates from regex matches
        fun firstValidMatch(source: String, regex: Regex): Long? {
            for (match in regex.findAll(source)) {
                val rawNum = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
                val value = rawNum.replace(",", "").toLongOrNull() ?: continue
                if (value in 1L..500_000L && value !in 2020L..2039L) {
                    return value
                }
            }
            return null
        }

        // Tier 1: Explicit remaining balance ("餘額：NT$50", "可用餘額 500元") — highest priority
        firstValidMatch(cleanBlock, balanceLabelRegex)?.let { return it }

        // Tier 2: Explicit face value ("面額：500元", "商品卡金額 NT$100")
        firstValidMatch(cleanBlock, faceValueLabelRegex)?.let { return it }

        // Tier 3: Title denomination ("統一超商50元商品卡", "即享券$500")
        firstValidMatch(cleanBlock, titleDenominationRegex)?.let { return it }

        // Tier 4: Explicit currency symbols ("NT$ 1,000", "$50", "100元") — prefer common Taiwan denominations
        val currencyCandidates = mutableListOf<Long>()
        for (regex in explicitCurrencyRegexes) {
            for (match in regex.findAll(cleanBlock)) {
                val rawNum = match.groupValues.getOrNull(1)?.replace(",", "") ?: continue
                val value = rawNum.toLongOrNull() ?: continue
                if (value in 1L..500_000L && value !in 2020L..2039L) {
                    currencyCandidates.add(value)
                }
            }
        }
        if (currencyCandidates.isNotEmpty()) {
            currencyCandidates.firstOrNull { it in commonTaiwanDenominations }?.let { return it }
            return currencyCandidates.first()
        }

        // Tier 5: Fallback to standard Taiwan denominations only if nothing matched above (avoids picking random OCR numbers)
        val standaloneRegex = Regex("""\b([0-9]{2,5})\b""")
        for (line in nonFinePrintLines) {
            for (match in standaloneRegex.findAll(line)) {
                val value = match.groupValues[1].toLongOrNull() ?: continue
                if (value in commonTaiwanDenominations) {
                    return value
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
