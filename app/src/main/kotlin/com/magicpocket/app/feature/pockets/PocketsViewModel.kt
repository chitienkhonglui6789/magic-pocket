package com.magicpocket.app.feature.pockets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.R
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.ReconcilePocketBalance
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PocketsViewModel(
    private val pocketRepository: PocketRepository,
    private val transactionRepository: TransactionRepository,
    private val reconcilePocketBalance: ReconcilePocketBalance,
    private val deleteTransaction: DeleteTransaction,
    private val widgetRefreshHook: WidgetRefreshHook,
    private val clock: AppClock,
) : ViewModel() {
    private val initialMonth = TimeBounds.yearMonthOf(clock.nowMillis(), clock.zoneId())
    private val selectedMonthFlow = MutableStateFlow(initialMonth)

    private val _uiState = MutableStateFlow(PocketsUiState(selectedMonth = initialMonth))
    val uiState: StateFlow<PocketsUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<PocketsEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<PocketsEffect> = _effects.asSharedFlow()

    init {
        observePockets()
    }

    private fun observePockets() {
        val monthlySummariesFlow =
            selectedMonthFlow.flatMapLatest { month ->
                val (startMillis, endMillis) = TimeBounds.monthRangeMillis(month, clock.zoneId())
                transactionRepository.observePocketMonthlySummaries(startMillis, endMillis)
            }

        viewModelScope.launch {
            combine(
                pocketRepository.observeAllWithBalances(),
                monthlySummariesFlow,
                selectedMonthFlow,
            ) { all, summaries, month ->
                Triple(all, summaries, month)
            }.collect { (all, summaries, month) ->
                val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), clock.zoneId())
                val activeRaw = all.filter { !it.pocket.isArchived }.sortedBy { it.pocket.sortOrder }
                val archived = all.filter { it.pocket.isArchived }.sortedBy { it.pocket.sortOrder }
                val summaryByPocketId = summaries.associateBy { it.pocketId }
                val activeItems =
                    activeRaw.map { pocketWithBalance ->
                        val summary = summaryByPocketId[pocketWithBalance.pocket.id]
                        PocketListItem(
                            item = pocketWithBalance,
                            monthlyIncome = summary?.incomeTotal ?: Money.ZERO,
                            monthlyExpense = summary?.expenseTotal ?: Money.ZERO,
                        )
                    }
                val totalBalance = Money(activeRaw.sumOf { it.balance.amountVnd })
                val txMap =
                    all.associate { item ->
                        item.pocket.id to pocketRepository.hasTransactions(item.pocket.id)
                    }
                _uiState.update { state ->
                    state.copy(
                        selectedMonth = month,
                        canGoNextMonth = month < currentMonth,
                        totalBalance = totalBalance,
                        activePockets = activeItems,
                        archivedPockets = archived,
                        hasTransactionsByPocketId = txMap,
                    )
                }
            }
        }
    }

    fun onEvent(event: PocketsEvent) {
        when (event) {
            PocketsEvent.PreviousMonth -> {
                selectedMonthFlow.update { it.minusMonths(1) }
            }

            PocketsEvent.NextMonth -> {
                val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), clock.zoneId())
                selectedMonthFlow.update { current ->
                    val next = current.plusMonths(1)
                    if (next <= currentMonth) next else current
                }
            }

            PocketsEvent.ToggleArchivedExpanded -> {
                _uiState.update { it.copy(isArchivedExpanded = !it.isArchivedExpanded) }
            }

            PocketsEvent.OpenAddDialog -> {
                _uiState.update { it.copy(showEditorDialog = true, editingPocket = null) }
            }

            is PocketsEvent.OpenEditDialog -> {
                _uiState.update { it.copy(showEditorDialog = true, editingPocket = event.pocket) }
            }

            PocketsEvent.CloseEditorDialog -> {
                _uiState.update { it.copy(showEditorDialog = false, editingPocket = null) }
            }

            is PocketsEvent.SavePocket -> {
                handleSavePocket(event)
            }

            is PocketsEvent.MovePocketUp -> {
                movePocket(event.pocketId, delta = -1)
            }

            is PocketsEvent.MovePocketDown -> {
                movePocket(event.pocketId, delta = 1)
            }

            is PocketsEvent.ArchivePocket -> {
                handleArchivePocket(event.pocketId)
            }

            is PocketsEvent.UnarchivePocket -> {
                handleUnarchivePocket(event.pocket)
            }

            is PocketsEvent.DeletePocket -> {
                handleDeletePocket(event.pocketId)
            }

            is PocketsEvent.OpenAdjustDialog -> {
                _uiState.update { it.copy(adjustingPocket = event.item) }
            }

            PocketsEvent.CloseAdjustDialog -> {
                _uiState.update { it.copy(adjustingPocket = null) }
            }

            is PocketsEvent.ConfirmAdjustBalance -> {
                handleAdjustBalance(event)
            }

            is PocketsEvent.UndoAdjustBalance -> {
                handleUndoAdjust(event.adjustmentTransaction)
            }
        }
    }

    private fun handleSavePocket(event: PocketsEvent.SavePocket) {
        val editing = _uiState.value.editingPocket
        viewModelScope.launch {
            val result =
                if (editing == null) {
                    val nextOrder =
                        (_uiState.value.activePockets.maxOfOrNull { it.item.pocket.sortOrder } ?: -1) + 1
                    pocketRepository.insert(
                        Pocket(
                            id = 0L,
                            name = event.name,
                            kind = event.kind,
                            initialBalance = Money(event.initialBalanceVnd),
                            sortOrder = nextOrder,
                            isArchived = false,
                            createdAtMillis = clock.nowMillis(),
                        ),
                    )
                } else {
                    pocketRepository.update(
                        editing.copy(
                            name = event.name,
                            kind = event.kind,
                            initialBalance = Money(event.initialBalanceVnd),
                        ),
                    )
                }
            when (result) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(showEditorDialog = false, editingPocket = null) }
                    widgetRefreshHook.refresh()
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketsEffect.ShowMessage(result.error.toUiText()))
                }
            }
        }
    }

    private fun movePocket(
        pocketId: Long,
        delta: Int,
    ) {
        val active = _uiState.value.activePockets.map { it.item.pocket }
        val index = active.indexOfFirst { it.id == pocketId }
        val targetIndex = index + delta
        if (index < 0 || targetIndex !in active.indices) return

        val reordered = active.toMutableList()
        val moved = reordered.removeAt(index)
        reordered.add(targetIndex, moved)
        val orderedIds =
            reordered.map { it.id } + _uiState.value.archivedPockets.map { it.pocket.id }

        viewModelScope.launch {
            when (val res = pocketRepository.updateSortOrders(orderedIds)) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> _effects.emit(PocketsEffect.ShowMessage(res.error.toUiText()))
            }
        }
    }

    private fun handleArchivePocket(pocketId: Long) {
        viewModelScope.launch {
            when (val res = pocketRepository.archive(pocketId)) {
                is AppResult.Success -> {
                    widgetRefreshHook.refresh()
                    _effects.emit(PocketsEffect.ShowMessage(UiText.StringResource(R.string.pocket_archived_notice)))
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketsEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUnarchivePocket(pocket: Pocket) {
        viewModelScope.launch {
            when (val res = pocketRepository.update(pocket.copy(isArchived = false))) {
                is AppResult.Success -> widgetRefreshHook.refresh()
                is AppResult.Failure -> _effects.emit(PocketsEffect.ShowMessage(res.error.toUiText()))
            }
        }
    }

    private fun handleDeletePocket(pocketId: Long) {
        viewModelScope.launch {
            when (val res = pocketRepository.deleteIfUnused(pocketId)) {
                is AppResult.Success -> {
                    widgetRefreshHook.refresh()
                    _effects.emit(PocketsEffect.ShowMessage(UiText.StringResource(R.string.pocket_deleted_notice)))
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketsEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleAdjustBalance(event: PocketsEvent.ConfirmAdjustBalance) {
        viewModelScope.launch {
            when (
                val res =
                    reconcilePocketBalance(
                        pocketId = event.pocketId,
                        actualBalance = Money(event.actualBalanceVnd),
                        note = event.note,
                    )
            ) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(adjustingPocket = null) }
                    widgetRefreshHook.refresh()
                    _effects.emit(PocketsEffect.ShowAdjustmentUndoSnackbar(res.value))
                }

                is AppResult.Failure -> {
                    _effects.emit(PocketsEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleUndoAdjust(txn: Transaction) {
        viewModelScope.launch {
            when (val res = deleteTransaction(txn.id)) {
                is AppResult.Success -> widgetRefreshHook.refresh()
                is AppResult.Failure -> _effects.emit(PocketsEffect.ShowMessage(res.error.toUiText()))
            }
        }
    }
}
