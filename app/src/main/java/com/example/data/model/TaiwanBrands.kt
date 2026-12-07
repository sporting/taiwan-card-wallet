package com.example.data.model

import androidx.compose.ui.graphics.Color

data class TaiwanBrand(
    val id: String,
    val displayName: String,
    val shortBadge: String,
    val category: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val accentColor: Color,
    val keywords: List<String>
)

enum class BarcodeFormatOption(val code: String, val label: String) {
    CODE_128("CODE_128", "Code 128 條碼（超商常用）"),
    QR_CODE("QR_CODE", "QR Code 二維碼"),
    EAN_13("EAN_13", "EAN-13 商品條碼"),
    CODE_39("CODE_39", "Code 39 條碼"),
    NONE("NONE", "僅顯示序號");

    companion object {
        fun fromCode(raw: String): BarcodeFormatOption =
            entries.firstOrNull { it.code == raw } ?: CODE_128
    }
}

enum class SourcePlatformOption(val code: String, val label: String) {
    MANUAL("manual", "手動輸入"),
    CAMERA_SCAN("camera_scan", "相機掃描"),
    SCREENSHOT("screenshot", "截圖匯入"),
    SMS("sms", "簡訊匯入"),
    MOMO("momo", "momo購物網"),
    SHOPEE("shopee", "蝦皮購物"),
    PCHOME("pchome", "PChome 24h"),
    LINE_GIFT("line_gift", "LINE 禮物"),
    EDENRED("edenred", "宜睿即享券"),
    OTHER("other", "其他平台");

    companion object {
        fun fromCode(raw: String): SourcePlatformOption =
            entries.firstOrNull { it.code == raw } ?: MANUAL
    }
}

enum class CardStatus(val code: String, val label: String) {
    ACTIVE("ACTIVE", "可使用"),
    DEPLETED("DEPLETED", "已用完"),
    ARCHIVED("ARCHIVED", "已封存");

    companion object {
        fun fromCode(raw: String): CardStatus =
            entries.firstOrNull { it.code == raw } ?: ACTIVE
    }
}

enum class TransactionType(val code: String, val label: String) {
    SPEND("SPEND", "消費扣抵"),
    TOP_UP("TOP_UP", "儲值加值"),
    ADJUST("ADJUST", "餘額校正");

    companion object {
        fun fromCode(raw: String): TransactionType =
            entries.firstOrNull { it.code == raw } ?: SPEND
    }
}

enum class VoucherType(val code: String, val label: String, val shortLabel: String) {
    BALANCE("BALANCE", "儲值金額卡 (NT$)", "儲值卡"),
    ITEM_COUNT("ITEM_COUNT", "物品兌換券 (顆/杯/份)", "兌換券");

    companion object {
        fun fromCode(raw: String): VoucherType =
            entries.firstOrNull { it.code == raw } ?: BALANCE
    }
}

