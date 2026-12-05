package com.example.data.firestore

import android.content.Context
import com.example.R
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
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
                .limit(MAX_OBSERVED_CARDS)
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
                .limit(MAX_OBSERVED_SUBCOLLECTION_ITEMS)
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
                .limit(MAX_OBSERVED_SUBCOLLECTION_ITEMS)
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

    private fun buildCreateCardPayload(
        uid: String,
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
    ): Map<String, Any> {
        val cleanBrandId = brandId.trim().ifEmpty { "other" }.take(40)
        val cleanBrandName = brandName.trim().take(80)
        val cleanTitle = title.trim().take(120)
        val cleanCardNumber = cardNumber.trim().take(120)
        val cleanPin = pinCode.trim().take(60)
        val cleanSecondaryBarcode = secondaryBarcode.trim().take(120)
        val cleanUnit = unitLabel.trim().ifBlank { "份" }.take(16)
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

        return mapOf(
            "userId" to uid,
            "brandId" to cleanBrandId,
            "brandName" to cleanBrandName,
            "title" to cleanTitle,
            "cardNumber" to cleanCardNumber,
            "pinCode" to cleanPin,
            "barcodeFormat" to barcodeFormat.code,
            "secondaryBarcode" to cleanSecondaryBarcode,
            "secondaryBarcodeFormat" to secondaryBarcodeFormat.code,
            "voucherType" to voucherType.code,
            "unitLabel" to cleanUnit,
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
        voucherType: VoucherType = VoucherType.BALANCE,
        unitLabel: String = "份",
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
            val payload = buildCreateCardPayload(
                uid = uid,
                brandId = brandId,
                brandName = brandName,
                title = title,
                cardNumber = cardNumber,
                pinCode = pinCode,
                barcodeFormat = barcodeFormat,
                secondaryBarcode = secondaryBarcode,
                secondaryBarcodeFormat = secondaryBarcodeFormat,
                voucherType = voucherType,
                unitLabel = unitLabel,
                initialBalance = initialBalance,
                remainingBalance = remainingBalance,
                sourcePlatform = sourcePlatform,
                sourceUrl = sourceUrl,
                expiresAtMillis = expiresAtMillis,
                notes = notes
            )
            val docRef = cardsCollection(uid).document()
            docPath = docRef.path
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCardsBatch(drafts: List<ParsedVoucherDraft>): Result<Int> {
        val docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards"
        return try {
            val uid = requireUserId()
            val validDrafts = drafts.filter { it.cardNumber.isNotBlank() && it.title.isNotBlank() }
            require(validDrafts.isNotEmpty()) { "沒有可儲存的有效票券（請確認條碼與名稱不為空）" }

            val batch = db.batch()
            validDrafts.take(MAX_BATCH_IMPORT).forEach { draft ->
                val defaultValue = if (draft.voucherType == VoucherType.ITEM_COUNT) {
                    draft.amount.coerceAtLeast(1L)
                } else {
                    draft.amount.coerceAtLeast(0L)
                }
                val payload = buildCreateCardPayload(
                    uid = uid,
                    brandId = draft.brandId,
                    brandName = draft.brandName.ifBlank { "其他商家" },
                    title = draft.title,
                    cardNumber = draft.cardNumber,
                    pinCode = draft.pinCode,
                    barcodeFormat = draft.barcodeFormat,
                    secondaryBarcode = draft.secondaryBarcode,
                    secondaryBarcodeFormat = draft.secondaryBarcodeFormat,
                    voucherType = draft.voucherType,
                    unitLabel = draft.unitLabel,
                    initialBalance = defaultValue,
                    remainingBalance = defaultValue,
                    sourcePlatform = draft.sourcePlatform,
                    sourceUrl = draft.sourceUrl,
                    expiresAtMillis = draft.expiresAtMillis,
                    notes = draft.notes
                )
                val docRef = cardsCollection(uid).document()
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(validDrafts.size.coerceAtMost(MAX_BATCH_IMPORT))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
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
        voucherType: VoucherType = VoucherType.BALANCE,
        unitLabel: String = "份",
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
            val cleanUnit = unitLabel.trim().ifBlank { "份" }.take(16)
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
                    "voucherType" to voucherType.code,
                    "unitLabel" to cleanUnit,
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
            val refsToDelete = mutableListOf<DocumentReference>()
            val txSnapshots = cardRef.collection("transactions").get().await()
            val shareSnapshots = cardRef.collection("share_logs").get().await()
            txSnapshots.documents.mapTo(refsToDelete) { it.reference }
            shareSnapshots.documents.mapTo(refsToDelete) { it.reference }
            refsToDelete.add(cardRef)
            commitDeleteInChunks(refsToDelete)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Google Play Store mandatory account & cloud data deletion:
     * Deletes every GiftCard + transactions + share_logs owned by the current user, then deletes the Firebase Auth account.
     */
    suspend fun deleteAllUserDataAndAccount(): Result<Unit> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("目前未登入帳號"))
        val uid = currentUser.uid
        val basePath = "users/$uid/cards"
        return try {
            val cardsSnap = cardsCollection(uid).get().await()
            val allRefs = mutableListOf<DocumentReference>()
            for (cardDoc in cardsSnap.documents) {
                val cardRef = cardDoc.reference
                val txSnap = cardRef.collection("transactions").get().await()
                val shareSnap = cardRef.collection("share_logs").get().await()
                txSnap.documents.mapTo(allRefs) { it.reference }
                shareSnap.documents.mapTo(allRefs) { it.reference }
                allRefs.add(cardRef)
            }
            if (allRefs.isNotEmpty()) {
                commitDeleteInChunks(allRefs)
            }
            currentUser.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException("雲端票券資料已全數清空！為確保帳號安全，請先「登出再重新登入」一次後再點擊刪除帳號。")
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, basePath)
            Result.failure(e)
        }
    }

    private suspend fun commitDeleteInChunks(refs: List<DocumentReference>) {
        refs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    private companion object {
        const val MAX_OBSERVED_CARDS = 200L
        const val MAX_OBSERVED_SUBCOLLECTION_ITEMS = 50L
        const val MAX_BATCH_IMPORT = 20
    }
}
