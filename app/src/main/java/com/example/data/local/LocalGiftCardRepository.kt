package com.example.data.local

import androidx.room.withTransaction
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.CardStatus
import com.example.data.model.CardTransaction
import com.example.data.model.GiftCard
import com.example.data.model.ParsedVoucherDraft
import com.example.data.model.ShareChannel
import com.example.data.model.ShareLog
import com.example.data.model.ShareScope
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TransactionType
import com.example.data.model.VoucherType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class BackupImportSummary(
    val cardCount: Int,
    val transactionCount: Int,
    val shareLogCount: Int
)

sealed interface ScreenScanSaveOutcome {
    data class Saved(val card: GiftCard) : ScreenScanSaveOutcome
    data class Duplicate(val existingCard: GiftCard) : ScreenScanSaveOutcome
}

class LocalGiftCardRepository(
    private val database: WalletDatabase,
    private val onDataChanged: () -> Unit = {}
) {
    private val dao: GiftCardDao = database.giftCardDao()
    private val secureRandom = SecureRandom()

    fun observeCards(): Flow<List<GiftCard>> = dao.observeAllCards()

    fun observeTransactions(cardId: String): Flow<List<CardTransaction>> =
        dao.observeTransactionsForCard(cardId)

    fun observeShareLogs(cardId: String): Flow<List<ShareLog>> =
        dao.observeShareLogsForCard(cardId)

    suspend fun saveScannedDraftIfNew(draft: ParsedVoucherDraft): Result<ScreenScanSaveOutcome> =
        runCatching {
            val cleanNumber = draft.cardNumber.trim()
            require(cleanNumber.isNotEmpty()) { "畫面上未偵測到條碼序號" }

            val existing = dao.findByCardNumberOnce(cleanNumber)
            if (existing != null) {
                return@runCatching ScreenScanSaveOutcome.Duplicate(existing)
            }

            val defaultAmt = if (draft.voucherType == VoucherType.ITEM_COUNT) 1L else 0L
            val amount = if (draft.amount > 0L) draft.amount else defaultAmt
            val brandName = draft.brandName.trim().ifBlank { "其他台灣商家" }
            val title = draft.title.trim().ifBlank { "$brandName 票券" }.take(100)
            val now = System.currentTimeMillis()
            val card = GiftCard(
                id = UUID.randomUUID().toString(),
                brandId = draft.brandId.ifBlank { "other" },
                brandName = brandName,
                title = title,
                cardNumber = cleanNumber.take(128),
                pinCode = draft.pinCode.trim().take(32),
                barcodeFormat = draft.barcodeFormat.code,
                secondaryBarcode = draft.secondaryBarcode.trim().take(128),
                secondaryBarcodeFormat = draft.secondaryBarcodeFormat.code,
                voucherType = draft.voucherType.code,
                unitLabel = draft.unitLabel.trim().ifBlank { "份" }.take(12),
                initialBalance = amount,
                remainingBalance = amount,
                sourcePlatform = draft.sourcePlatform.code,
                sourceUrl = draft.sourceUrl.trim().take(500),
                expiresAtMillis = draft.expiresAtMillis.coerceAtLeast(0L),
                status = CardStatus.ACTIVE.code,
                pinned = false,
                notes = draft.notes.trim().take(1000),
                createdAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsertCard(card)
            onDataChanged()
            ScreenScanSaveOutcome.Saved(card)
        }

    suspend fun addCard(
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String,
        secondaryBarcodeFormat: BarcodeFormatOption,
        voucherType: VoucherType,
        unitLabel: String,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        notes: String
    ): Result<String> = runCatching {
        val cleanTitle = title.trim().ifBlank { "${brandName.trim().ifBlank { "商品" }}票券" }
        val cleanNumber = cardNumber.trim()
        require(cleanNumber.isNotEmpty()) { "請輸入卡號或條碼序號" }

        val cleanInitial = initialBalance.coerceAtLeast(0L)
        val cleanRemaining = remainingBalance.coerceAtLeast(0L)
        val computedStatus = if (cleanRemaining == 0L && cleanInitial > 0L) {
            CardStatus.DEPLETED.code
        } else {
            CardStatus.ACTIVE.code
        }

        val now = System.currentTimeMillis()
        val card = GiftCard(
            id = UUID.randomUUID().toString(),
            brandId = brandId.ifBlank { "other" },
            brandName = brandName.trim().ifBlank { "其他台灣商家" },
            title = cleanTitle.take(100),
            cardNumber = cleanNumber.take(128),
            pinCode = pinCode.trim().take(32),
            barcodeFormat = barcodeFormat.code,
            secondaryBarcode = secondaryBarcode.trim().take(128),
            secondaryBarcodeFormat = secondaryBarcodeFormat.code,
            voucherType = voucherType.code,
            unitLabel = unitLabel.trim().ifBlank { "份" }.take(12),
            initialBalance = cleanInitial,
            remainingBalance = cleanRemaining,
            sourcePlatform = sourcePlatform.code,
            sourceUrl = sourceUrl.trim().take(500),
            expiresAtMillis = expiresAtMillis.coerceAtLeast(0L),
            status = computedStatus,
            pinned = false,
            notes = notes.trim().take(1000),
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertCard(card)
        onDataChanged()
        card.id
    }

    suspend fun addCardsBatch(drafts: List<ParsedVoucherDraft>): Result<Int> = runCatching {
        val validDrafts = drafts.filter { it.cardNumber.trim().isNotEmpty() }
        require(validDrafts.isNotEmpty()) { "沒有可儲存的有效票券（請確認條碼序號非空白）" }

        val now = System.currentTimeMillis()
        val cards = validDrafts.mapIndexed { idx, draft ->
            val defaultAmt = if (draft.voucherType == VoucherType.ITEM_COUNT) 1L else 0L
            val amount = if (draft.amount > 0L) draft.amount else defaultAmt
            val brandName = draft.brandName.trim().ifBlank { "其他台灣商家" }
            val title = draft.title.trim().ifBlank { "$brandName 票券" }.take(100)
            GiftCard(
                id = UUID.randomUUID().toString(),
                brandId = draft.brandId.ifBlank { "other" },
                brandName = brandName,
                title = title,
                cardNumber = draft.cardNumber.trim().take(128),
                pinCode = draft.pinCode.trim().take(32),
                barcodeFormat = draft.barcodeFormat.code,
                secondaryBarcode = draft.secondaryBarcode.trim().take(128),
                secondaryBarcodeFormat = draft.secondaryBarcodeFormat.code,
                voucherType = draft.voucherType.code,
                unitLabel = draft.unitLabel.trim().ifBlank { "份" }.take(12),
                initialBalance = amount,
                remainingBalance = amount,
                sourcePlatform = draft.sourcePlatform.code,
                sourceUrl = draft.sourceUrl.trim().take(500),
                expiresAtMillis = draft.expiresAtMillis.coerceAtLeast(0L),
                status = CardStatus.ACTIVE.code,
                pinned = false,
                notes = draft.notes.trim().take(1000),
                createdAtMillis = now + idx,
                updatedAtMillis = now + idx
            )
        }
        dao.upsertCards(cards)
        onDataChanged()
        cards.size
    }

    suspend fun updateCard(
        cardId: String,
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String,
        secondaryBarcodeFormat: BarcodeFormatOption,
        voucherType: VoucherType,
        unitLabel: String,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        status: CardStatus,
        pinned: Boolean,
        notes: String
    ): Result<Unit> = runCatching {
        val existing = dao.getCardByIdOnce(cardId)
            ?: throw IllegalStateException("找不到要更新的票券")
        val cleanNumber = cardNumber.trim()
        require(cleanNumber.isNotEmpty()) { "卡號或條碼序號不可為空" }

        val updated = existing.copy(
            brandId = brandId.ifBlank { "other" },
            brandName = brandName.trim().ifBlank { "其他台灣商家" },
            title = title.trim().ifBlank { existing.title }.take(100),
            cardNumber = cleanNumber.take(128),
            pinCode = pinCode.trim().take(32),
            barcodeFormat = barcodeFormat.code,
            secondaryBarcode = secondaryBarcode.trim().take(128),
            secondaryBarcodeFormat = secondaryBarcodeFormat.code,
            voucherType = voucherType.code,
            unitLabel = unitLabel.trim().ifBlank { "份" }.take(12),
            initialBalance = initialBalance.coerceAtLeast(0L),
            remainingBalance = remainingBalance.coerceAtLeast(0L),
            sourcePlatform = sourcePlatform.code,
            sourceUrl = sourceUrl.trim().take(500),
            expiresAtMillis = expiresAtMillis.coerceAtLeast(0L),
            status = status.code,
            pinned = pinned,
            notes = notes.trim().take(1000),
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertCard(updated)
        onDataChanged()
    }

    suspend fun recordBalanceChange(
        card: GiftCard,
        type: TransactionType,
        amount: Long,
        note: String
    ): Result<Unit> = runCatching {
        require(amount >= 0L) { "金額或數量不可為負數" }
        val newBalance = when (type) {
            TransactionType.SPEND -> (card.remainingBalance - amount).coerceAtLeast(0L)
            TransactionType.TOP_UP -> card.remainingBalance + amount
            TransactionType.ADJUST -> amount
        }
        val newStatus = when {
            newBalance == 0L -> CardStatus.DEPLETED.code
            card.cardStatus == CardStatus.DEPLETED && newBalance > 0L -> CardStatus.ACTIVE.code
            else -> card.status
        }
        val now = System.currentTimeMillis()
        val tx = CardTransaction(
            id = UUID.randomUUID().toString(),
            actorName = "本機裝置",
            cardId = card.id,
            type = type.code,
            amount = amount,
            balanceAfter = newBalance,
            note = note.trim().take(120),
            createdAtMillis = now
        )
        database.withTransaction {
            dao.updateBalanceAndStatus(
                cardId = card.id,
                remainingBalance = newBalance,
                status = newStatus,
                updatedAtMillis = now
            )
            dao.upsertTransaction(tx)
        }
        onDataChanged()
    }

    suspend fun recordShareLog(
        card: GiftCard,
        recipientName: String,
        recipientContact: String,
        channel: ShareChannel,
        scope: ShareScope,
        includePin: Boolean,
        archiveAfterShare: Boolean,
        note: String
    ): Result<ShareLog> = runCatching {
        val cleanRecipient = recipientName.trim()
        require(cleanRecipient.isNotEmpty()) { "請輸入接收人姓名或稱呼" }

        val now = System.currentTimeMillis()
        val log = ShareLog(
            id = UUID.randomUUID().toString(),
            cardId = card.id,
            cardTitle = card.title,
            brandName = card.brandName,
            receiptCode = generateReceiptCode(now),
            recipientName = cleanRecipient.take(80),
            recipientContact = recipientContact.trim().take(100),
            channel = channel.code,
            sharedScope = scope.code,
            balanceAtShare = card.remainingBalance,
            includedPin = includePin,
            cardNumberMasked = card.maskedCardNumber(),
            note = note.trim().take(200),
            createdAtMillis = now
        )

        database.withTransaction {
            dao.upsertShareLog(log)
            if (archiveAfterShare) {
                dao.updateBalanceAndStatus(
                    cardId = card.id,
                    remainingBalance = card.remainingBalance,
                    status = CardStatus.ARCHIVED.code,
                    updatedAtMillis = now
                )
            }
        }
        onDataChanged()
        log
    }

    suspend fun togglePin(cardId: String, pinned: Boolean): Result<Unit> = runCatching {
        dao.updatePinned(
            cardId = cardId,
            pinned = pinned,
            updatedAtMillis = System.currentTimeMillis()
        )
        onDataChanged()
    }

    suspend fun updateStatus(
        cardId: String,
        remainingBalance: Long,
        status: CardStatus
    ): Result<Unit> = runCatching {
        dao.updateBalanceAndStatus(
            cardId = cardId,
            remainingBalance = remainingBalance.coerceAtLeast(0L),
            status = status.code,
            updatedAtMillis = System.currentTimeMillis()
        )
        onDataChanged()
    }

    suspend fun deleteCard(cardId: String): Result<Unit> = runCatching {
        dao.deleteCardById(cardId)
        onDataChanged()
    }

    suspend fun exportBackupJson(passphrase: String? = null): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val payload = WalletBackupPayload(
                    exportedAtMillis = System.currentTimeMillis(),
                    cards = dao.getAllCardsOnce(),
                    transactions = dao.getAllTransactionsOnce(),
                    shareLogs = dao.getAllShareLogsOnce()
                )
                WalletBackupCodec.encodeBackup(payload, passphrase)
            }
        }

    suspend fun importBackupJson(
        rawJson: String,
        passphrase: String? = null,
        replaceExisting: Boolean = false
    ): Result<BackupImportSummary> = withContext(Dispatchers.Default) {
        runCatching {
            val payload = WalletBackupCodec.decodeBackup(rawJson, passphrase)
            database.withTransaction {
                if (replaceExisting) {
                    dao.deleteAllCards()
                }
                if (payload.cards.isNotEmpty()) {
                    dao.upsertCards(payload.cards)
                }
                if (payload.transactions.isNotEmpty()) {
                    dao.upsertTransactions(payload.transactions)
                }
                if (payload.shareLogs.isNotEmpty()) {
                    dao.upsertShareLogs(payload.shareLogs)
                }
            }
            onDataChanged()
            BackupImportSummary(
                cardCount = payload.cards.size,
                transactionCount = payload.transactions.size,
                shareLogCount = payload.shareLogs.size
            )
        }
    }

    suspend fun clearAllLocalData(): Result<Unit> = runCatching {
        dao.deleteAllCards()
        onDataChanged()
    }

    private fun generateReceiptCode(nowMillis: Long): String {
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = buildString(4) {
            repeat(4) { append(chars[secureRandom.nextInt(chars.length)]) }
        }
        return "SH-$dateStr-$suffix"
    }
}
