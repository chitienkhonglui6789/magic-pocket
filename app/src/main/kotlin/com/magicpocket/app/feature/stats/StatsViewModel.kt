package com.magicpocket.app.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magicpocket.app.R
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.app.ui.components.toUiText
import com.magicpocket.domain.logic.EvaluateInsights
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.InsightType
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.MonthlyStats
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.GetMonthlyStats
import com.magicpocket.domain.usecase.GetWeeklyRecap
import com.magicpocket.domain.usecase.SyncBudgetAlertState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

class StatsViewModel(
    openRecapImmediately: Boolean,
    private val getMonthlyStats: GetMonthlyStats,
    private val getWeeklyRecap: GetWeeklyRecap,
    private val syncBudgetAlertState: SyncBudgetAlertState,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val dayMarkRepository: DayMarkRepository,
    private val preferencesRepository: PreferencesRepository,
    val clock: AppClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ViewModel() {
    private val initialToday = TimeBounds.todayDate(clock)
    private val initialMonth = YearMonth.from(initialToday)

    private val _uiState =
        MutableStateFlow(
            StatsUiState(
                selectedMonth = initialMonth,
                currentMonth = initialMonth,
                todayEpochDay = initialToday.toEpochDay(),
                isRecapExpanded = openRecapImmediately,
            ),
        )
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<StatsEffect>()
    val effects: SharedFlow<StatsEffect> = _effects.asSharedFlow()

    private val recordedInsightTypesThisSession = mutableSetOf<InsightType>()
    private var monthDataJob: Job? = null

    init {
        if (openRecapImmediately) {
            markRecapOpenedInternal()
        }
        observeMonthData(_uiState.value.selectedMonth)
    }

    fun onEvent(event: StatsEvent) {
        when (event) {
            StatsEvent.PrevMonth -> {
                val target = _uiState.value.selectedMonth.minusMonths(1)
                selectMonth(target)
            }

            StatsEvent.NextMonth -> {
                val state = _uiState.value
                val target = state.selectedMonth.plusMonths(1)
                if (target <= state.currentMonth) {
                    selectMonth(target)
                }
            }

            is StatsEvent.SelectMonth -> {
                if (event.yearMonth <= _uiState.value.currentMonth) {
                    selectMonth(event.yearMonth)
                }
            }

            StatsEvent.ToggleRecapExpanded -> {
                val nextExpanded = !_uiState.value.isRecapExpanded
                _uiState.update { it.copy(isRecapExpanded = nextExpanded) }
                if (nextExpanded) {
                    markRecapOpenedInternal()
                }
            }

            StatsEvent.MarkRecapOpened -> {
                _uiState.update { it.copy(isRecapExpanded = true) }
                markRecapOpenedInternal()
            }

            StatsEvent.DismissWidgetTip -> {
                viewModelScope.launch(ioDispatcher) {
                    preferencesRepository.update { it.copy(widgetTipDismissed = true) }
                }
            }

            StatsEvent.OpenBudgetDialog -> {
                _uiState.update { it.copy(showBudgetDialog = true) }
            }

            StatsEvent.CloseBudgetDialog -> {
                _uiState.update { it.copy(showBudgetDialog = false) }
            }

            is StatsEvent.SaveBudget -> {
                saveBudget(event.budgetVnd)
            }
        }
    }

    private fun selectMonth(yearMonth: YearMonth) {
        _uiState.update { it.copy(selectedMonth = yearMonth, isLoading = true) }
        observeMonthData(yearMonth)
    }

    private fun observeMonthData(yearMonth: YearMonth) {
        monthDataJob?.cancel()
        val zoneId = clock.zoneId()
        val (monthStart, monthEnd) = TimeBounds.monthRangeMillis(yearMonth, zoneId)
        val startEpochDay = yearMonth.atDay(1).toEpochDay()
        val endEpochDay = yearMonth.atEndOfMonth().toEpochDay()
        val relevantPrefsFlow =
            preferencesRepository
                .observe()
                .map { prefs ->
                    StatsPrefsSlice(
                        monthlyBudget = prefs.monthlyBudget,
                        savedEntryCount = prefs.savedEntryCount,
                        widgetTipDismissed = prefs.widgetTipDismissed,
                        widgetPlaced = prefs.widgetPlaced,
                        lastBackupAtMillis = prefs.lastBackupAtMillis,
                    )
                }.distinctUntilChanged()

        monthDataJob =
            viewModelScope.launch {
                combine(
                    transactionRepository.observeTotals(monthStart, monthEnd),
                    transactionRepository.observeRecordedEpochDays(monthStart, monthEnd, zoneId).distinctUntilChanged(),
                    dayMarkRepository.observeByRange(startEpochDay, endEpochDay).distinctUntilChanged(),
                    relevantPrefsFlow,
                ) { _, recordedDays, _, prefsSlice ->
                    val stats =
                        withContext(ioDispatcher) {
                            getMonthlyStats(yearMonth)
                        }
                    val todayDate = TimeBounds.todayDate(clock)
                    val currentMonth = YearMonth.from(todayDate)
                    val showTip =
                        prefsSlice.savedEntryCount >= WIDGET_TIP_MIN_ENTRIES &&
                            !prefsSlice.widgetTipDismissed &&
                            !prefsSlice.widgetPlaced

                    MonthSnapshot(
                        stats = stats,
                        recordedDays = recordedDays,
                        currentMonth = currentMonth,
                        todayEpochDay = todayDate.toEpochDay(),
                        showWidgetTip = showTip,
                    )
                }.collect { snapshot ->
                    _uiState.update { current ->
                        current.copy(
                            currentMonth = snapshot.currentMonth,
                            todayEpochDay = snapshot.todayEpochDay,
                            monthlyStats = snapshot.stats,
                            recordedEpochDays = snapshot.recordedDays,
                            showWidgetTip = snapshot.showWidgetTip,
                            isLoading = false,
                        )
                    }
                    refreshInsightsAndRecap()
                }
            }
    }

    private suspend fun refreshInsightsAndRecap() {
        val nowMillis = clock.nowMillis()
        val zoneId = clock.zoneId()
        val today = TimeBounds.localDateOf(nowMillis, zoneId)
        val (weekStartEpochDay, weekEndEpochDay) = TimeBounds.weekRangeEpochDays(today)
        val (weekStartMillis, weekEndMillis) =
            TimeBounds.weekRangeMillis(
                weekStartEpochDay = weekStartEpochDay,
                weekEndEpochDay = weekEndEpochDay,
                zoneId = zoneId,
            )

        val lookbackStart = nowMillis - INSIGHT_LOOKBACK_DAYS * MILLIS_PER_DAY
        val insightEndMillis = nowMillis + MILLIS_PER_DAY
        val sharedStartMillis = minOf(lookbackStart, weekStartMillis)
        val sharedEndMillis = maxOf(insightEndMillis, weekEndMillis)

        val sharedInputs =
            withContext(ioDispatcher) {
                val prefs = preferencesRepository.getSnapshot()
                val earliestDataMillis = transactionRepository.getEarliestOccurredAtMillis()
                val sharedTransactions =
                    transactionRepository.getPeriodTransactions(
                        startMillis = sharedStartMillis,
                        endMillis = sharedEndMillis,
                    )
                val categoriesById = categoryRepository.observeAll().first().associateBy { it.id }
                val totalUncategorizedCount = transactionRepository.observeUncategorizedCount().first()
                SharedInsightRecapInputs(
                    prefs = prefs,
                    earliestDataMillis = earliestDataMillis,
                    sharedTransactions = sharedTransactions,
                    categoriesById = categoriesById,
                    totalUncategorizedCount = totalUncategorizedCount,
                )
            }

        val activeInsightsShown =
            sharedInputs.prefs.insightsShown.filterKeys {
                it !in recordedInsightTypesThisSession
            }

        val insights =
            withContext(defaultDispatcher) {
                val insightTxns =
                    sharedInputs.sharedTransactions.filter { tx ->
                        tx.occurredAtMillis in lookbackStart until insightEndMillis
                    }
                EvaluateInsights.evaluate(
                    allTransactions = insightTxns,
                    categoriesById = sharedInputs.categoriesById,
                    earliestDataMillis = sharedInputs.earliestDataMillis,
                    insightsShown = activeInsightsShown,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    totalUncategorizedCount = sharedInputs.totalUncategorizedCount,
                )
            }

        val newlyShownTypes =
            insights
                .map { it.type }
                .filter { it !in recordedInsightTypesThisSession }
        if (newlyShownTypes.isNotEmpty()) {
            recordedInsightTypesThisSession.addAll(newlyShownTypes)
            withContext(ioDispatcher) {
                preferencesRepository.update { current ->
                    val updatedMap = current.insightsShown.toMutableMap()
                    for (type in newlyShownTypes) {
                        updatedMap[type] = nowMillis
                    }
                    current.copy(insightsShown = updatedMap)
                }
            }
        }

        val recap =
            withContext(ioDispatcher) {
                getWeeklyRecap(
                    preloadedInsightTransactions = sharedInputs.sharedTransactions,
                    preloadedEarliestDataMillis = sharedInputs.earliestDataMillis,
                    preloadedUncategorizedCount = sharedInputs.totalUncategorizedCount,
                )
            }

        _uiState.update { current ->
            current.copy(
                insights = insights,
                weeklyRecap = recap,
            )
        }
    }

    private fun markRecapOpenedInternal() {
        viewModelScope.launch(ioDispatcher) {
            preferencesRepository.update { current ->
                if (current.recapIgnoredCount == 0 && current.lastRecapNotifiedEpochDay == null) {
                    current
                } else {
                    current.copy(
                        recapIgnoredCount = 0,
                        lastRecapNotifiedEpochDay = null,
                    )
                }
            }
        }
    }

    private fun saveBudget(budgetVnd: Long?) {
        viewModelScope.launch {
            val money = budgetVnd?.let(::Money)
            val res =
                withContext(ioDispatcher) {
                    syncBudgetAlertState(money)
                }
            when (res) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(showBudgetDialog = false) }
                    _effects.emit(StatsEffect.ShowMessage(UiText.StringResource(R.string.stats_budget_saved)))
                }

                is AppResult.Failure -> {
                    _effects.emit(StatsEffect.ShowMessage(res.error.toUiText()))
                }
            }
        }
    }

    private data class StatsPrefsSlice(
        val monthlyBudget: Money?,
        val savedEntryCount: Int,
        val widgetTipDismissed: Boolean,
        val widgetPlaced: Boolean,
        val lastBackupAtMillis: Long?,
    )

    private data class SharedInsightRecapInputs(
        val prefs: AppPreferences,
        val earliestDataMillis: Long?,
        val sharedTransactions: List<Transaction>,
        val categoriesById: Map<Long, Category>,
        val totalUncategorizedCount: Int,
    )

    private data class MonthSnapshot(
        val stats: MonthlyStats,
        val recordedDays: Set<Long>,
        val currentMonth: YearMonth,
        val todayEpochDay: Long,
        val showWidgetTip: Boolean,
    )

    companion object {
        private const val WIDGET_TIP_MIN_ENTRIES = 3
        private const val INSIGHT_LOOKBACK_DAYS = 90L
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}