object TaiwanBrandCatalog {
    val allBrands: List<TaiwanBrand> = listOf(
        TaiwanBrand(
            id = "seven_eleven",
            displayName = "7-ELEVEN",
            shortBadge = "7-11",
            category = "超商",
            primaryColor = Color(0xFF006B3E),
            secondaryColor = Color(0xFFF37021),
            accentColor = Color(0xFFE4002B),
            keywords = listOf("7-eleven", "7-11", "711", "統一超商", "統一超", "雲端開心卡", "開心卡", "openpoint", "city cafe")
        ),
        TaiwanBrand(
            id = "family_mart",
            displayName = "全家便利商店",
            shortBadge = "全家",
            category = "超商",
            primaryColor = Color(0xFF007CC3),
            secondaryColor = Color(0xFF00A651),
            accentColor = Color(0xFF4CC6F2),
            keywords = listOf("全家", "familymart", "family mart", "fami", "禮物卡", "let's cafe", "famice")
        ),
        TaiwanBrand(
            id = "hi_life",
            displayName = "萊爾富",
            shortBadge = "萊爾富",
            category = "超商",
            primaryColor = Color(0xFFC9242B),
            secondaryColor = Color(0xFFF08B23),
            accentColor = Color(0xFFF7C948),
            keywords = listOf("萊爾富", "hi-life", "hilife", "hi cafe")
        ),
        TaiwanBrand(
            id = "ok_mart",
            displayName = "OK超商",
            shortBadge = "OK",
            category = "超商",
            primaryColor = Color(0xFFB71C24),
            secondaryColor = Color(0xFFF27D16),
            accentColor = Color(0xFFFFC15E),
            keywords = listOf("ok超商", "okmart", "ok mart", "來來超商")
        ),
        TaiwanBrand(
            id = "px_mart",
            displayName = "全聯福利中心",
            shortBadge = "全聯",
            category = "量販超市",
            primaryColor = Color(0xFF004B97),
            secondaryColor = Color(0xFF0099DC),
            accentColor = Color(0xFFE53935),
            keywords = listOf("全聯", "pxmart", "px mart", "px pay", "福利卡")
        ),
        TaiwanBrand(
            id = "carrefour",
            displayName = "萬家福",
            shortBadge = "萬家福",
            category = "量販超市",
            primaryColor = Color(0xFF0B4F9C),
            secondaryColor = Color(0xFFD91E2A),
            accentColor = Color(0xFF53A3E8),
            keywords = listOf("萬家福", "家樂福", "carrefour", "好禮即享券萬家福", "好禮即享券家樂福")
        ),
        TaiwanBrand(
            id = "starbucks",
            displayName = "星巴克",
            shortBadge = "星巴克",
            category = "咖啡餐飲",
            primaryColor = Color(0xFF006241),
            secondaryColor = Color(0xFF1E3932),
            accentColor = Color(0xFFCBB26A),
            keywords = listOf("星巴克", "starbucks", "星享", "隨行卡")
        ),
        TaiwanBrand(
            id = "mos_burger",
            displayName = "摩斯漢堡",
            shortBadge = "摩斯",
            category = "咖啡餐飲",
            primaryColor = Color(0xFF007A33),
            secondaryColor = Color(0xFFC8102E),
            accentColor = Color(0xFF8BC34A),
            keywords = listOf("摩斯", "mos", "mos burger")
        ),
        TaiwanBrand(
            id = "mcdonalds",
            displayName = "麥當勞",
            shortBadge = "麥當勞",
            category = "咖啡餐飲",
            primaryColor = Color(0xFFB71C1C),
            secondaryColor = Color(0xFFF4B400),
            accentColor = Color(0xFFFFD54F),
            keywords = listOf("麥當勞", "mcdonald", "點點卡")
        ),
        TaiwanBrand(
            id = "sogo",
            displayName = "遠東 SOGO",
            shortBadge = "SOGO",
            category = "百貨藥妝",
            primaryColor = Color(0xFF7D1935),
            secondaryColor = Color(0xFFB38B59),
            accentColor = Color(0xFFE4C9A1),
            keywords = listOf("sogo", "遠東sogo", "遠東百貨", "遠百", "太平洋sogo")
        ),
        TaiwanBrand(
            id = "skm",
            displayName = "新光三越",
            shortBadge = "新光三越",
            category = "百貨藥妝",
            primaryColor = Color(0xFFC0222E),
            secondaryColor = Color(0xFF3E3A39),
            accentColor = Color(0xFFE3A857),
            keywords = listOf("新光三越", "skm", "skmpay")
        ),
        TaiwanBrand(
            id = "watsons",
            displayName = "屈臣氏",
            shortBadge = "屈臣氏",
            category = "百貨藥妝",
            primaryColor = Color(0xFF008F88),
            secondaryColor = Color(0xFF005C57),
            accentColor = Color(0xFF66D1C9),
            keywords = listOf("屈臣氏", "watsons")
        ),
        TaiwanBrand(
            id = "cosmed",
            displayName = "康是美",
            shortBadge = "康是美",
            category = "百貨藥妝",
            primaryColor = Color(0xFFE35325),
            secondaryColor = Color(0xFFB83610),
            accentColor = Color(0xFFFFB296),
            keywords = listOf("康是美", "cosmed")
        ),
        TaiwanBrand(
            id = "rt_mart",
            displayName = "大潤發",
            shortBadge = "大潤發",
            category = "量販超市",
            primaryColor = Color(0xFFC62026),
            secondaryColor = Color(0xFFE88D14),
            accentColor = Color(0xFFFFC266),
            keywords = listOf("大潤發", "rt-mart", "rtmart")
        ),
        TaiwanBrand(
            id = "other",
            displayName = "其他商家",
            shortBadge = "商品卡",
            category = "其他",
            primaryColor = Color(0xFF0E5A4C),
            secondaryColor = Color(0xFF284B45),
            accentColor = Color(0xFFE8A43C),
            keywords = emptyList()
        )
    )

    fun byId(brandId: String): TaiwanBrand =
        allBrands.firstOrNull { it.id == brandId } ?: allBrands.last()

    fun detectBrand(text: String): TaiwanBrand? {
        val lower = text.lowercase()
        return allBrands.firstOrNull { brand ->
            brand.keywords.any { keyword -> lower.contains(keyword) }
        }
    }
}
