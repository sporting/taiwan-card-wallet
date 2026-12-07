package com.example.data.local

import com.example.data.model.BarcodeFormatOption
import com.example.data.model.CardStatus
import com.example.data.model.CardTransaction
import com.example.data.model.GiftCard
import com.example.data.model.ShareChannel
import com.example.data.model.ShareLog
import com.example.data.model.ShareScope
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TransactionType
import com.example.data.model.VoucherType
import com.example.security.VaultCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WalletBackupPayload(
    val exportedAtMillis: Long,
    val cards: List<GiftCard>,
    val transactions: List<CardTransaction>,
    val shareLogs: List<ShareLog>
)

/**
 * Serializes and deserializes local wallet backups to/from JSON with optional
 * AES-256-GCM + PBKDF2 passphrase encryption via [VaultCrypto].
 */
object WalletBackupCodec {
    private const val APP_ID = "shiquan"
    private const val FORMAT_VERSION = 1
    private const val BACKUP_AAD = "shiquan:backup:v1"

    fun isEncryptedBackup(rawJson: String): Boolean {
        val root = runCatching { JSONObject(rawJson.trim()) }.getOrNull() ?: return false
        return root.optBoolean("encrypted", false)
    }

    fun encodeBackup(
        payload: WalletBackupPayload,
        passphrase: String? = null
    ): String {
        val dataJson = JSONObject().apply {
            put("cards", JSONArray().apply {
                payload.cards.forEach { put(cardToJson(it)) }
            })
            put("transactions", JSONArray().apply {
                payload.transactions.forEach { put(txToJson(it)) }
            })
            put("shareLogs", JSONArray().apply {
                payload.shareLogs.forEach { put(shareLogToJson(it)) }
            })
        }

        val cleanPassphrase = passphrase?.trim().orEmpty()
        if (cleanPassphrase.isEmpty()) {
            return JSONObject().apply {
                put("app", APP_ID)
                put("formatVersion", FORMAT_VERSION)
                put("encrypted", false)
                put("exportedAtMillis", payload.exportedAtMillis)
                put("cards", dataJson.getJSONArray("cards"))
                put("transactions", dataJson.getJSONArray("transactions"))
                put("shareLogs", dataJson.getJSONArray("shareLogs"))
            }.toString(2)
        }

        val salt = VaultCrypto.generateSalt()
        val key = VaultCrypto.deriveKeyFromPassphrase(
            passphrase = cleanPassphrase,
            salt = salt,
            iterations = VaultCrypto.DEFAULT_PBKDF2_ITERATIONS
        )
        return try {
            val ciphertext = VaultCrypto.encryptField(
                plaintext = dataJson.toString(),
                key = key,
                aad = BACKUP_AAD
            )
            JSONObject().apply {
                put("app", APP_ID)
                put("formatVersion", FORMAT_VERSION)
                put("encrypted", true)
                put("exportedAtMillis", payload.exportedAtMillis)
                put("kdf", "PBKDF2_SHA256")
                put("iterations", VaultCrypto.DEFAULT_PBKDF2_ITERATIONS)
                put("salt", VaultCrypto.base64UrlEncode(salt))
                put("payload", ciphertext)
            }.toString(2)
        } finally {
            key.fill(0)
        }
    }

