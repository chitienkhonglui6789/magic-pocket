package com.magicpocket.app.feature.pockets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.R
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.ui.components.FormatHelpers
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.ReconcilePocketBalance
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class PocketDetailViewModel(
    private val pocketId: Long,
    private val pocketRepository: PocketRepository,
    private val transactionRepository: TransactionRepository,
    private val reconcilePocketBalance: ReconcilePocketBalance,
    private val deleteTransactionUseCase: DeleteTransaction,
    private val restoreDeletedTransaction: RestoreDeletedTransaction,
    private val widgetRefreshHook: WidgetRefreshHook,
    private val clock: AppClock,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ViewModel() {
    private val initialMonth = TimeBounds.yearMonthOf(clock.nowMillis(), clock.zoneId())
    private val selectedMonthFlow = MutableStateFlow(initialMonth)
    private val searchQueryFlow = MutableStateFlow("")
    private val typeFilterFlow = MutableStateFlow<TransactionType?>(null)
    private val limitFlow = MutableStateFlow(PAGE_SIZE)

    private var lastDeletedTransaction: Transaction? = null

    private val _uiState = MutableStateFlow(PocketDetailUiState(selectedMonth = initialMonth))
    val uiState: StateFlow<PocketDetailUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PocketDetailEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<PocketDetailEffect> = _effects.asSharedFlow()

    init {
        observeDetailData()
    }

    private fun observeDetailData() {
        val controlsFlow =
            combine(
                selectedMonthFlow,
                searchQueryFlow,
                typeFilterFlow,
                limitFlow,
            ) { month, query, typeFilter, limit ->
                QueryControls(
                    month = month,
                    query = query,
                    typeFilter = typeFilter,
                    limit = limit,
                )
            }

        val transactionsFlow =
            controlsFlow.flatMapLatest { controls ->
                val (startMillis, endMillis) = TimeBounds.monthRangeMillis(controls.month, clock.zoneId())
                transactionRepository.observeFiltered(
                    filter =
                        TransactionFilter(
                            query = controls.query,
                            pocketId = pocketId,
                            type = controls.typeFilter,
                            startMillis = startMillis,
                            endMillis = endMillis,
                        ),
                    limit = controls.limit + 1,
                    offset = 0,
                )
            }

        val summaryFlow =
            selectedMonthFlow.flatMapLatest { month ->
                val (startMillis, endMillis) = TimeBounds.monthRangeMillis(month, clock.zoneId())
                transactionRepository.observePocketMonthlySummary(
                    pocketId = pocketId,
                    startMillis = startMillis,
                    endMillis = endMillis,
                )
            }

        val pocketMetaFlow =
            pocketRepository.observeAllWithBalances().map { all ->
                val target = all.firstOrNull { it.pocket.id == pocketId }
                val activeCount = all.count { !it.pocket.isArchived }
                val hasTxns = if (target != null) pocketRepository.hasTransactions(pocketId) else true
                PocketMeta(
                    pocket = target,
                    activePocketCount = activeCount,
                    hasTransactions = hasTxns,
                )
            }

        viewModelScope.launch {
            combine(
                transactionsFlow,
                summaryFlow,
                pocketMetaFlow,
                controlsFlow,
            ) { rawTxns, summary, meta, controls ->
                val hasMore = rawTxns.size > controls.limit
                val pageTxns = if (hasMore) rawTxns.take(controls.limit) else rawTxns
                val dayGroups = buildDayGroups(pageTxns)
                DetailCombinedResult(
                    meta = meta,
                    summary = summary,
                    controls = controls,
                    dayGroups = dayGroups,
                    hasMore = hasMore,
                )
            }.flowOn(defaultDispatcher)
                .collect { result ->
                    val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), clock.zoneId())
                    _uiState.update { state ->
                        state.copy(
                            pocket = result.meta.pocket,
                            selectedMonth = result.controls.month,
                            canGoNextMonth = result.controls.month < currentMonth,
                            monthlyIncome = result.summary.incomeTotal,
                            monthlyExpense = result.summary.expenseTotal,
                            searchQuery = result.controls.query,
                            typeFilter = result.controls.typeFilter,
                            dayGroups = result.dayGroups,
                            canLoadMore = result.hasMore,
                            hasTransactions = result.meta.hasTransactions,
                            activePocketCount = result.meta.activePocketCount,
                        )
                    }
                }
        }
    }

    fun onEvent(event: PocketDetailEvent) {
        when (event) {
            PocketDetailEvent.PreviousMonth -> {
                selectedMonthFlow.update { it.minusMonths(1) }
                limitFlow.value = PAGE_SIZE
            }

            PocketDetailEvent.NextMonth -> {
                val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), clock.zoneId())
                selectedMonthFlow.update { current ->
                    val next = current.plusMonths(1)
                    if (next <= currentMonth) next else current
                }
                limitFlow.value = PAGE_SIZE
            }

            is PocketDetailEvent.SearchQueryChanged -> {
                searchQueryFlow.value = event.query
                limitFlow.value = PAGE_SIZE
            }

            is PocketDetailEvent.SelectTypeFilter -> {
                val normalized =
                    when (event.type) {
                        TransactionType.EXPENSE, TransactionType.INCOME -> event.type
                        else -> null
                    }
                typeFilterFlow.value = normalized
                limitFlow.value = PAGE_SIZE
            }

            PocketDetailEvent.LoadMore -> {
                limitFlow.update { it + PAGE_SIZE }
            }

            is PocketDetailEvent.TapTransaction -> {
                if (event.transaction.type != TransactionType.ADJUSTMENT) {
                    viewModelScope.launch {
                        _effects.emit(PocketDetailEffect.NavigateToEdit(event.transaction.id))
                    }
                }
            }

            is PocketDetailEvent.RepeatTransaction -> {
                if (event.transaction.type != TransactionType.ADJUSTMENT) {
                    viewModelScope.launch {
                        _effects.emit(PocketDetailEffect.NavigateToRepeat(event.transaction.id))
                    }
                }
            }

            is PocketDetailEvent.DeleteTransaction -> {
                handleDeleteTransaction(event.transaction)
            }

            PocketDetailEvent.UndoDelete -> {
                handleUndoDelete()
            }

            PocketDetailEvent.OpenAdjustDialog -> {
                val pocket = _uiState.value.pocket ?: return
                if (!pocket.pocket.isArchived) {
                    _uiState.update { it.copy(showAdjustDialog = true) }
                }
            }

            PocketDetailEvent.CloseAdjustDialog -> {
                _uiState.update { it.copy(showAdjustDialog = false) }
            }

            is PocketDetailEvent.ConfirmAdjustBalance -> {
                handleConfirmAdjustBalance(event)
            }

            is PocketDetailEvent.UndoAdjustBalance -> {
                handleUndoAdjustBalance(event.adjustmentTransaction)
            }

            PocketDetailEvent.OpenEditDialog -> {
                if (_uiState.value.pocket != null) {
                    _uiState.update { it.copy(showEditorDialog = true) }
                }
            }

            PocketDetailEvent.CloseEditDialog -> {
                _uiState.update { it.copy(showEditorDialog = false) }
            }

            is PocketDetailEvent.SavePocket -> {
                handleSavePocket(event)
            }

            PocketDetailEvent.ArchivePocket -> {
                handleArchivePocket()
            }

            PocketDetailEvent.UnarchivePocket -> {
                handleUnarchivePocket()
            }

            PocketDetailEvent.DeletePocket -> {
                handleDeletePocket()
            }
        }
    }

    private fun handleDeleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            when (val res = deleteTransactionUseCase(transaction.id)) {
                is AppResult.Success -> {
                    lastDeletedTransaction = res.value
                    widgetRefreshHook.refresh()
                    _effects.emit(PocketDetailEffect.ShowDeletedUndoSnackbar)
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUndoDelete() {
        val target = lastDeletedTransaction ?: return
        lastDeletedTransaction = null
        viewModelScope.launch {
            when (val res = restoreDeletedTransaction(target)) {
                is AppResult.Success -> {
                    widgetRefreshHook.refresh()
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleConfirmAdjustBalance(event: PocketDetailEvent.ConfirmAdjustBalance) {
        viewModelScope.launch {
            when (
                val res =
                    reconcilePocketBalance(
                        pocketId = pocketId,
                        actualBalance = Money(event.actualBalanceVnd),
                        note = event.note,
                    )
            ) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(showAdjustDialog = false) }
                    widgetRefreshHook.refresh()
                    _effects.emit(PocketDetailEffect.ShowAdjustmentUndoSnackbar(res.value))
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUndoAdjustBalance(adjustmentTransaction: Transaction) {
        viewModelScope.launch {
            when (val res = deleteTransactionUseCase(adjustmentTransaction.id)) {
                is AppResult.Success -> widgetRefreshHook.refresh()
                is AppResult.Failure -> _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
            }
        }
    }

    private fun handleSavePocket(event: PocketDetailEvent.SavePocket) {
        val existing = _uiState.value.pocket?.pocket ?: return
        viewModelScope.launch {
            when (
                val res =
                    pocketRepository.update(
                        existing.copy(
                            name = event.name,
                            kind = event.kind,
                            initialBalance = Money(event.initialBalanceVnd),
                        ),
                    )
            ) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(showEditorDialog = false) }
                    widgetRefreshHook.refresh()
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleArchivePocket() {
        viewModelScope.launch {
            when (val res = pocketRepository.archive(pocketId)) {
                is AppResult.Success -> {
                    widgetRefreshHook.refresh()
                    _effects.emit(
                        PocketDetailEffect.ShowMessage(
                            UiText.StringResource(R.string.pocket_archived_notice),
                        ),
                    )
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUnarchivePocket() {
        val existing = _uiState.value.pocket?.pocket ?: return
        viewModelScope.launch {
            when (val res = pocketRepository.update(existing.copy(isArchived = false))) {
                is AppResult.Success -> widgetRefreshHook.refresh()
                is AppResult.Failure -> _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
            }
        }
    }

    private fun handleDeletePocket() {
        viewModelScope.launch {
            when (val res = pocketRepository.deleteIfUnused(pocketId)) {
                is AppResult.Success -> {
                    widgetRefreshHook.refresh()
                    _effects.emit(
                        PocketDetailEffect.ShowMessage(
                            UiText.StringResource(R.string.pocket_deleted_notice),
                        ),
                    )
                    _effects.emit(PocketDetailEffect.NavigateBack)
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketDetailEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun buildDayGroups(transactions: List<Transaction>): List<PocketDetailDayGroup> {
        if (transactions.isEmpty()) return emptyList()
        val zoneId = clock.zoneId()
        val todayEpochDay = TimeBounds.todayEpochDay(clock)
        val txnsByDay = transactions.groupBy { TimeBounds.epochDayOf(it.occurredAtMillis, zoneId) }
        return txnsByDay.keys.sortedDescending().map { epochDay ->
            val dayTxns = txnsByDay[epochDay].orEmpty()
            var incomeSum = 0L
            var expenseSum = 0L
            var hasNonAdjustment = false
            for (tx in dayTxns) {
                when (tx.type) {
                    TransactionType.INCOME -> {
                        incomeSum += tx.amount.amountVnd
                        hasNonAdjustment = true
                    }

                    TransactionType.EXPENSE -> {
                        expenseSum += tx.amount.amountVnd
                        hasNonAdjustment = true
                    }

                    TransactionType.ADJUSTMENT -> {
                        Unit
                    }
                }
            }
            val dayNetTotal = if (hasNonAdjustment) Money(incomeSum - expenseSum) else null
            val items =
                dayTxns.map { tx ->
                    val timeLabel = FormatHelpers.formatTime(tx.occurredAtMillis, zoneId)
                    val subtitle =
                        if (tx.type == TransactionType.ADJUSTMENT && !tx.note.isNullOrBlank()) {
                            "$timeLabel · ${tx.note}"
                        } else {
                            timeLabel
                        }
                    PocketDetailTransactionItem(
                        transaction = tx,
                        timeLabel = timeLabel,
                        subtitle = subtitle,
                    )
                }
            PocketDetailDayGroup(
                epochDay = epochDay,
                dateLabel = FormatHelpers.formatRelativeDateUiText(epochDay, todayEpochDay),
                dayNetTotal = dayNetTotal,
                transactions = items,
            )
        }
    }

    private data class QueryControls(
        val month: YearMonth,
        val query: String,
        val typeFilter: TransactionType?,
        val limit: Int,
    )

    private data class PocketMeta(
        val pocket: PocketWithBalance?,
        val activePocketCount: Int,
        val hasTransactions: Boolean,
    )

    private data class DetailCombinedResult(
        val meta: PocketMeta,
        val summary: PocketMonthlySummary,
        val controls: QueryControls,
        val dayGroups: List<PocketDetailDayGroup>,
        val hasMore: Boolean,
    )

    companion object {
        const val PAGE_SIZE = 80
    }
}
