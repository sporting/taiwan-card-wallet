package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.GiftCardRepository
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
import com.example.data.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WalletStatusFilter(val label: String) {
    ACTIVE("可使用"),
    EXPIRING("即將到期"),
    DEPLETED("已用完/封存"),
    ALL("全部")
}

data class WalletSummary(
    val totalActiveBalance: Long = 0L,
    val activeCardCount: Int = 0,
    val expiringSoonCount: Int = 0,
    val expiredCount: Int = 0,
    val totalCardCount: Int = 0
)

class WalletViewModel(
    private val repository: GiftCardRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedBrandId = MutableStateFlow<String?>(null)
    val selectedBrandId: StateFlow<String?> = _selectedBrandId.asStateFlow()

    private val _statusFilter = MutableStateFlow(WalletStatusFilter.ACTIVE)
    val statusFilter: StateFlow<WalletStatusFilter> = _statusFilter.asStateFlow()

    private val _selectedCardId = MutableStateFlow<String?>(null)
    val selectedCardId: StateFlow<String?> = _selectedCardId.asStateFlow()

    private val _pendingDraft = MutableStateFlow<ParsedVoucherDraft?>(null)
    val pendingDraft: StateFlow<ParsedVoucherDraft?> = _pendingDraft.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    val cardsState: StateFlow<UiState<List<GiftCard>>> = repository.observeCards(currentUserId)
        .map<List<GiftCard>, UiState<List<GiftCard>>> { list ->
            val sorted = list.sortedWith(
                compareByDescending<GiftCard> { it.pinned }
                    .thenBy { it.cardStatus != CardStatus.ACTIVE }
                    .thenBy { if (it.expiresAtMillis > 0L) it.expiresAtMillis else Long.MAX_VALUE }
                    .thenByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            )
            UiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing gift cards", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "無法載入商品卡資料"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val walletSummary: StateFlow<WalletSummary> = cardsState
        .map { state ->
            val cards = (state as? UiState.Success)?.data ?: emptyList()
            val now = System.currentTimeMillis()
            val activeCards = cards.filter { it.cardStatus == CardStatus.ACTIVE }
            WalletSummary(
                totalActiveBalance = activeCards.sumOf { it.remainingBalance },
                activeCardCount = activeCards.size,
                expiringSoonCount = activeCards.count { it.isExpiringSoon(30L, now) },
                expiredCount = activeCards.count { it.isExpired(now) },
                totalCardCount = cards.size
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = WalletSummary()
        )

    val filteredCards: StateFlow<List<GiftCard>> = combine(
        cardsState,
        _searchQuery,
        _selectedBrandId,
        _statusFilter
    ) { state, query, brandId, statusFilter ->
        val all = (state as? UiState.Success)?.data ?: return@combine emptyList()
        val now = System.currentTimeMillis()
        val trimmedQuery = query.trim().lowercase()

        all.filter { card ->
            val matchesStatus = when (statusFilter) {
                WalletStatusFilter.ACTIVE -> card.cardStatus == CardStatus.ACTIVE
                WalletStatusFilter.EXPIRING -> card.cardStatus == CardStatus.ACTIVE &&
                    (card.isExpiringSoon(30L, now) || card.isExpired(now))
                WalletStatusFilter.DEPLETED -> card.cardStatus != CardStatus.ACTIVE
                WalletStatusFilter.ALL -> true
            }
            val matchesBrand = brandId == null || card.brandId == brandId
            val matchesQuery = trimmedQuery.isEmpty() ||
                card.brandName.lowercase().contains(trimmedQuery) ||
                card.title.lowercase().contains(trimmedQuery) ||
                card.cardNumber.lowercase().contains(trimmedQuery) ||
                card.secondaryBarcode.lowercase().contains(trimmedQuery) ||
                card.notes.lowercase().contains(trimmedQuery)
            matchesStatus && matchesBrand && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedCardTransactions: StateFlow<UiState<List<CardTransaction>>> = _selectedCardId
        .flatMapLatest { cardId ->
            if (cardId.isNullOrBlank()) {
                flowOf<UiState<List<CardTransaction>>>(UiState.Success(emptyList()))
            } else {
                observeTransactionsUiState(cardId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedCardShareLogs: StateFlow<UiState<List<ShareLog>>> = _selectedCardId
        .flatMapLatest { cardId ->
            if (cardId.isNullOrBlank()) {
                flowOf<UiState<List<ShareLog>>>(UiState.Success(emptyList()))
            } else {
                observeShareLogsUiState(cardId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun observeTransactionsUiState(cardId: String): Flow<UiState<List<CardTransaction>>> =
        repository.observeTransactions(currentUserId, cardId)
            .map<List<CardTransaction>, UiState<List<CardTransaction>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing card transactions", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "無法載入消費紀錄"))
            }

    private fun observeShareLogsUiState(cardId: String): Flow<UiState<List<ShareLog>>> =
        repository.observeShareLogs(currentUserId, cardId)
            .map<List<ShareLog>, UiState<List<ShareLog>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing share logs", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "無法載入分享存證紀錄"))
            }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onBrandFilterSelected(brandId: String?) {
        _selectedBrandId.value = if (_selectedBrandId.value == brandId) null else brandId
    }

    fun onStatusFilterSelected(filter: WalletStatusFilter) {
        _statusFilter.value = filter
    }

    fun selectCard(cardId: String?) {
        _selectedCardId.value = cardId
    }

    fun setPendingDraft(draft: ParsedVoucherDraft?) {
        _pendingDraft.value = draft
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun saveNewCard(
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String,
        secondaryBarcodeFormat: BarcodeFormatOption,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        notes: String,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addCard(
                brandId = brandId,
                brandName = brandName,
                title = title,
                cardNumber = cardNumber,
                pinCode = pinCode,
                barcodeFormat = barcodeFormat,
                secondaryBarcode = secondaryBarcode,
                secondaryBarcodeFormat = secondaryBarcodeFormat,
                initialBalance = initialBalance,
                remainingBalance = remainingBalance,
                sourcePlatform = sourcePlatform,
                sourceUrl = sourceUrl,
                expiresAtMillis = expiresAtMillis,
                notes = notes
            )
            _isSaving.value = false
            result.onSuccess { newId ->
                _pendingDraft.value = null
                _snackbarMessage.value = "已收納「$title」至拾券"
                onSaved(newId)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "儲存失敗，請檢查欄位後再試"
            }
        }
    }

    fun updateExistingCard(
        cardId: String,
        brandId: String,
        brandName: String,
        title: String,
        cardNumber: String,
        pinCode: String,
        barcodeFormat: BarcodeFormatOption,
        secondaryBarcode: String,
        secondaryBarcodeFormat: BarcodeFormatOption,
        initialBalance: Long,
        remainingBalance: Long,
        sourcePlatform: SourcePlatformOption,
        sourceUrl: String,
        expiresAtMillis: Long,
        status: CardStatus,
        pinned: Boolean,
        notes: String,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateCard(
                cardId = cardId,
                brandId = brandId,
                brandName = brandName,
                title = title,
                cardNumber = cardNumber,
                pinCode = pinCode,
                barcodeFormat = barcodeFormat,
                secondaryBarcode = secondaryBarcode,
                secondaryBarcodeFormat = secondaryBarcodeFormat,
                initialBalance = initialBalance,
                remainingBalance = remainingBalance,
                sourcePlatform = sourcePlatform,
                sourceUrl = sourceUrl,
                expiresAtMillis = expiresAtMillis,
                status = status,
                pinned = pinned,
                notes = notes
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.value = "已更新卡片資訊"
                onSaved()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "更新失敗，請稍後再試"
            }
        }
    }

    fun recordTransaction(
        card: GiftCard,
        type: TransactionType,
        amount: Long,
        note: String
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.recordBalanceChange(card, type, amount, note)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.value = when (type) {
                    TransactionType.SPEND -> "已扣抵 NT$ $amount"
                    TransactionType.TOP_UP -> "已加值 NT$ $amount"
                    TransactionType.ADJUST -> "已校正餘額為 NT$ $amount"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "餘額更新失敗"
            }
        }
    }

    fun shareCardWithLog(
        card: GiftCard,
        recipientName: String,
        recipientContact: String,
        channel: ShareChannel,
        scope: ShareScope,
        includePin: Boolean,
        archiveAfterShare: Boolean,
        note: String,
        onLogged: (ShareLog) -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.recordShareLog(
                card = card,
                recipientName = recipientName,
                recipientContact = recipientContact,
                channel = channel,
                scope = scope,
                includePin = includePin,
                archiveAfterShare = archiveAfterShare,
                note = note
            )
            _isSaving.value = false
            result.onSuccess { createdLog ->
                _snackbarMessage.value = "已建立分享存證（${createdLog.receiptCode}）"
                onLogged(createdLog)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "無法建立分享紀錄，請稍後再試"
            }
        }
    }

    fun togglePin(card: GiftCard) {
        viewModelScope.launch {
            val result = repository.togglePin(card.id, !card.pinned)
            result.onSuccess {
                _snackbarMessage.value = if (!card.pinned) "已釘選至最上方" else "已取消釘選"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "操作失敗"
            }
        }
    }

    fun markStatus(card: GiftCard, status: CardStatus) {
        viewModelScope.launch {
            val updatedBalance = if (status == CardStatus.DEPLETED) 0L else card.remainingBalance
            val result = repository.updateStatus(card.id, updatedBalance, status)
            result.onSuccess {
                _snackbarMessage.value = when (status) {
                    CardStatus.DEPLETED -> "已標記為已用完"
                    CardStatus.ARCHIVED -> "已封存此商品卡"
                    CardStatus.ACTIVE -> "已恢復為可使用狀態"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "狀態更新失敗"
            }
        }
    }

    fun deleteCard(cardId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteCard(cardId)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.value = "已刪除此商品卡"
                onDeleted()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "刪除失敗"
            }
        }
    }

    private companion object {
        const val TAG = "WalletViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
