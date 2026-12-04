package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.BarcodeFormatOption
import com.example.data.model.CardStatus
import com.example.data.model.CardTransaction
import com.example.data.model.GiftCard
import com.example.data.model.ShareChannel
import com.example.data.model.ShareLog
import com.example.data.model.ShareScope
import com.example.data.model.SourcePlatformOption
import com.example.data.model.TransactionType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GiftCardRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("請先使用 Google 帳號登入後再同步商品卡資料。")
    }

    private fun cardsCollection(userId: String) =
        db.collection("users").document(userId).collection("cards")

    fun observeCards(userId: String): Flow<List<GiftCard>> = flow {
        val currentUid = requireUserId()
        check(currentUid == userId) { "登入帳號狀態已變更，請重新整理。" }
        val path = "users/$userId/cards"
        emitAll(
            cardsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GiftCard::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String, cardId: String): Flow<List<CardTransaction>> = flow {
        val currentUid = requireUserId()
        check(currentUid == userId) { "登入帳號狀態已變更。" }
        require(cardId.isNotBlank()) { "卡片 ID 不可為空。" }
        val path = "users/$userId/cards/$cardId/transactions"
        emitAll(
            cardsCollection(userId)
                .document(cardId)
                .collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CardTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeShareLogs(userId: String, cardId: String): Flow<List<ShareLog>> = flow {
        val currentUid = requireUserId()
        check(currentUid == userId) { "登入帳號狀態已變更。" }
        require(cardId.isNotBlank()) { "卡片 ID 不可為空。" }
        val path = "users/$userId/cards/$cardId/share_logs"
        emitAll(
            cardsCollection(userId)
                .document(cardId)
                .collection("share_logs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ShareLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addCard(
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String = "",
        secondaryBarcodeFormat: BarcodeFormatOption = BarcodeFormatOption.CODE_128,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        notes: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards"
        return try {
            val uid = requireUserId()
            val cleanBrandId = brandId.trim().ifEmpty { "other" }.take(40)
            val cleanBrandName = brandName.trim().take(80)
            val cleanTitle = title.trim().take(120)
            val cleanCardNumber = cardNumber.trim().take(120)
            val cleanPin = pinCode.trim().take(60)
            val cleanSecondaryBarcode = secondaryBarcode.trim().take(120)
            val cleanUrl = sourceUrl.trim().take(500)
            val cleanNotes = notes.trim().take(500)

            require(cleanBrandName.isNotEmpty()) { "請輸入商家品牌名稱" }
            require(cleanTitle.isNotEmpty()) { "請輸入商品卡名稱" }
            require(cleanCardNumber.isNotEmpty()) { "請輸入條碼或序號" }

            val safeInitial = initialBalance.coerceIn(0L, 10_000_000L)
            val safeRemaining = remainingBalance.coerceIn(0L, 10_000_000L)
            val safeExpiry = expiresAtMillis.coerceIn(0L, 4_102_444_800_000L)
            val initialStatus = if (safeInitial > 0L && safeRemaining == 0L) {
                CardStatus.DEPLETED.code
            } else {
                CardStatus.ACTIVE.code
            }

            val docRef = cardsCollection(uid).document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "brandId" to cleanBrandId,
                "brandName" to cleanBrandName,
                "title" to cleanTitle,
                "cardNumber" to cleanCardNumber,
                "pinCode" to cleanPin,
                "barcodeFormat" to barcodeFormat.code,
                "secondaryBarcode" to cleanSecondaryBarcode,
                "secondaryBarcodeFormat" to secondaryBarcodeFormat.code,
                "initialBalance" to safeInitial,
                "remainingBalance" to safeRemaining,
                "sourcePlatform" to sourcePlatform.code,
                "sourceUrl" to cleanUrl,
                "expiresAtMillis" to safeExpiry,
                "status" to initialStatus,
                "pinned" to false,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCard(
        cardId: String,
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String = "",
        secondaryBarcodeFormat: BarcodeFormatOption = BarcodeFormatOption.CODE_128,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        status: CardStatus,
        pinned: Boolean,
        notes: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/$cardId"
        return try {
            val uid = requireUserId()
            require(cardId.isNotBlank()) { "卡片 ID 不可為空" }
            val cleanBrandId = brandId.trim().ifEmpty { "other" }.take(40)
            val cleanBrandName = brandName.trim().take(80)
            val cleanTitle = title.trim().take(120)
            val cleanCardNumber = cardNumber.trim().take(120)
            val cleanPin = pinCode.trim().take(60)
            val cleanSecondaryBarcode = secondaryBarcode.trim().take(120)
            val cleanUrl = sourceUrl.trim().take(500)
            val cleanNotes = notes.trim().take(500)

            require(cleanBrandName.isNotEmpty()) { "請輸入商家品牌名稱" }
            require(cleanTitle.isNotEmpty()) { "請輸入商品卡名稱" }
            require(cleanCardNumber.isNotEmpty()) { "請輸入條碼或序號" }

            val docRef = cardsCollection(uid).document(cardId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "brandId" to cleanBrandId,
                    "brandName" to cleanBrandName,
                    "title" to cleanTitle,
                    "cardNumber" to cleanCardNumber,
                    "pinCode" to cleanPin,
                    "barcodeFormat" to barcodeFormat.code,
                    "secondaryBarcode" to cleanSecondaryBarcode,
                    "secondaryBarcodeFormat" to secondaryBarcodeFormat.code,
                    "initialBalance" to initialBalance.coerceIn(0L, 10_000_000L),
                    "remainingBalance" to remainingBalance.coerceIn(0L, 10_000_000L),
                    "sourcePlatform" to sourcePlatform.code,
                    "sourceUrl" to cleanUrl,
                    "expiresAtMillis" to expiresAtMillis.coerceIn(0L, 4_102_444_800_000L),
                    "status" to status.code,
                    "pinned" to pinned,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordBalanceChange(
        card: GiftCard,
        type: TransactionType,
        amount: Long,
        note: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/${card.id}"
        return try {
            val uid = requireUserId()
            require(card.id.isNotBlank()) { "卡片 ID 不可為空" }
            val safeAmount = amount.coerceIn(0L, 10_000_000L)
            val newBalance = when (type) {
                TransactionType.SPEND -> (card.remainingBalance - safeAmount).coerceAtLeast(0L)
                TransactionType.TOP_UP -> (card.remainingBalance + safeAmount).coerceAtMost(10_000_000L)
                TransactionType.ADJUST -> safeAmount
            }
            val newStatus = when {
                newBalance == 0L && (card.initialBalance > 0L || type == TransactionType.SPEND) -> CardStatus.DEPLETED
                card.cardStatus == CardStatus.DEPLETED && newBalance > 0L -> CardStatus.ACTIVE
                else -> card.cardStatus
            }

            val cardRef = cardsCollection(uid).document(card.id)
            val txRef = cardRef.collection("transactions").document()
            docPath = cardRef.path

            val batch = db.batch()
            batch.update(
                cardRef,
                mapOf(
                    "remainingBalance" to newBalance,
                    "status" to newStatus.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "cardId" to card.id,
                    "type" to type.code,
                    "amount" to safeAmount,
                    "balanceAfter" to newBalance,
                    "note" to note.trim().take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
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
    ): Result<ShareLog> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/${card.id}/share_logs"
        return try {
            val uid = requireUserId()
            require(card.id.isNotBlank()) { "卡片 ID 不可為空" }
            val cleanRecipient = recipientName.trim().take(80)
            require(cleanRecipient.isNotEmpty()) { "請輸入接收人姓名或稱呼以留存紀錄" }

            val cleanContact = recipientContact.trim().take(100)
            val cleanNote = note.trim().take(200)
            val datePrefix = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val suffix = UUID.randomUUID().toString().replace("-", "").take(4).uppercase(Locale.US)
            val receiptCode = "SHR-$datePrefix-$suffix"
            val maskedNumber = card.maskedCardNumber().take(60)
            val safeBalance = card.remainingBalance.coerceIn(0L, 10_000_000L)

            val cardRef = cardsCollection(uid).document(card.id)
            val logRef = cardRef.collection("share_logs").document()
            docPath = logRef.path

            val batch = db.batch()
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "cardId" to card.id,
                    "cardTitle" to card.title.take(120),
                    "brandName" to card.brandName.take(80),
                    "receiptCode" to receiptCode,
                    "recipientName" to cleanRecipient,
                    "recipientContact" to cleanContact,
                    "channel" to channel.code,
                    "sharedScope" to scope.code,
                    "balanceAtShare" to safeBalance,
                    "includedPin" to includePin,
                    "cardNumberMasked" to maskedNumber,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (archiveAfterShare && card.cardStatus == CardStatus.ACTIVE) {
                batch.update(
                    cardRef,
                    mapOf(
                        "remainingBalance" to safeBalance,
                        "status" to CardStatus.ARCHIVED.code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            Result.success(
                ShareLog(
                    id = logRef.id,
                    userId = uid,
                    cardId = card.id,
                    cardTitle = card.title,
                    brandName = card.brandName,
                    receiptCode = receiptCode,
                    recipientName = cleanRecipient,
                    recipientContact = cleanContact,
                    channel = channel.code,
                    sharedScope = scope.code,
                    balanceAtShare = safeBalance,
                    includedPin = includePin,
                    cardNumberMasked = maskedNumber,
                    note = cleanNote
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePin(cardId: String, pinned: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/$cardId"
        return try {
            val uid = requireUserId()
            require(cardId.isNotBlank())
            val cardRef = cardsCollection(uid).document(cardId)
            docPath = cardRef.path
            cardRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStatus(cardId: String, remainingBalance: Long, status: CardStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/$cardId"
        return try {
            val uid = requireUserId()
            require(cardId.isNotBlank())
            val cardRef = cardsCollection(uid).document(cardId)
            docPath = cardRef.path
            cardRef.update(
                mapOf(
                    "remainingBalance" to remainingBalance.coerceIn(0L, 10_000_000L),
                    "status" to status.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCard(cardId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/$cardId"
        return try {
            val uid = requireUserId()
            require(cardId.isNotBlank())
            val cardRef = cardsCollection(uid).document(cardId)
            docPath = cardRef.path
            val txSnapshots = cardRef.collection("transactions").get().await()
            val shareSnapshots = cardRef.collection("share_logs").get().await()
            val batch = db.batch()
            txSnapshots.documents.forEach { batch.delete(it.reference) }
            shareSnapshots.documents.forEach { batch.delete(it.reference) }
            batch.delete(cardRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
