package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class ShareChannel(val code: String, val label: String) {
    LINE("LINE", "LINE"),
    SMS("SMS", "簡訊"),
    MESSENGER("MESSENGER", "Messenger"),
    EMAIL("EMAIL", "Email"),
    IN_PERSON("IN_PERSON", "當面出示"),
    OTHER("OTHER", "其他方式");

    companion object {
        fun fromCode(raw: String): ShareChannel =
            entries.firstOrNull { it.code == raw } ?: OTHER
    }
}

enum class ShareScope(val code: String, val label: String, val description: String) {
    FULL_TRANSFER("FULL_TRANSFER", "轉贈移交", "將卡片完整轉交給對方使用"),
    CO_USE("CO_USE", "共同使用", "與親友共享條碼餘額，各自扣抵"),
    LINK_ONLY("LINK_ONLY", "僅分享連結", "只傳送原電子票券網址");

    companion object {
        fun fromCode(raw: String): ShareScope =
            entries.firstOrNull { it.code == raw } ?: FULL_TRANSFER
    }
}

@Entity(tableName = "gift_cards")
data class GiftCard(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val brandId: String = "other",
    val brandName: String = "",
    val title: String = "",
    val cardNumber: String = "",
    val pinCode: String = "",
    val barcodeFormat: String = BarcodeFormatOption.CODE_128.code,
    val secondaryBarcode: String = "",
    val secondaryBarcodeFormat: String = BarcodeFormatOption.CODE_128.code,
    val voucherType: String = VoucherType.BALANCE.code,
    val unitLabel: String = "份",
    val initialBalance: Long = 0L,
    val remainingBalance: Long = 0L,
    val sourcePlatform: String = SourcePlatformOption.MANUAL.code,
    val sourceUrl: String = "",
    val expiresAtMillis: Long = 0L,
    val status: String = CardStatus.ACTIVE.code,
    val pinned: Boolean = false,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val cardStatus: CardStatus
        get() = CardStatus.fromCode(status)

    val typeOption: VoucherType
        get() = VoucherType.fromCode(voucherType)

    val isItemVoucher: Boolean
        get() = typeOption == VoucherType.ITEM_COUNT

    val displayUnit: String
        get() = unitLabel.trim().ifBlank { "份" }

    val formatOption: BarcodeFormatOption
        get() = BarcodeFormatOption.fromCode(barcodeFormat)

    val secondaryFormatOption: BarcodeFormatOption
        get() = BarcodeFormatOption.fromCode(secondaryBarcodeFormat)

    val hasSecondaryBarcode: Boolean
        get() = secondaryBarcode.isNotBlank()

    val platformOption: SourcePlatformOption
        get() = SourcePlatformOption.fromCode(sourcePlatform)

    val brand: TaiwanBrand
        get() = TaiwanBrandCatalog.byId(brandId)

    fun formattedRemaining(): String = formattedAmount(remainingBalance)

    fun formattedInitial(): String = formattedAmount(initialBalance)

    fun formattedAmount(amount: Long): String = if (isItemVoucher) {
        "$amount $displayUnit"
    } else {
        com.example.util.VoucherTextParser.formatCurrency(amount)
    }

    fun maskedCardNumber(): String = if (cardNumber.length > 8) {
        "${cardNumber.take(4)} •••• ${cardNumber.takeLast(4)}"
    } else {
        cardNumber
    }

    fun daysUntilExpiry(nowMillis: Long = System.currentTimeMillis()): Long? {
        if (expiresAtMillis <= 0L) return null
        val diff = expiresAtMillis - nowMillis
        return if (diff >= 0L) (diff + 86_399_999L) / 86_400_000L else diff / 86_400_000L
    }

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis > 0L && expiresAtMillis < nowMillis

    fun isExpiringSoon(withinDays: Long = 30L, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val days = daysUntilExpiry(nowMillis) ?: return false
        return days in 0..withinDays && cardStatus == CardStatus.ACTIVE
    }
}

@Entity(
    tableName = "card_transactions",
    foreignKeys = [
        ForeignKey(
            entity = GiftCard::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["cardId"])]
)
data class CardTransaction(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val actorName: String = "",
    val cardId: String = "",
    val type: String = TransactionType.SPEND.code,
    val amount: Long = 0L,
    val balanceAfter: Long = 0L,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val transactionType: TransactionType
        get() = TransactionType.fromCode(type)
}

@Entity(
    tableName = "share_logs",
    foreignKeys = [
        ForeignKey(
            entity = GiftCard::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["cardId"])]
)
data class ShareLog(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val cardId: String = "",
    val cardTitle: String = "",
    val brandName: String = "",
    val receiptCode: String = "",
    val recipientName: String = "",
    val recipientContact: String = "",
    val channel: String = ShareChannel.LINE.code,
    val sharedScope: String = ShareScope.FULL_TRANSFER.code,
    val balanceAtShare: Long = 0L,
    val includedPin: Boolean = false,
    val cardNumberMasked: String = "",
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val shareChannel: ShareChannel
        get() = ShareChannel.fromCode(channel)

    val shareScope: ShareScope
        get() = ShareScope.fromCode(sharedScope)
}

data class ParsedVoucherDraft(
    val brandId: String = "seven_eleven",
    val brandName: String = "7-ELEVEN",
    val title: String = "",
    val cardNumber: String = "",
    val pinCode: String = "",
    val barcodeFormat: BarcodeFormatOption = BarcodeFormatOption.CODE_128,
    val secondaryBarcode: String = "",
    val secondaryBarcodeFormat: BarcodeFormatOption = BarcodeFormatOption.CODE_128,
    val voucherType: VoucherType = VoucherType.BALANCE,
    val unitLabel: String = "份",
    val amount: Long = 0L,
    val sourcePlatform: SourcePlatformOption = SourcePlatformOption.MANUAL,
    val sourceUrl: String = "",
    val expiresAtMillis: Long = 0L,
    val notes: String = ""
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