    fun decodeBackup(
        rawJson: String,
        passphrase: String? = null
    ): WalletBackupPayload {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "備份檔案內容為空" }

        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalArgumentException("備份檔案不是有效的 JSON 格式", e)
        }

        val appId = root.optString("app", "")
        require(appId.isEmpty() || appId == APP_ID) {
            "這不是「拾券」產生的備份檔案"
        }

        val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())
        val isEncrypted = root.optBoolean("encrypted", false)

        val contentRoot = if (!isEncrypted) {
            root
        } else {
            val cleanPassphrase = passphrase?.trim().orEmpty()
            require(cleanPassphrase.length >= VaultCrypto.MIN_PASSPHRASE_LENGTH) {
                "此備份檔已加密，請輸入至少 ${VaultCrypto.MIN_PASSPHRASE_LENGTH} 字元的備份密碼"
            }
            val saltStr = root.optString("salt", "")
            val iterations = root.optInt("iterations", VaultCrypto.DEFAULT_PBKDF2_ITERATIONS)
            val encryptedPayload = root.optString("payload", "")
            require(saltStr.isNotBlank() && encryptedPayload.isNotBlank()) {
                "加密備份檔資料不完整"
            }
            val salt = VaultCrypto.base64UrlDecode(saltStr)
            val key = VaultCrypto.deriveKeyFromPassphrase(
                passphrase = cleanPassphrase,
                salt = salt,
                iterations = iterations
            )
            val decryptedJsonStr = try {
                VaultCrypto.decryptField(
                    value = encryptedPayload,
                    key = key,
                    aad = BACKUP_AAD
                )
            } catch (e: Exception) {
                throw SecurityException("備份密碼不正確或檔案已損毀", e)
            } finally {
                key.fill(0)
            }
            JSONObject(decryptedJsonStr)
        }

        val cardsArray = contentRoot.optJSONArray("cards") ?: JSONArray()
        val cards = buildList(cardsArray.length()) {
            for (i in 0 until cardsArray.length()) {
                cardsArray.optJSONObject(i)?.let { add(jsonToCard(it)) }
            }
        }
        val validCardIds = cards.map { it.id }.toSet()

        val txArray = contentRoot.optJSONArray("transactions") ?: JSONArray()
        val transactions = buildList(txArray.length()) {
            for (i in 0 until txArray.length()) {
                txArray.optJSONObject(i)?.let { obj ->
                    val tx = jsonToTx(obj)
                    if (tx.cardId in validCardIds) add(tx)
                }
            }
        }

        val logArray = contentRoot.optJSONArray("shareLogs") ?: JSONArray()
        val shareLogs = buildList(logArray.length()) {
            for (i in 0 until logArray.length()) {
                logArray.optJSONObject(i)?.let { obj ->
                    val log = jsonToShareLog(obj)
                    if (log.cardId in validCardIds) add(log)
                }
            }
        }

        return WalletBackupPayload(
            exportedAtMillis = exportedAt,
            cards = cards,
            transactions = transactions,
            shareLogs = shareLogs
        )
    }

    private fun cardToJson(card: GiftCard): JSONObject = JSONObject().apply {
        put("id", card.id)
        put("brandId", card.brandId)
        put("brandName", card.brandName)
        put("title", card.title)
        put("cardNumber", card.cardNumber)
        put("pinCode", card.pinCode)
        put("barcodeFormat", card.barcodeFormat)
        put("secondaryBarcode", card.secondaryBarcode)
        put("secondaryBarcodeFormat", card.secondaryBarcodeFormat)
        put("voucherType", card.voucherType)
        put("unitLabel", card.unitLabel)
        put("initialBalance", card.initialBalance)
        put("remainingBalance", card.remainingBalance)
        put("sourcePlatform", card.sourcePlatform)
        put("sourceUrl", card.sourceUrl)
        put("expiresAtMillis", card.expiresAtMillis)
        put("status", card.status)
        put("pinned", card.pinned)
        put("notes", card.notes)
        put("createdAtMillis", card.createdAtMillis)
        put("updatedAtMillis", card.updatedAtMillis)
    }

    private fun jsonToCard(obj: JSONObject): GiftCard {
        val now = System.currentTimeMillis()
        val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
        val initBal = obj.optLong("initialBalance", 0L).coerceAtLeast(0L)
        val remBal = obj.optLong("remainingBalance", initBal).coerceAtLeast(0L)
        return GiftCard(
            id = id,
            brandId = obj.optString("brandId", "other").ifBlank { "other" },
            brandName = obj.optString("brandName", ""),
            title = obj.optString("title", "未命名票券"),
            cardNumber = obj.optString("cardNumber", ""),
            pinCode = obj.optString("pinCode", ""),
            barcodeFormat = BarcodeFormatOption.fromCode(obj.optString("barcodeFormat", "")).code,
            secondaryBarcode = obj.optString("secondaryBarcode", ""),
            secondaryBarcodeFormat = BarcodeFormatOption.fromCode(obj.optString("secondaryBarcodeFormat", "")).code,
            voucherType = VoucherType.fromCode(obj.optString("voucherType", "")).code,
            unitLabel = obj.optString("unitLabel", "份").ifBlank { "份" },
            initialBalance = initBal,
            remainingBalance = remBal,
            sourcePlatform = SourcePlatformOption.fromCode(obj.optString("sourcePlatform", "")).code,
            sourceUrl = obj.optString("sourceUrl", ""),
            expiresAtMillis = obj.optLong("expiresAtMillis", 0L).coerceAtLeast(0L),
            status = CardStatus.fromCode(obj.optString("status", "")).code,
            pinned = obj.optBoolean("pinned", false),
            notes = obj.optString("notes", ""),
            createdAtMillis = obj.optLong("createdAtMillis", now),
            updatedAtMillis = obj.optLong("updatedAtMillis", now)
        )
    }

    private fun txToJson(tx: CardTransaction): JSONObject = JSONObject().apply {
        put("id", tx.id)
        put("actorName", tx.actorName)
        put("cardId", tx.cardId)
        put("type", tx.type)
        put("amount", tx.amount)
        put("balanceAfter", tx.balanceAfter)
        put("note", tx.note)
        put("createdAtMillis", tx.createdAtMillis)
    }

    private fun jsonToTx(obj: JSONObject): CardTransaction = CardTransaction(
        id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
        actorName = obj.optString("actorName", ""),
        cardId = obj.optString("cardId", ""),
        type = TransactionType.fromCode(obj.optString("type", "")).code,
        amount = obj.optLong("amount", 0L).coerceAtLeast(0L),
        balanceAfter = obj.optLong("balanceAfter", 0L).coerceAtLeast(0L),
        note = obj.optString("note", ""),
        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
    )

    private fun shareLogToJson(log: ShareLog): JSONObject = JSONObject().apply {
        put("id", log.id)
        put("cardId", log.cardId)
        put("cardTitle", log.cardTitle)
        put("brandName", log.brandName)
        put("receiptCode", log.receiptCode)
        put("recipientName", log.recipientName)
        put("recipientContact", log.recipientContact)
        put("channel", log.channel)
        put("sharedScope", log.sharedScope)
        put("balanceAtShare", log.balanceAtShare)
        put("includedPin", log.includedPin)
        put("cardNumberMasked", log.cardNumberMasked)
        put("note", log.note)
        put("createdAtMillis", log.createdAtMillis)
    }

    private fun jsonToShareLog(obj: JSONObject): ShareLog = ShareLog(
        id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
        cardId = obj.optString("cardId", ""),
        cardTitle = obj.optString("cardTitle", ""),
        brandName = obj.optString("brandName", ""),
        receiptCode = obj.optString("receiptCode", ""),
        recipientName = obj.optString("recipientName", ""),
        recipientContact = obj.optString("recipientContact", ""),
        channel = ShareChannel.fromCode(obj.optString("channel", "")).code,
        sharedScope = ShareScope.fromCode(obj.optString("sharedScope", "")).code,
        balanceAtShare = obj.optLong("balanceAtShare", 0L).coerceAtLeast(0L),
        includedPin = obj.optBoolean("includedPin", false),
        cardNumberMasked = obj.optString("cardNumberMasked", ""),
        note = obj.optString("note", ""),
        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
    )
}
