package com.magicpocket.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.di.BudgetAlertNotifier
import com.magicpocket.app.di.DogfoodTelemetryHook
import com.magicpocket.app.di.NoOpDogfoodTelemetryHook
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.app.ui.components.FormatHelpers
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.DeleteTransaction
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    initialArgs: HistoryRouteArgs,
    openQuickCategorizeImmediately: Boolean,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val pocketRepository: PocketRepository,
    private val dayMarkRepository: DayMarkRepository,
    private val preferencesRepository: PreferencesRepository,
    private val deleteTransactionUseCase: DeleteTransaction,
    private val restoreDeletedTransaction: RestoreDeletedTransaction,
    private val widgetRefreshHook: WidgetRefreshHook,
    private val shortcutRefreshHook: ShortcutRefreshHook,
    private val budgetAlertNotifier: BudgetAlertNotifier,
    private val clock: AppClock,
    private val dogfoodTelemetryHook: DogfoodTelemetryHook = NoOpDogfoodTelemetryHook,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ViewModel() {
    private val initialFilter =
        TransactionFilter(
            categoryId = initialArgs.categoryId,
            uncategorizedOnly = initialArgs.uncategorizedOnly,
            type = if (initialArgs.sortByAmountDesc) TransactionType.EXPENSE else null,
            startMillis = initialArgs.startMillis,
            endMillis = initialArgs.endMillis,
        )
    private val initialPreset =
        if (initialArgs.startMillis != null || initialArgs.endMillis != null) {
            DateRangePreset.CUSTOM
        } else {
            DateRangePreset.ALL
        }

    private val filterFlow = MutableStateFlow(initialFilter)
    private val presetFlow = MutableStateFlow(initialPreset)
    private val sortByAmountDescFlow = MutableStateFlow(initialArgs.sortByAmountDesc)
    private val limitFlow = MutableStateFlow(PAGE_SIZE)
    private val showQuickCategorizeFlow = MutableStateFlow(openQuickCategorizeImmediately)
    private val skipOrderFlow = MutableStateFlow<List<Long>>(emptyList())
    private val bulkPromptFlow = MutableStateFlow<BulkCategorizePrompt?>(null)
    private val canUndoFlow = MutableStateFlow(false)
    private val undoStack = ArrayDeque<Transaction>()
    private var lastDeletedTransaction: Transaction? = null

    private val _uiState =
        MutableStateFlow(
            HistoryUiState(
                filter = initialFilter,
                datePreset = initialPreset,
                showQuickCategorizeSheet = openQuickCategorizeImmediately,
                hasAnyFilterActive = isFilterActive(initialFilter),
                sortByAmountDesc = initialArgs.sortByAmountDesc,
            ),
        )
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<HistoryEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<HistoryEffect> = _effects.asSharedFlow()

    init {
        observeHistoryData()
    }

    private fun observeHistoryData() {
        val transactionsFlow =
            combine(filterFlow, limitFlow, sortByAmountDescFlow) { filter, limit, sortDesc ->
                Triple(filter, limit, sortDesc)
            }.flatMapLatest { (filter, limit, sortDesc) ->
                val queryLimit = if (sortDesc) maxOf(limit + 1, LARGE_SORT_FETCH_LIMIT) else limit + 1
                transactionRepository.observeFiltered(
                    filter = filter,
                    limit = queryLimit,
                    offset = 0,
                )
            }

        val dayMarksFlow =
            dayMarkRepository.observeByRange(
                startEpochDay = 0L,
                endEpochDay = TimeBounds.todayEpochDay(clock) + 2L,
            )

        val uncategorizedListFlow =
            showQuickCategorizeFlow.flatMapLatest { show ->
                if (show) {
                    transactionRepository.observeUncategorized()
                } else {
                    flowOf(emptyList())
                }
            }

        val metaFlow =
            combine(
                pocketRepository.observeAllWithBalances(),
                categoryRepository.observeAll(),
                transactionRepository.observeUncategorizedCount(),
                uncategorizedListFlow,
            ) { pockets, categories, uncategorizedCount, uncategorizedList ->
                MetaSnapshot(
                    pockets = pockets,
                    categories = categories,
                    uncategorizedCount = uncategorizedCount,
                    uncategorizedList = uncategorizedList,
                )
            }

        val controlsFlow =
            combine(
                filterFlow,
                presetFlow,
                limitFlow,
                skipOrderFlow,
                bulkPromptFlow,
                canUndoFlow,
                sortByAmountDescFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val skipOrder = values[3] as List<Long>
                ControlsSnapshot(
                    filter = values[0] as TransactionFilter,
                    preset = values[1] as DateRangePreset,
                    limit = values[2] as Int,
                    skipOrder = skipOrder,
                    bulkPrompt = values[4] as BulkCategorizePrompt?,
                    canUndo = values[5] as Boolean,
                    sortByAmountDesc = values[6] as Boolean,
                )
            }

        viewModelScope.launch {
            combine(
                transactionsFlow,
                dayMarksFlow,
                metaFlow,
                controlsFlow,
            ) { rawTxns, dayMarks, meta, controls ->
                val effectiveTxns =
                    if (controls.sortByAmountDesc) {
                        rawTxns.sortedWith(
                            compareByDescending<Transaction> { it.amount.amountVnd }
                                .thenByDescending { it.occurredAtMillis },
                        )
                    } else {
                        rawTxns
                    }
                val hasMore = effectiveTxns.size > controls.limit
                val pageTxns = if (hasMore) effectiveTxns.take(controls.limit) else effectiveTxns

                val categoriesById = meta.categories.associateBy { it.id }
                val pocketsById = meta.pockets.associateBy { it.pocket.id }
                val activeFilter = controls.filter
                val filterActive = isFilterActive(activeFilter)

                val dayGroups =
                    if (controls.sortByAmountDesc) {
                        buildLargestSortedGroup(
                            transactions = pageTxns,
                            categoriesById = categoriesById,
                            pocketsById = pocketsById,
                        )
                    } else {
                        buildDayGroups(
                            transactions = pageTxns,
                            dayMarks = if (filterActive) emptyList() else dayMarks,
                            categoriesById = categoriesById,
                            pocketsById = pocketsById,
                        )
                    }

                val quickState =
                    buildQuickCategorizeState(
                        uncategorized = meta.uncategorizedList,
                        skipOrder = controls.skipOrder,
                        categories = meta.categories,
                        pocketsById = pocketsById,
                        bulkPrompt = controls.bulkPrompt,
                        canUndo = controls.canUndo,
                    )

                HistoryCombinedResult(
                    hasMore = hasMore,
                    dayGroups = dayGroups,
                    meta = meta,
                    controls = controls,
                    quickCategorize = quickState,
                )
            }.flowOn(defaultDispatcher)
                .collect { result ->
                    _uiState.update { current ->
                        current.copy(
                            filter = result.controls.filter,
                            datePreset = result.controls.preset,
                            dayGroups = result.dayGroups,
                            uncategorizedCount = result.meta.uncategorizedCount,
                            pockets = result.meta.pockets,
                            categories = result.meta.categories,
                            canLoadMore = result.hasMore,
                            quickCategorize = result.quickCategorize,
                            hasAnyFilterActive = isFilterActive(result.controls.filter),
                            sortByAmountDesc = result.controls.sortByAmountDesc,
                        )
                    }
                }
        }
    }

    fun onEvent(event: HistoryEvent) {
        when (event) {
            is HistoryEvent.SearchQueryChanged -> {
                filterFlow.update { it.copy(query = event.query) }
                limitFlow.value = PAGE_SIZE
            }

            is HistoryEvent.ApplyFilter -> {
                filterFlow.value = event.filter.copy(query = filterFlow.value.query)
                presetFlow.value = event.preset
                limitFlow.value = PAGE_SIZE
                _uiState.update { it.copy(showFilterSheet = false) }
            }

            HistoryEvent.ResetFilter -> {
                val query = filterFlow.value.query
                filterFlow.value = TransactionFilter(query = query)
                presetFlow.value = DateRangePreset.ALL
                sortByAmountDescFlow.value = false
                limitFlow.value = PAGE_SIZE
                _uiState.update { it.copy(showFilterSheet = false) }
            }

            HistoryEvent.OpenFilterSheet -> {
                _uiState.update { it.copy(showFilterSheet = true) }
            }

            HistoryEvent.CloseFilterSheet -> {
                _uiState.update { it.copy(showFilterSheet = false) }
            }

            HistoryEvent.LoadMore -> {
                limitFlow.update { it + PAGE_SIZE }
            }

            is HistoryEvent.DeleteTransaction -> {
                handleDelete(event.transaction)
            }

            HistoryEvent.UndoDelete -> {
                handleUndoDelete()
            }

            is HistoryEvent.TapTransaction -> {
                if (event.transaction.type != TransactionType.ADJUSTMENT) {
                    viewModelScope.launch {
                        _effects.emit(HistoryEffect.NavigateToEdit(event.transaction.id))
                    }
                }
            }

            is HistoryEvent.RepeatTransaction -> {
                if (event.transaction.type != TransactionType.ADJUSTMENT) {
                    viewModelScope.launch {
                        _effects.emit(HistoryEffect.NavigateToRepeat(event.transaction.id))
                    }
                }
            }

            HistoryEvent.OpenQuickCategorize -> {
                skipOrderFlow.value = emptyList()
                bulkPromptFlow.value = null
                showQuickCategorizeFlow.value = true
                _uiState.update { it.copy(showQuickCategorizeSheet = true) }
            }

            HistoryEvent.CloseQuickCategorize -> {
                bulkPromptFlow.value = null
                showQuickCategorizeFlow.value = false
                _uiState.update { it.copy(showQuickCategorizeSheet = false) }
            }

            is HistoryEvent.AssignQuickCategory -> {
                handleAssignQuickCategory(event.categoryId)
            }

            HistoryEvent.SkipQuickCategorize -> {
                handleSkipQuickCategorize()
            }

            HistoryEvent.UndoQuickCategorize -> {
                handleUndoQuickCategorize()
            }

            HistoryEvent.ConfirmBulkCategorize -> {
                handleConfirmBulkCategorize()
            }

            HistoryEvent.DismissBulkCategorize -> {
                bulkPromptFlow.value = null
            }
        }
    }

    private fun handleDelete(transaction: Transaction) {
        viewModelScope.launch {
            when (val res = deleteTransactionUseCase(transaction.id)) {
                is AppResult.Success -> {
                    lastDeletedTransaction = res.value
                    widgetRefreshHook.refresh()
                    shortcutRefreshHook.refreshDynamicShortcuts()
                    _effects.emit(HistoryEffect.ShowDeletedUndoSnackbar)
                }

                is AppResult.Failure -> {
                    _effects.emit(HistoryEffect.ShowMessage(res.error.toUiText()))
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
                    dogfoodTelemetryHook.onUndoPerformed()
                    val threshold = res.value.crossedBudgetThreshold
                    if (threshold != null) {
                        val budget = preferencesRepository.getSnapshot().monthlyBudget
                        if (budget != null) {
                            val zoneId = clock.zoneId()
                            val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), zoneId)
                            val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
                            val spent = transactionRepository.getPeriodTotals(start, end).expense
                            budgetAlertNotifier.notifyBudgetThreshold(threshold, spent, budget)
                        }
                    }
                    widgetRefreshHook.refresh()
                    shortcutRefreshHook.refreshDynamicShortcuts()
                }

                is AppResult.Failure -> {
                    _effects.emit(HistoryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleAssignQuickCategory(categoryId: Long) {
        val current = _uiState.value.quickCategorize.currentTransaction ?: return
        val normalizedNote = NoteNormalizer.normalizeForComparison(current.note)

        viewModelScope.launch {
            val pendingBefore = transactionRepository.observeUncategorized().first()
            val matchingOther =
                if (normalizedNote.isNotEmpty()) {
                    pendingBefore.filter {
                        it.id != current.id &&
                            it.type == current.type &&
                            NoteNormalizer.normalizeForComparison(it.note) == normalizedNote
                    }
                } else {
                    emptyList()
                }

            when (val res = transactionRepository.bulkAssignCategory(listOf(current.id), categoryId)) {
                is AppResult.Success -> {
                    undoStack.addLast(current)
                    canUndoFlow.value = undoStack.isNotEmpty()
                    skipOrderFlow.update { list -> list.filter { it != current.id } }
                    shortcutRefreshHook.refreshDynamicShortcuts()

                    // MP-302: if >= 3 total matching normalized notes (current + >= 2 remaining)
                    if (matchingOther.size >= 2) {
                        bulkPromptFlow.value =
                            BulkCategorizePrompt(
                                targetIds = matchingOther.map { it.id },
                                categoryId = categoryId,
                                notePreview = current.note.orEmpty().trim(),
                                totalCount = matchingOther.size + 1,
                            )
                    } else {
                        bulkPromptFlow.value = null
                    }
                }

                is AppResult.Failure -> {
                    _effects.emit(HistoryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleConfirmBulkCategorize() {
        val prompt = bulkPromptFlow.value ?: return
        bulkPromptFlow.value = null
        viewModelScope.launch {
            when (val res = transactionRepository.bulkAssignCategory(prompt.targetIds, prompt.categoryId)) {
                is AppResult.Success -> {
                    val targets = prompt.targetIds.toSet()
                    skipOrderFlow.update { list -> list.filter { it !in targets } }
                    shortcutRefreshHook.refreshDynamicShortcuts()
                }

                is AppResult.Failure -> {
                    _effects.emit(HistoryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun handleSkipQuickCategorize() {
        val current = _uiState.value.quickCategorize.currentTransaction ?: return
        bulkPromptFlow.value = null
        skipOrderFlow.update { list -> list.filter { it != current.id } + current.id }
    }

    private fun handleUndoQuickCategorize() {
        val previous = undoStack.removeLastOrNull() ?: return
        canUndoFlow.value = undoStack.isNotEmpty()
        bulkPromptFlow.value = null
        viewModelScope.launch {
            when (val res = transactionRepository.update(previous.copy(categoryId = null))) {
                is AppResult.Success -> {
                    skipOrderFlow.update { list -> list.filter { it != previous.id } }
                    shortcutRefreshHook.refreshDynamicShortcuts()
                }

                is AppResult.Failure -> {
                    _effects.emit(HistoryEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private fun buildLargestSortedGroup(
        transactions: List<Transaction>,
        categoriesById: Map<Long, Category>,
        pocketsById: Map<Long, PocketWithBalance>,
    ): List<HistoryDayGroup> {
        if (transactions.isEmpty()) return emptyList()
        val zoneId = clock.zoneId()
        val todayDate = TimeBounds.todayDate(clock)
        val items =
            transactions.map { tx ->
                val pocketName = pocketsById[tx.pocketId]?.pocket?.name.orEmpty()
                val dateLabel =
                    FormatHelpers.formatDateOnly(
                        TimeBounds.localDateOf(tx.occurredAtMillis, zoneId),
                        todayDate,
                    )
                val timeLabel = FormatHelpers.formatTime(tx.occurredAtMillis, zoneId)
                HistoryTransactionItem(
                    transaction = tx,
                    category = tx.categoryId?.let { categoriesById[it] },
                    pocketName = pocketName,
                    toPocketName = tx.toPocketId?.let { pocketsById[it]?.pocket?.name },
                    timeLabel = timeLabel,
                    subtitle =
                        buildSubtitle(
                            timeLabel = dateLabel,
                            type = tx.type,
                            pocketName = pocketName,
                            note = tx.note,
                        ),
                )
            }
        return listOf(
            HistoryDayGroup(
                epochDay = -1L,
                dateLabel = UiText.StringResource(com.magicpocket.app.R.string.history_large_expenses_title),
                dayExpenseTotal = Money.ZERO,
                hasNoSpendMark = false,
                transactions = items,
            ),
        )
    }

    private fun buildDayGroups(
        transactions: List<Transaction>,
        dayMarks: List<DayMark>,
        categoriesById: Map<Long, Category>,
        pocketsById: Map<Long, PocketWithBalance>,
    ): List<HistoryDayGroup> {
        val zoneId = clock.zoneId()
        val todayEpochDay = TimeBounds.todayEpochDay(clock)
        val marksByDay = dayMarks.associateBy { it.dateEpochDay }
        val txnsByDay = transactions.groupBy { TimeBounds.epochDayOf(it.occurredAtMillis, zoneId) }

        val minTxnDay = txnsByDay.keys.minOrNull()
        val relevantMarkDays =
            if (minTxnDay != null) {
                marksByDay.keys.filter { it >= minTxnDay }
            } else {
                marksByDay.keys
            }

        val allDays = (txnsByDay.keys + relevantMarkDays).sortedDescending()
        return allDays.map { epochDay ->
            val dayTxns = txnsByDay[epochDay].orEmpty()
            val expenseSum =
                dayTxns
                    .filter { it.type == TransactionType.EXPENSE }
                    .sumOf { it.amount.amountVnd }

            val items =
                dayTxns.map { tx ->
                    val pocketName = pocketsById[tx.pocketId]?.pocket?.name.orEmpty()
                    val timeLabel = FormatHelpers.formatTime(tx.occurredAtMillis, zoneId)
                    HistoryTransactionItem(
                        transaction = tx,
                        category = tx.categoryId?.let { categoriesById[it] },
                        pocketName = pocketName,
                        toPocketName = tx.toPocketId?.let { pocketsById[it]?.pocket?.name },
                        timeLabel = timeLabel,
                        subtitle =
                            buildSubtitle(
                                timeLabel = timeLabel,
                                type = tx.type,
                                pocketName = pocketName,
                                note = tx.note,
                            ),
                    )
                }

            HistoryDayGroup(
                epochDay = epochDay,
                dateLabel = FormatHelpers.formatRelativeDateUiText(epochDay, todayEpochDay),
                dayExpenseTotal = Money(expenseSum),
                hasNoSpendMark = epochDay in marksByDay,
                transactions = items,
            )
        }
    }

    private fun buildSubtitle(
        timeLabel: String,
        type: TransactionType,
        pocketName: String,
        note: String?,
    ): String =
        buildString {
            append(timeLabel)
            if (type != TransactionType.TRANSFER) {
                append(" · ")
                append(pocketName)
            }
            if (!note.isNullOrBlank()) {
                append(" · ")
                append(note)
            }
        }

    private fun buildQuickCategorizeState(
        uncategorized: List<Transaction>,
        skipOrder: List<Long>,
        categories: List<Category>,
        pocketsById: Map<Long, PocketWithBalance>,
        bulkPrompt: BulkCategorizePrompt?,
        canUndo: Boolean,
    ): QuickCategorizeState {
        val eligible =
            uncategorized.filter {
                it.type == TransactionType.EXPENSE || it.type == TransactionType.INCOME
            }
        val skippedSet = skipOrder.toSet()
        val unskipped = eligible.filter { it.id !in skippedSet }
        val skippedQueue = skipOrder.mapNotNull { id -> eligible.firstOrNull { it.id == id } }
        val orderedQueue = unskipped + skippedQueue
        val current = orderedQueue.firstOrNull()
        val todayEpochDay = TimeBounds.todayEpochDay(clock)
        val currentCategories =
            if (current != null) {
                val expectedKind =
                    if (current.type == TransactionType.INCOME) {
                        CategoryKind.INCOME
                    } else {
                        CategoryKind.EXPENSE
                    }
                categories
                    .filter { !it.isHidden && it.kind == expectedKind }
                    .sortedBy { it.sortOrder }
            } else {
                emptyList()
            }
        val currentIndex =
            if (current == null) {
                0
            } else {
                eligible.indexOfFirst { it.id == current.id }.let { idx -> if (idx >= 0) idx + 1 else 1 }
            }

        return QuickCategorizeState(
            currentTransaction = current,
            currentPocketName = current?.let { pocketsById[it.pocketId]?.pocket?.name }.orEmpty(),
            currentDateLabel =
                current?.let {
                    val day = TimeBounds.epochDayOf(it.occurredAtMillis, clock.zoneId())
                    FormatHelpers.formatRelativeDateUiText(day, todayEpochDay)
                },
            categoriesForCurrent = currentCategories,
            currentIndex = currentIndex,
            totalPendingCount = eligible.size,
            canUndo = canUndo,
            bulkPrompt = bulkPrompt,
        )
    }

    private fun isFilterActive(filter: TransactionFilter): Boolean =
        filter.query.isNotBlank() ||
            filter.pocketId != null ||
            filter.categoryId != null ||
            filter.uncategorizedOnly ||
            filter.type != null ||
            filter.startMillis != null ||
            filter.endMillis != null

    fun dateRangeForPreset(preset: DateRangePreset): Pair<Long?, Long?> {
        val zoneId = clock.zoneId()
        val today = TimeBounds.todayDate(clock)
        return when (preset) {
            DateRangePreset.ALL, DateRangePreset.CUSTOM -> {
                null to null
            }

            DateRangePreset.THIS_MONTH -> {
                val ym = java.time.YearMonth.from(today)
                TimeBounds.monthRangeMillis(ym, zoneId)
            }

            DateRangePreset.LAST_MONTH -> {
                val ym =
                    YearMonth
                        .from(today)
                        .minusMonths(1)
                TimeBounds.monthRangeMillis(ym, zoneId)
            }

            DateRangePreset.LAST_7_DAYS -> {
                val start =
                    today
                        .minusDays(6)
                        .atStartOfDay(zoneId)
                        .toInstant()
                        .toEpochMilli()
                val end =
                    today
                        .plusDays(1)
                        .atStartOfDay(zoneId)
                        .toInstant()
                        .toEpochMilli()
                start to end
            }

            DateRangePreset.LAST_30_DAYS -> {
                val start =
                    today
                        .minusDays(29)
                        .atStartOfDay(zoneId)
                        .toInstant()
                        .toEpochMilli()
                val end =
                    today
                        .plusDays(1)
                        .atStartOfDay(zoneId)
                        .toInstant()
                        .toEpochMilli()
                start to end
            }
        }
    }

    private data class MetaSnapshot(
        val pockets: List<PocketWithBalance>,
        val categories: List<Category>,
        val uncategorizedCount: Int,
        val uncategorizedList: List<Transaction>,
    )

    private data class ControlsSnapshot(
        val filter: TransactionFilter,
        val preset: DateRangePreset,
        val limit: Int,
        val skipOrder: List<Long>,
        val bulkPrompt: BulkCategorizePrompt?,
        val canUndo: Boolean,
        val sortByAmountDesc: Boolean,
    )

    private data class HistoryCombinedResult(
        val hasMore: Boolean,
        val dayGroups: List<HistoryDayGroup>,
        val meta: MetaSnapshot,
        val controls: ControlsSnapshot,
        val quickCategorize: QuickCategorizeState,
    )

    companion object {
        private const val PAGE_SIZE = 80
        private const val LARGE_SORT_FETCH_LIMIT = 500
    }
}
