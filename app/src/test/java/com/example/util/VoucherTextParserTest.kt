package com.example.util

import com.example.data.model.SourcePlatformOption
import com.example.data.model.VoucherType
import org.junit.Assert.assertEquals
import org.junit.Test

class VoucherTextParserTest {

    @Test
    fun `parses PayEasy 7-ELEVEN 50 yuan commodity card accurately despite status bar noise`() {
        val ocrText = """
            23:31 5G 82%
            PayEasy 企業福利網
            7-ELEVEN 虛擬商品卡 50元
            7100018400550392
            ESDT69QI
            可用餘額：NT$50
            客服專線 02-2345-6789
        """.trimIndent()

        val draft = VoucherTextParser.parseText(
            rawText = ocrText,
            defaultPlatform = SourcePlatformOption.SCREENSHOT,
            detectedBarcode = "7100018400550392",
            detectedSecondaryBarcode = "ESDT69QI"
        )

        assertEquals("seven_eleven", draft.brandId)
        assertEquals(VoucherType.BALANCE, draft.voucherType)
        assertEquals(50L, draft.amount)
    }

    @Test
    fun `ignores fine print threshold and picks actual card balance`() {
        val ocrText = """
            全家便利商店 禮物卡
            單筆消費滿1000元享回饋，原價200元
            目前餘額：NT$ 150
            有效期限 2027/06/30
        """.trimIndent()

        val draft = VoucherTextParser.parseText(rawText = ocrText)

        assertEquals("family_mart", draft.brandId)
        assertEquals(VoucherType.BALANCE, draft.voucherType)
        assertEquals(150L, draft.amount)
    }

    @Test
    fun `detects 7-ELEVEN tea egg item voucher with Chinese count`() {
        val ocrText = """
            7-ELEVEN 統一超商
            茶葉蛋兌換券 乙顆
            原價10元
            憑條碼至門市兌換
        """.trimIndent()

        val draft = VoucherTextParser.parseText(rawText = ocrText)

        assertEquals("seven_eleven", draft.brandId)
        assertEquals(VoucherType.ITEM_COUNT, draft.voucherType)
        assertEquals("顆", draft.unitLabel)
        assertEquals(1L, draft.amount)
    }

    @Test
    fun `detects FamilyMart latte coffee multi-cup voucher`() {
        val ocrText = """
            全家 Let's Cafe
            大杯冰拿鐵 3杯
            剩餘可兌換 3杯
        """.trimIndent()

        val draft = VoucherTextParser.parseText(rawText = ocrText)

        assertEquals("family_mart", draft.brandId)
        assertEquals(VoucherType.ITEM_COUNT, draft.voucherType)
        assertEquals("杯", draft.unitLabel)
        assertEquals(3L, draft.amount)
    }

    @Test
    fun `parses Edenred 1000 yuan WanJiaFu voucher with comma`() {
        val ocrText = """
            Edenred 宜睿即享券
            萬家福 好禮即享券
            面額：NT$1,000
            核銷碼：8842
        """.trimIndent()

        val draft = VoucherTextParser.parseText(rawText = ocrText)

        assertEquals("carrefour", draft.brandId)
        assertEquals("萬家福", com.example.data.model.TaiwanBrandCatalog.byId(draft.brandId).displayName)
        assertEquals(VoucherType.BALANCE, draft.voucherType)
        assertEquals(1000L, draft.amount)
        assertEquals("8842", draft.pinCode)
    }

    @Test
    fun `maps legacy Carrefour voucher text to WanJiaFu brand`() {
        val ocrText = """
            Edenred 宜睿即享券
            家樂福 好禮即享券
            面額：NT$500
        """.trimIndent()

        val draft = VoucherTextParser.parseText(rawText = ocrText)

        assertEquals("carrefour", draft.brandId)
        assertEquals("萬家福", com.example.data.model.TaiwanBrandCatalog.byId(draft.brandId).displayName)
        assertEquals(VoucherType.BALANCE, draft.voucherType)
        assertEquals(500L, draft.amount)
    }
}
