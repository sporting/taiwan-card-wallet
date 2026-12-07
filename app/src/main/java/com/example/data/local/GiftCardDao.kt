package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.CardTransaction
import com.example.data.model.GiftCard
import com.example.data.model.ShareLog
import kotlinx.coroutines.flow.Flow

@Dao
interface GiftCardDao {

    @Query("SELECT * FROM gift_cards ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeAllCards(): Flow<List<GiftCard>>

    @Query("SELECT * FROM card_transactions WHERE cardId = :cardId ORDER BY createdAtMillis DESC")
    fun observeTransactionsForCard(cardId: String): Flow<List<CardTransaction>>

    @Query("SELECT * FROM share_logs WHERE cardId = :cardId ORDER BY createdAtMillis DESC")
    fun observeShareLogsForCard(cardId: String): Flow<List<ShareLog>>

    @Query("SELECT * FROM gift_cards ORDER BY createdAtMillis ASC")
    suspend fun getAllCardsOnce(): List<GiftCard>

    @Query("SELECT * FROM card_transactions ORDER BY createdAtMillis ASC")
    suspend fun getAllTransactionsOnce(): List<CardTransaction>

    @Query("SELECT * FROM share_logs ORDER BY createdAtMillis ASC")
    suspend fun getAllShareLogsOnce(): List<ShareLog>

    @Query("SELECT * FROM gift_cards WHERE id = :cardId LIMIT 1")
    suspend fun getCardByIdOnce(cardId: String): GiftCard?

    @Query("SELECT * FROM gift_cards WHERE cardNumber = :cardNumber LIMIT 1")
    suspend fun findByCardNumberOnce(cardNumber: String): GiftCard?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCard(card: GiftCard)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCards(cards: List<GiftCard>)

    @Query(
        "UPDATE gift_cards SET remainingBalance = :remainingBalance, status = :status, updatedAtMillis = :updatedAtMillis WHERE id = :cardId"
    )
    suspend fun updateBalanceAndStatus(
        cardId: String,
        remainingBalance: Long,
        status: String,
        updatedAtMillis: Long
    )

    @Query("UPDATE gift_cards SET pinned = :pinned, updatedAtMillis = :updatedAtMillis WHERE id = :cardId")
    suspend fun updatePinned(
        cardId: String,
        pinned: Boolean,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM gift_cards WHERE id = :cardId")
    suspend fun deleteCardById(cardId: String)

    @Query("DELETE FROM gift_cards")
    suspend fun deleteAllCards()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: CardTransaction)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(transactions: List<CardTransaction>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShareLog(shareLog: ShareLog)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShareLogs(shareLogs: List<ShareLog>)
}
